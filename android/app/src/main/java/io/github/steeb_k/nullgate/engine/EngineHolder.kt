package io.github.steeb_k.nullgate.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.util.Base64
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.steeb_k.nullgate.RustlsSetup
import uniffi.ipn_mobile.AuditEntry
import uniffi.ipn_mobile.EventListener
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.MobileEngine
import uniffi.ipn_mobile.NetworkStatus
import uniffi.ipn_mobile.RelayPolicy
import uniffi.ipn_mobile.RelayServer
import uniffi.ipn_mobile.RelayStatus
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-wide owner of the one [MobileEngine]. The foreground
 * [NullgateVpnService] boots it; the Compose UI observes the [StateFlow]s here and
 * issues mutations through the suspend wrappers. Mirrors the desktop split where
 * the GUI is a thin client of the daemon — except here engine and UI share a
 * process, so the "IPC" is direct method calls plus the [EventListener] callback.
 *
 * The engine drives routing on Android via [EventListener.onTunSetupRequired] /
 * [EventListener.onTunTeardownRequired]; this holder relays those to the VPN
 * service, gating actual `VpnService` establishment on the user's consent.
 */
/** Prefix for an inline chat photo: the rest of the text is a base64 JPEG. */
const val CHAT_MEDIA_PREFIX = "\u0001GVANIMG\u0001"

object EngineHolder {
    private const val TAG = "EngineHolder"

    /** Matches `ipn_core::router::TUN_MTU`; used when establishing the VPN after a
     * deferred consent (the engine's setup event carries it for the immediate path). */
    const val TUN_MTU: Int = 1280

    private val _status = MutableStateFlow<NetworkStatus?>(null)
    val status: StateFlow<NetworkStatus?> = _status.asStateFlow()

    /** The one local profile. Only its display name, bio and avatar are published. */
    private val _activeProfile = MutableStateFlow(LocalProfile())
    val activeProfile: StateFlow<LocalProfile> = _activeProfile.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Five-digit approval code to show while *we* are joining a network; the
     * host has to type it before approving. */

    /** Incoming join requests awaiting our approval (keyed by node id). */
    private val _pendingJoins = MutableStateFlow<List<PendingJoin>>(emptyList())
    val pendingJoins: StateFlow<List<PendingJoin>> = _pendingJoins.asStateFlow()

    /** True when routing wants to come up but the user hasn't granted VPN consent. */
    private val _needsVpnConsent = MutableStateFlow(false)
    val needsVpnConsent: StateFlow<Boolean> = _needsVpnConsent.asStateFlow()

    /** Whether the app is in the foreground (screen on AND activity resumed). Drives
     * the engine's maintenance pace and the mDNS multicast lock — both are pure
     * battery cost while nobody's looking. The service observes this. */
    private val _foreground = MutableStateFlow(false)
    val foreground: StateFlow<Boolean> = _foreground.asStateFlow()

    @Volatile
    private var activityResumed = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var screenInteractive = true

    /** The user's *intended* online state, so an automatic resume after a foreign VPN
     * releases the network never overrides a deliberate "go offline". Defaults true
     * (the common case); flipped false only on an explicit offline / leave. */
    @Volatile
    private var userWantsOnline = true

    /** Set when another VPN revoked our tunnel; cleared once we auto-resume. */
    @Volatile
    private var revokedByOtherVpn = false

    /** Whether *our* VPN tunnel is currently established. [NetworkMonitor] reads this
     * to tell our own tunnel apart from a foreign VPN in the default-network
     * callback — reacting to our own establish/teardown cost a recovery burst per
     * tunnel transition. */
    @Volatile
    private var tunnelActive = false

    /** One-shot user-facing messages (errors / confirmations) for snackbars. */
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Engine callbacks can arrive in bursts (roster + presence + connection changes).
    // Keep one status read in flight and coalesce the burst instead of launching one
    // JNI/UniFFI call per callback.
    private val statusRefreshPending = AtomicBoolean(false)
    private val statusRefreshAgain = AtomicBoolean(false)

    @Volatile
    private var engine: MobileEngine? = null

    /** The IP/MTU the engine wants a tunnel for, pending VPN consent. */
    @Volatile
    private var pendingTun: Pair<String, Int>? = null

    data class PendingJoin(val nodeId: String, val hostname: String, val code: String)
    data class ChatItem(
        val senderId: String,
        val displayName: String,
        val text: String,
        val timestamp: Long,
        val system: Boolean,
        val replySender: String? = null,
        val replyText: String? = null,
    ) {
        val key: String get() = "$senderId-$timestamp-${text.hashCode()}"
    }

    private val _chatMessages = MutableStateFlow<List<ChatItem>>(emptyList())
    val chatMessages: StateFlow<List<ChatItem>> = _chatMessages.asStateFlow()

    private val _typingUsers = MutableStateFlow<Map<String, String>>(emptyMap())
    val typingUsers: StateFlow<Map<String, String>> = _typingUsers.asStateFlow()

    /** App-private internal storage for `node.key`, `network.cbor`, `docs/`, `blobs/`,
     * `secrets/`. Not world-readable, so file-backed secrets are acceptable here. */
    fun dataDir(context: Context): File =
        File(context.filesDir, "engine").apply { mkdirs() }

    /**
     * A stable, user-uneditable display name other members see. The Android OS
     * hostname is meaningless ("localhost"), and the hardware serial is
     * unreachable to normal apps, so we derive `"<Manufacturer> <Model> (<suffix>)"`
     * where `<suffix>` disambiguates identical models via Settings.Secure.ANDROID_ID.
     * Not tamper-proof (no name field is, on any platform) — the NodeId is the real
     * identity anchor.
     */
    @Suppress("HardwareIds")
    fun deviceName(context: Context): String {
        val manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() }.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val base = when {
            model.isEmpty() -> manufacturer.ifEmpty { "Android device" }
            manufacturer.isEmpty() || model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val suffix = if (androidId.length >= 4) androidId.takeLast(4) else "0000"
        return "$base ($suffix)"
    }

    /** Idempotent: boot the engine once and seed the initial UI state. Returns
     * whether the engine is up — a failed init (e.g. started at boot before any
     * network exists) must be retryable, not terminal; the caller leaves its own
     * "started" latch unset so the next start intent (including the health-check
     * alarm's) tries again. */
    @Synchronized
    fun start(context: Context): Boolean {
        if (engine != null) return true
        val appCtx = context.applicationContext
        appContext = appCtx
        val data = dataDir(appCtx).absolutePath
        _activeProfile.value = LocalProfileStore.load(appCtx)
        val name = deviceName(appCtx)
        Log.i(TAG, "starting engine data=$data name=$name")
        val listener = object : EventListener {
            override fun onChanged() = refreshStatus()
            override fun onJoinSas(sas: List<String>) {
                // No SAS/approval screen any more: a valid join code or ticket is
                // the credential and the device is admitted automatically.
            }

            override fun onJoinRequest(nodeId: String, hostname: String, sas: List<String>) {
                // Remove the host approval step. The ticket is authenticated and
                // only reachable through the join code/QR, so admit immediately.
                Log.i(TAG, "auto-admitting join from $hostname")
                scope.launch {
                    runCatching { approveJoin(nodeId) }
                        .onFailure { Log.w(TAG, "auto-approve failed", it) }
                }
            }

            override fun onTunSetupRequired(ip: String, mtu: UInt) {
                onTunSetup(appCtx, ip, mtu.toInt())
            }

            override fun onTunTeardownRequired() {
                // The engine has already dropped its TUN (closing the fd, which
                // tears down the interface). Nothing to do but refresh the UI.
                tunnelActive = false
                refreshStatus()
            }

            override fun onVoicePacket(peerId: String, payload: ByteArray) {
                VoiceChat.receiveFromPeer(peerId, payload)
            }

            override fun onChatMessage(
                senderId: String,
                displayName: String,
                text: String,
                replySender: String?,
                replyText: String?,
                timestamp: ULong,
                system: Boolean,
            ) {
                val item = ChatItem(senderId, displayName, text, timestamp.toLong(), system, replySender, replyText)
                val current = _chatMessages.value
                if (current.any { it.key == item.key }) return
                // History replay can deliver earlier messages after newer ones;
                // keep the list in time order while preserving arrival order for ties.
                _chatMessages.value = (current + item)
                    .sortedBy { it.timestamp }
                    .takeLast(300)
                // Notify when a remote member writes while the app is in the background.
                if (!system && !activityResumed && senderId != _status.value?.selfNodeId) {
                    val preview = if (text.startsWith(CHAT_MEDIA_PREFIX)) "Photo" else text
                    notifyChat(senderId, displayName, preview)
                }
            }

            override fun onChatTyping(senderId: String, displayName: String, typing: Boolean) {
                _typingUsers.value = if (typing) _typingUsers.value + (senderId to displayName)
                else _typingUsers.value - senderId
            }

            override fun onChatDeleted(
                deleterId: String,
                targetSenderId: String,
                targetTimestamp: ULong,
            ) {
                val ts = targetTimestamp.toLong()
                _chatMessages.value = _chatMessages.value.filterNot {
                    it.senderId == targetSenderId && it.timestamp == ts
                }
            }
        }
        try {
            // The .so load + JNI registration is kicked off on a worker from
            // Application.onCreate; wait for it here (synchronized, idempotent) so
            // the engine never opens TLS/DNS before the context is registered.
            runCatching { RustlsSetup.ensureInitialized(appCtx) }
                .onFailure { Log.w(TAG, "rustls init failed", it) }
            engine = MobileEngine.init(data, name, listener)
            _running.value = true
            // Re-announce the persisted profile after every engine restart. The
            // profile is local state, while gossip sender state is recreated with
            // the engine; without this handshake peers could keep an empty/stale
            // profile until the user opened the editor and pressed Save again.
            scope.launch {
                delay(350)
                if (runCatching { engine?.status() }.getOrNull() != null) {
                    publishSharedProfile(activeProfile.value)
                }
            }
            // The engine boots at its Interactive (3s) pace, and the screen receiver
            // only sees *transitions* — so a service started with the screen already
            // off (boot via Always-on VPN, an overnight START_STICKY restart) used to
            // gossip at 20× the background rate for hours. Seed the real screen state
            // and push a pace immediately.
            screenInteractive = runCatching {
                (appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
            }.getOrDefault(true)
            applyPace()
            refreshStatus()
        } catch (e: Exception) {
            Log.e(TAG, "engine init failed", e)
            emit("Engine failed to start: ${e.message}")
        }
        return engine != null
    }

    /**
     * Run the engine's level-triggered health check (from [HealthCheckReceiver]'s
     * doze-safe alarm). A short partial wakelock keeps the CPU up long enough for
     * a node rebuild to finish if the check escalates that far — without it, doze
     * can re-freeze the process mid-rebuild the moment the receiver returns.
     */
    /** Consecutive health checks that came back "rebuilt" without the engine ever
     * reaching healthy in between — i.e. the in-process rebuild rung is not
     * working. See [healthCheck] for the final rung. */
    @Volatile
    private var rebuildsWithoutHealth = 0

    fun healthCheck(context: Context) {
        if (engine == null) return
        val wl = runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nullgate:health")
                .apply { acquire(60_000) }
        }.getOrNull()
        scope.launch {
            try {
                val action = runCatching { engine?.healthCheck() }.getOrNull()
                when (action) {
                    null, "healthy" -> rebuildsWithoutHealth = 0
                    "rebuilt" -> rebuildsWithoutHealth++
                    else -> {}
                }
                if (action != null && action != "healthy") {
                    Log.i(TAG, "health check -> $action (rebuilds without health: $rebuildsWithoutHealth)")
                    refreshStatus()
                    // Pull the next check in close: the ladder climbs one rung per
                    // check, so this is what makes recovery take minutes, not the
                    // better part of an hour (see HealthCheckReceiver).
                    HealthCheckReceiver.schedule(context, fast = true)
                }
                // Final rung: if repeated in-process node rebuilds cannot restore
                // connectivity, restart the whole process — empirically the one
                // recovery that has never failed (always-on VPN + START_STICKY
                // bring the service back in ~5 s; the alarm chain is registered
                // with the OS and survives). A soak run found process state that
                // outlives a node rebuild but not a process restart; until that
                // is root-caused, this rung keeps the phone reachable. Mirrors
                // the desktop daemon's watchdog-restart philosophy.
                if (rebuildsWithoutHealth >= 2) {
                    Log.w(TAG, "rebuilds are not restoring connectivity — restarting the process")
                    rebuildsWithoutHealth = 0
                    android.os.Process.killProcess(android.os.Process.myPid())
                }
            } finally {
                runCatching { if (wl?.isHeld == true) wl.release() }
            }
        }
    }

    @Synchronized
    fun stop() {
        runCatching { engine?.shutdown() }
        runCatching { engine?.close() }
        engine = null
        pendingTun = null
        tunnelActive = false
        _needsVpnConsent.value = false
        _running.value = false
        _status.value = null
        _chatMessages.value = emptyList()
        _typingUsers.value = emptyMap()
    }

    fun isStarted(): Boolean = engine != null

    fun assignedIp(): String? = engine?.assignedIp()

    // --- visibility / pace / connectivity ---------------------------------

    /** MainActivity resumed/paused. Foreground (with the screen on) runs the engine
     * at its interactive cadence; backgrounding drops it to the battery-saving one. */
    /** Post a chat notification (background only). Best effort: never throws. */
    private fun notifyChat(senderId: String, displayName: String, text: String) {
        val ctx = appContext ?: return
        runCatching {
            val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "gvan_chat"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        "Chat messages",
                        NotificationManager.IMPORTANCE_HIGH,
                    ),
                )
            }
            val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: Intent()
            val pending = PendingIntent.getActivity(
                ctx,
                0,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(ctx, channelId)
                .setSmallIcon(io.github.steeb_k.nullgate.R.drawable.ic_stat_nullgate)
                .setContentTitle(displayName.ifBlank { "Member" })
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            manager.notify(senderId.hashCode(), notification)
        }
    }

    fun setActivityResumed(resumed: Boolean) {
        activityResumed = resumed
        applyPace()
    }

    /** Screen turned interactive (on) or not (off) — the other half of "foreground". */
    fun setScreenInteractive(on: Boolean) {
        screenInteractive = on
        applyPace()
    }

    private fun applyPace() {
        val interactive = activityResumed && screenInteractive
        _foreground.value = interactive
        // setPace is a cheap atomic store + wakeup on the engine; safe off any thread.
        runCatching { engine?.setPace(background = !interactive) }
    }

    /**
     * The device's connectivity changed (from [NetworkMonitor]). If a foreign VPN had
     * forced us offline and the user still wants to be online, resume as soon as it's
     * gone (`VpnService.prepare == null` — no other app owns the VPN); either way,
     * hint the engine so iroh rebinds its sockets and re-forms the mesh.
     */
    fun onNetworkChanged(context: Context) {
        scope.launch {
            if (revokedByOtherVpn && userWantsOnline &&
                VpnService.prepare(context) == null
            ) {
                // setOnline re-activates the network; the engine then re-emits
                // TunSetupRequired, which brings the VpnService tunnel back up.
                // The flag is cleared only after the resume SUCCEEDS: clearing it
                // first meant one failed setOnline (routine right after a network
                // transition) permanently ended auto-resume — the "have to
                // reconnect multiple times" bug. On failure the flag stays set and
                // the next connectivity callback retries.
                runCatching { requireEngine().setOnline(true) }
                    .onSuccess { revokedByOtherVpn = false }
                    .onFailure { Log.w(TAG, "resume after revoke failed; will retry", it) }
            }
            runCatching { engine?.networkChanged() }
        }
    }

    /**
     * Another VPN took over routing (our tunnel was revoked). Quiesce fully: while a
     * foreign VPN owns the network our data plane is dead, so keeping the mesh alive
     * is pure battery burn and would show peers a green dot for a phone they can't
     * reach. We auto-resume from [onNetworkChanged] once it's gone (gated on
     * [userWantsOnline], so a deliberate offline is respected).
     */
    fun onVpnRevoked() {
        revokedByOtherVpn = true
        tunnelActive = false
        // Raw engine call (not the wrapper): this is a forced offline, so it must not
        // clear userWantsOnline or we'd never auto-resume.
        scope.launch { runCatching { engine?.setOnline(false) } }
    }

    /** See [tunnelActive]; set by the service when `establish()` succeeds. */
    fun noteTunnelActive(active: Boolean) {
        tunnelActive = active
    }

    fun isTunnelActive(): Boolean = tunnelActive

    private fun refreshStatus() {
        if (!statusRefreshPending.compareAndSet(false, true)) {
            statusRefreshAgain.set(true)
            return
        }
        scope.launch {
            try {
                do {
                    statusRefreshAgain.set(false)
                    delay(50)
                    val s = runCatching { engine?.status() }.getOrNull()
                    _status.value = s
                } while (statusRefreshAgain.getAndSet(false))
            } finally {
                statusRefreshPending.set(false)
                if (statusRefreshAgain.getAndSet(false)) refreshStatus()
            }
        }
    }

    /** Explicit user refresh; the existing coalescer prevents refresh storms. */
    fun refreshUi() {
        refreshStatus()
    }

    // --- VPN / TUN coordination -------------------------------------------

    /** Engine asked for a tunnel. Establish immediately if VPN consent is already
     * granted; otherwise stash it and surface [needsVpnConsent] for the UI. */
    private fun onTunSetup(context: Context, ip: String, mtu: Int) {
        pendingTun = ip to mtu
        if (VpnService.prepare(context) == null) {
            _needsVpnConsent.value = false
            NullgateVpnService.establishTun(context, ip, mtu)
        } else {
            _needsVpnConsent.value = true
            emit("Tap “Enable routing” to grant the VPN permission")
        }
    }

    /** Called after the user grants the system VPN consent dialog. */
    fun onVpnConsentGranted(context: Context) {
        _needsVpnConsent.value = false
        val (ip, mtu) = pendingTun ?: (assignedIp()?.let { it to TUN_MTU }) ?: return
        NullgateVpnService.establishTun(context, ip, mtu)
    }

    /** Hand the engine the TUN fd from the VPN service (ownership transfers to Rust). */
    fun attachTun(fd: Int) {
        scope.launch {
            runCatching { engine?.attachTun(fd) }
                .onFailure { emit("Routing failed: ${it.message}") }
        }
    }

    /** Drop the engine's TUN (VPN revoked / explicit teardown). */
    fun detachTun() {
        tunnelActive = false
        scope.launch { runCatching { engine?.detachTun() } }
    }

    // --- mutations (suspend; run off the main thread) ---------------------

    suspend fun createNetwork(name: String): String = io {
        userWantsOnline = true
        // A brand-new network starts with a clean chat, like a fresh install.
        _chatMessages.value = emptyList()
        _typingUsers.value = emptyMap()
        requireEngine().createNetwork(name).also { publishSharedProfile(activeProfile.value) }
    }

    suspend fun joinNetwork(ticket: String) = io {
        userWantsOnline = true
        requireEngine().joinNetwork(ticket)
        publishSharedProfile(activeProfile.value)
    }

    suspend fun leaveNetwork() = io {
        userWantsOnline = false
        requireEngine().leaveNetwork()
    }

    /** Guest-safe "delete network" action: forget this device's membership only. */
    suspend fun forgetNetworkOnDevice() = leaveNetwork()

    suspend fun setOnline(online: Boolean) = io {
        userWantsOnline = online
        requireEngine().setOnline(online)
    }

    /** Send one authenticated voice frame through the current mesh. */
    fun broadcastVoice(payload: ByteArray) {
        // Nothing to send to while offline.
        if (status.value?.online != true) return
        // Fire-and-forget per frame: never serialize voice frames.  A slow link
        // drops late frames (acceptable for voice) instead of stalling the mic
        // read and smearing the audio.  Errors are reported once per 5 s.
        scope.launch {
            runCatching { requireEngine().broadcastVoice(payload) }
                .onFailure {
                    val now = System.currentTimeMillis()
                    if (now - lastVoiceErrorAt > 5_000) {
                        lastVoiceErrorAt = now
                        emit("Voice chat send failed: ${it.message}")
                    }
                }
        }
    }

    /** Send text only; there are intentionally no file/photo/video/audio send APIs. */
    fun sendChatMessage(text: String, replyTo: Pair<String, String>? = null) {
        // The call blocks while gossip broadcasts, so it belongs off the Compose
        // thread: running it inline froze the input and made a slow radio look
        // like "chat is broken". The quote travels as "sender\u001ftext".
        val encodedReply = replyTo?.let { (sender, quoted) -> "$sender\u001f$quoted" }
        scope.launch {
            runCatching { requireEngine().sendChatMessage(text, encodedReply) }
                .onFailure { emit("Chat message failed: ${it.message}") }
        }
    }

    /** Clear the chat messages kept on this phone. */
    fun clearChatHistory() {
        _chatMessages.value = emptyList()
    }

    fun setChatTyping(typing: Boolean) {
        // Called on every keystroke; it must not block the text field.
        scope.launch {
            runCatching { requireEngine().setChatTyping(typing) }
                .onFailure { Log.w(TAG, "typing indicator failed", it) }
        }
    }

    /** Delete a chat message for every member of the network. */
    fun deleteChatMessage(senderId: String, timestamp: Long) {
        // Optimistic removal: the engine broadcasts a signed tombstone and every
        // device (this one included) drops the message. This UI-side removal is
        // what makes the tap feel instant.
        _chatMessages.value = _chatMessages.value.filterNot {
            it.senderId == senderId && it.timestamp == timestamp
        }
        scope.launch {
            runCatching { requireEngine().deleteChatMessage(senderId, timestamp.toULong()) }
                .onFailure { emit("Delete failed: ${it.message}") }
        }
    }

    @Volatile private var lastVoiceErrorAt = 0L

    suspend fun deleteNetwork() = io { requireEngine().deleteNetwork() }
    suspend fun rotateNetwork(): String = io { requireEngine().rotateNetwork() }
    suspend fun setNetworkName(name: String) = io { requireEngine().setNetworkName(name) }
    suspend fun setFrozen(frozen: Boolean) = io { requireEngine().setFrozen(frozen) }

    suspend fun approveJoin(nodeId: String) = io {
        requireEngine().approveJoin(nodeId)
        clearPending(nodeId)
    }

    suspend fun denyJoin(nodeId: String) = io {
        requireEngine().denyJoin(nodeId)
        clearPending(nodeId)
    }

    suspend fun removeMember(nodeId: String) = io { requireEngine().removeMember(nodeId) }
    suspend fun setMemberRole(nodeId: String, controller: Boolean) =
        io { requireEngine().setMemberRole(nodeId, controller) }

    suspend fun ticket(): String = io { requireEngine().ticket() }
    suspend fun controllerTicket(): String = io { requireEngine().controllerTicket() }
    suspend fun setPeerTicketSingleUse(on: Boolean) =
        io { requireEngine().setPeerTicketSingleUse(on) }

    suspend fun exportOriginatorKey(): String = io { requireEngine().exportOriginatorKey() }
    suspend fun importOriginatorKey(code: String) = io { requireEngine().importOriginatorKey(code) }

    suspend fun setRemoteAccessDisabled(disabled: Boolean) =
        io { requireEngine().setRemoteAccessDisabled(disabled) }

    suspend fun setHidden(hidden: Boolean) = io { requireEngine().setHidden(hidden) }
    /** Save locally, then publish the active profile through authenticated P2P gossip. */
    fun saveProfile(context: Context, profile: LocalProfile) {
        val saved = LocalProfileStore.save(context, profile)
        _activeProfile.value = saved
        publishSharedProfile(saved)
    }

    private fun publishSharedProfile(profile: LocalProfile) {
        // Nothing to share until the user has chosen a display name.
        if (profile.displayName.trim().isEmpty()) return
        scope.launch {
            val bytes = profile.avatarBase64?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            runCatching { requireEngine().setSharedProfile(profile.displayName, profile.bio, bytes) }
                .onFailure { emit(it.message ?: "Could not publish profile") }
        }
    }

    suspend fun auditLog(): List<AuditEntry> = io { requireEngine().auditLog() }

    // --- custom relay servers ---------------------------------------------
    //
    // Per-device settings (`relays.cbor` in the app data dir), exactly like the
    // desktop — they are NOT distributed through the roster, so the same relays
    // and tokens have to be set on every member or the ones missing them cannot
    // be reached.

    suspend fun relayStatus(): RelayStatus = io { requireEngine().relayStatus() }

    /** Returns once saved; the engine pushes it into the live endpoint behind
     * that, so re-read [relayStatus] for the verdict rather than assuming this
     * means "applied". */
    suspend fun setRelaySettings(servers: List<RelayServer>, mode: RelayPolicy) =
        io { requireEngine().setRelaySettings(servers, mode) }

    fun members(): List<MemberView> = _status.value?.members.orEmpty()

    // --- helpers ----------------------------------------------------------

    private fun clearPending(nodeId: String) {
        _pendingJoins.value = _pendingJoins.value.filterNot { it.nodeId == nodeId }
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun emit(msg: String) {
        _toasts.tryEmit(msg)
    }

    private fun requireEngine(): MobileEngine = engine ?: error("engine not started")
}

package io.github.steeb_k.nullgate.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.steeb_k.nullgate.MainActivity
import io.github.steeb_k.nullgate.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.ipn_mobile.NetworkStatus

/**
 * The foreground service that hosts the engine for the life of the process — the
 * Android equivalent of the desktop daemon — *and* the [VpnService] that owns the
 * TUN interface. Routing only ever flows through a system-granted VPN, so folding
 * both jobs into one component keeps the lifecycle simple: while this service runs,
 * the engine runs; the tunnel comes and goes with the engine's online state via
 * [EngineHolder]'s setup/teardown events.
 *
 * Split tunnel: we only `addRoute(10.99.0.0/24)`, so the phone's normal traffic
 * (and iroh's own relay/peer traffic to public IPs) bypasses the tunnel — no
 * `protect()` needed.
 */
class NullgateVpnService : VpnService() {

    private var started = false
    /** Guards the async boot path from duplicate START_STICKY/alarm intents. */
    private var starting = false
    private var multicastLock: WifiManager.MulticastLock? = null
    private var networkMonitor: NetworkMonitor? = null
    private var screenReceiver: BroadcastReceiver? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ESTABLISH -> {
                ensureStarted()
                val ip = intent.getStringExtra(EXTRA_IP)
                val mtu = intent.getIntExtra(EXTRA_MTU, EngineHolder.TUN_MTU)
                if (ip != null) establishTun(ip, mtu)
            }
            ACTION_STOP -> {
                stopRouting()
                stopForegroundCompat()
                stopSelf()
            }
            ACTION_VOICE_ACTIVE -> {
                ensureStarted()
                if (VoiceChat.active.value && VoiceChat.hasPermission(applicationContext)) {
                    startForegroundCompat(buildNotification("Voice chat active"))
                }
            }
            else -> ensureStarted()
        }
        return START_STICKY
    }

    /** One-time engine startup + notification refresh loop.
     *
     * `MobileEngine.init()` crosses UniFFI and blocks while Rust binds the node,
     * loads persisted state, and activates the stored network. Running that work
     * on Dispatchers.Main caused a visible startup freeze, especially on Android
     * 9/32-bit devices. Only the small Android service wiring stays on Main.
     */
    private fun ensureStarted() {
        if (started || starting) return
        starting = true
        try {
            startForegroundCompat(buildNotification("Starting…"))
            // Register recovery before the potentially slow Rust/UniFFI boot. If the
            // node is waiting on a network or fails during activation, the alarm and
            // connectivity callbacks remain available to retry it.
            registerScreenReceiver()
            startNetworkMonitor()
            HealthCheckReceiver.schedule(applicationContext)
        } catch (t: Throwable) {
            starting = false
            Log.e(TAG, "service startup wiring failed", t)
            return
        }
        scope.launch {
            val engineUp = runCatching {
                withContext(Dispatchers.IO) { EngineHolder.start(applicationContext) }
            }.onFailure {
                Log.e(TAG, "async engine init failed", it)
            }.getOrDefault(false)
            if (!engineUp) {
                starting = false
                Log.w(TAG, "engine init failed; will retry on the next start intent")
                return@launch
            }
            started = true
            starting = false

            // Notification: re-post only when the rendered line actually changes. It used
            // to re-post on every status emission (≥ every ~30s) even when unchanged.
            launch {
                EngineHolder.status
                    .map { stateText(it) }
                    .distinctUntilChanged()
                    .collect { text ->
                        notificationManager().notify(NOTIF_ID, buildNotification(text))
                    }
                }

            // Hold the mDNS multicast lock only while the app is in the foreground: a held
            // lock forces the Wi-Fi chip to receive all multicast — a real background
            // battery cost for a feature (LAN discovery) that only matters when in use.
            launch {
                EngineHolder.foreground.collect { fg ->
                    if (fg) acquireMulticastLock() else releaseMulticastLock()
                }
            }
        }
    }

    /** Watch connectivity so the engine can recover after a network switch (and set
     * our VpnService's underlying networks for correct metering/attribution). */
    private fun startNetworkMonitor() {
        if (networkMonitor != null) return
        networkMonitor = NetworkMonitor(
            applicationContext,
            onNetworkChanged = { EngineHolder.onNetworkChanged(applicationContext) },
            onUnderlyingNetworks = { nets ->
                runCatching { setUnderlyingNetworks(nets) }
            },
            ourTunnelActive = { EngineHolder.isTunnelActive() },
        ).also { it.start() }
    }

    /** Screen on/off drives the engine's pace (the other half of "foreground"). */
    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> EngineHolder.setScreenInteractive(true)
                    Intent.ACTION_SCREEN_OFF -> EngineHolder.setScreenInteractive(false)
                }
            }
        }
        // Guarded: an exception here previously escaped ensureStarted() *after*
        // `started` latched, silently skipping the network monitor registration —
        // an engine with no connectivity recovery at all.
        runCatching {
            registerReceiver(
                r,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                },
            )
        }.onSuccess { screenReceiver = r }
            .onFailure { Log.w(TAG, "screen receiver failed; pace follows activity only", it) }
    }

    /** Build the VPN interface for our virtual IP and hand its fd to the engine.
     * Consent must already be granted (the caller checks `VpnService.prepare`). */
    private fun establishTun(ip: String, mtu: Int) {
        runCatching {
            val builder = Builder()
                .setSession("Nullgate")
                .addAddress(ip, 24)
                .addRoute(VIRTUAL_SUBNET, 24)
                .setMtu(mtu)
            // Exclude *ourselves* from our own tunnel. iroh advertises every local
            // interface address as a direct-address candidate, our TUN's 10.99.0.x
            // among them, and every member routes the whole /24 — so peers dial us
            // at our virtual IP, iroh treats that as a *direct* path (preferring it
            // over the relay), and the mesh's own QUIC packets get re-encapsulated
            // into the mesh. That loop is self-feeding: each keepalive it carries is
            // itself re-tunnelled. The engine refuses to select or forward such a
            // path (`relays::VirtualSubnet`, `router::is_own_underlay`); this makes
            // it impossible here at the OS level, which is what Tailscale does too.
            // Cost: the Nullgate app itself can no longer reach 10.99.0.x. It has no
            // reason to — routing is for other apps, and the engine's own traffic is
            // exactly what must stay off the tunnel.
            runCatching { builder.addDisallowedApplication(packageName) }
                .onFailure { Log.w(TAG, "could not exclude ourselves from the tunnel", it) }
            // Don't route DNS or other traffic — split tunnel for the /24 only.
            val pfd = builder.establish()
                ?: error("VpnService.establish() returned null (permission revoked?)")
            // Ownership of the fd transfers to Rust (detachFd); it closes it on drop.
            EngineHolder.attachTun(pfd.detachFd())
            EngineHolder.noteTunnelActive(true)
            Log.i(TAG, "VPN established at $ip/24 (mtu $mtu)")
        }.onFailure {
            Log.e(TAG, "establishTun failed", it)
            // The engine latched tun_attempted when it asked for this tunnel;
            // detaching resets that latch so a later tick re-emits
            // TunSetupRequired and the attempt repeats — a failed establish used
            // to leave routing silently dead until a manual offline/online.
            EngineHolder.detachTun()
        }
    }

    /** Drop routing without stopping the engine (the engine clears its own TUN; this
     * is here for an explicit teardown / onRevoke). */
    private fun stopRouting() {
        EngineHolder.detachTun()
    }

    /** The system or user revoked the VPN (e.g. another VPN took over). */
    override fun onRevoke() {
        Log.i(TAG, "VPN revoked by system/user")
        // Quiesce fully while the foreign VPN owns routing (drops the mesh + tunnel,
        // saving battery). EngineHolder auto-resumes once connectivity returns.
        EngineHolder.onVpnRevoked()
        super.onRevoke()
    }

    override fun onDestroy() {
        started = false
        starting = false
        HealthCheckReceiver.cancel(applicationContext)
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        networkMonitor?.stop()
        networkMonitor = null
        releaseMulticastLock()
        scope.cancel()
        EngineHolder.stop()
        super.onDestroy()
    }

    // --- notification ------------------------------------------------------

    private fun stateText(st: NetworkStatus?): String = when {
        st == null -> "Not connected to a network"
        !st.online -> "Disconnected · ${st.name}"
        st.routing -> {
            val online = st.members.count { it.online && !it.isSelf }
            "Connected · ${st.name} · $online peer(s) online"
        }
        else -> "Connected · ${st.name} · routing off"
    }

    private fun buildNotification(stateText: String): Notification {
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(stateText)
            .setSmallIcon(R.drawable.ic_stat_nullgate)
            .setOngoing(true)
            .setContentIntent(tap)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundCompat(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            // The same long-lived service owns the authenticated engine, TUN and the
            // optional microphone. Declaring both types keeps Android 14+ from
            // stopping an active voice session when the Activity is backgrounded.
            val types = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                if (VoiceChat.active.value && VoiceChat.hasPermission(applicationContext)) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
            startForeground(
                NOTIF_ID,
                n,
                types,
            )
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun acquireMulticastLock() {
        if (multicastLock != null) return
        runCatching {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifi.createMulticastLock("nullgate.mdns").apply {
                setReferenceCounted(false)
                acquire()
                multicastLock = this
            }
        }.onFailure { Log.w(TAG, "could not acquire multicast lock for LAN discovery", it) }
    }

    private fun releaseMulticastLock() {
        multicastLock?.let { lock -> runCatching { if (lock.isHeld) lock.release() } }
        multicastLock = null
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_net),
                NotificationManager.IMPORTANCE_LOW
            )
            notificationManager().createNotificationChannel(ch)
        }
    }

    private fun notificationManager() =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val TAG = "NullgateVpn"
        private const val CHANNEL_ID = "nullgate.net"
        private const val NOTIF_ID = 1
        private const val VIRTUAL_SUBNET = "10.99.0.0"
        const val ACTION_ESTABLISH = "io.github.steeb_k.nullgate.action.ESTABLISH"
        const val ACTION_STOP = "io.github.steeb_k.nullgate.action.STOP"
        const val ACTION_VOICE_ACTIVE = "io.github.steeb_k.nullgate.action.VOICE_ACTIVE"
        const val EXTRA_IP = "ip"
        const val EXTRA_MTU = "mtu"

        /** Start (or ensure) the service hosting the engine. */
        fun start(context: Context) {
            val i = Intent(context, NullgateVpnService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        /** Ask the service to build the TUN for `ip`/24 (consent already granted). */
        fun establishTun(context: Context, ip: String, mtu: Int) {
            val i = Intent(context, NullgateVpnService::class.java)
                .setAction(ACTION_ESTABLISH)
                .putExtra(EXTRA_IP, ip)
                .putExtra(EXTRA_MTU, mtu)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        /** Promote the already-running service to the microphone FGS type. */
        fun promoteForVoice(context: Context) {
            val i = Intent(context, NullgateVpnService::class.java).setAction(ACTION_VOICE_ACTIVE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }

        /** Stop the service entirely (and thus the engine). */
        fun stop(context: Context) {
            context.startService(
                Intent(context, NullgateVpnService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}

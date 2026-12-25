package io.github.steeb_k.nullgate.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.steeb_k.nullgate.engine.EngineHolder
import io.github.steeb_k.nullgate.engine.LocalProfile
import io.github.steeb_k.nullgate.engine.VoiceChat
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus
import kotlin.math.abs

@Composable
fun AppScreen(
    onScanTicket: ((String?) -> Unit) -> Unit,
    onEnableRouting: () -> Unit,
    onVoiceChat: () -> Unit,
    incomingInvite: String? = null,
    onInviteConsumed: () -> Unit = {},
) {
    val status by EngineHolder.status.collectAsState()
    val needsConsent by EngineHolder.needsVpnConsent.collectAsState()
    val profile by EngineHolder.activeProfile.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    val isTablet = LocalConfiguration.current.screenWidthDp >= 600
    LaunchedEffect(incomingInvite) {
        incomingInvite?.let {
            dialog = Dialog.Join(it)
            onInviteConsumed()
        }
    }
    val runAction: (suspend () -> Unit) -> Unit = { action ->
        scope.launch { runCatching { action() }.onFailure { snackbar.showSnackbar(it.message ?: "Action failed") } }
    }
    LaunchedEffect(Unit) { EngineHolder.toasts.collect { snackbar.showSnackbar(it) } }

    val destinations = remember {
        listOf(
            FluxNavItem("Home", Icons.Default.Home),
            FluxNavItem("Network", Icons.Default.Lan),
            FluxNavItem("Members", Icons.Default.People),
            FluxNavItem("Chat", Icons.Default.Chat),
            FluxNavItem("Settings", Icons.Default.Tune),
        )
    }

    // While typing in chat the dock folds away and the chat owns the IME inset,
    // so the composer sits flush on the keyboard instead of floating above it.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val chatTyping = tab == 3 && imeVisible
    val showBottomBar = !isTablet && !chatTyping

    Scaffold(
        containerColor = FluxInk,
        contentWindowInsets = if (tab == 3) {
            WindowInsets.statusBars.only(WindowInsetsSides.Top)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
                FluxDock(destinations, tab) { tab = it }
            }
        },
    ) { pad ->
        FluxBackdrop(profile.backgroundBase64, profile.backgroundVideoUri, Modifier.fillMaxSize().padding(pad)) {
            Column(Modifier.fillMaxSize()) {
                if (!chatTyping) FluxTopBar(profile, status?.online == true) { dialog = Dialog.Profile }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val tablet = maxWidth >= 600.dp
                    Row(Modifier.fillMaxSize()) {
                        if (tablet) FluxRail(destinations, tab) { tab = it }
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                val forward = targetState > initialState
                                (
                                    fadeIn(tween(260)) +
                                        slideInHorizontally(
                                            animationSpec = spring(dampingRatio = .70f, stiffness = 300f),
                                        ) { if (forward) it * 2 / 3 else -it * 2 / 3 } +
                                        scaleIn(
                                            initialScale = .84f,
                                            animationSpec = spring(dampingRatio = .58f, stiffness = 360f),
                                        )
                                    ) togetherWith (
                                    fadeOut(tween(150)) +
                                        slideOutHorizontally(tween(260)) { if (forward) -it * 2 / 5 else it * 2 / 5 } +
                                        scaleOut(targetScale = .90f, animationSpec = tween(220))
                                    )
                            },
                            label = "flux-tab",
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (tablet) Modifier else Modifier.pointerInput(tab) {
                                        var distance = 0f
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { _, amount -> distance += amount },
                                            onDragEnd = {
                                                if (abs(distance) > 72f) {
                                                    tab = (tab + if (distance < 0) 1 else -1)
                                                        .coerceIn(0, destinations.lastIndex)
                                                }
                                            },
                                        )
                                    }
                                ),
                        ) { selected ->
                            when (selected) {
                                0 -> HomeTab(
                                    status = status,
                                    profile = profile,
                                    onNetwork = { tab = 1 },
                                    onMembers = { tab = 2 },
                                    onChat = { tab = 3 },
                                    onSettings = { tab = 4 },
                                    onProfile = { dialog = Dialog.Profile },
                                    onToggle = { runAction { EngineHolder.setOnline(it) } },
                                )
                                1 -> NetworkTab(
                                    status, profile, needsConsent, onEnableRouting,
                                    onToggle = { runAction { EngineHolder.setOnline(it) } },
                                    onMember = { dialog = Dialog.MemberDetail(it) },
                                    onCreate = { dialog = Dialog.CreateNetwork },
                                    onJoin = { dialog = Dialog.Join() },
                                    onAddFriend = { dialog = Dialog.FriendInvite },
                                )
                                2 -> MembersTab(status, onMember = { dialog = Dialog.MemberDetail(it) })
                                3 -> ChatTab(status, bottomBarVisible = showBottomBar)
                                else -> SettingsTab(status, onAction = { dialog = it }, onVoiceChat = onVoiceChat)
                            }
                        }
                    }
                }
            }
        }
    }
    AppDialogs(dialog, status, { dialog = null }, onScanTicket, runAction, snackbar, { dialog = it })
}

// ---------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------

@Composable
private fun HomeTab(
    status: NetworkStatus?,
    profile: LocalProfile,
    onNetwork: () -> Unit,
    onMembers: () -> Unit,
    onChat: () -> Unit,
    onSettings: () -> Unit,
    onProfile: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val online = status?.online == true
    val accent = MaterialTheme.colorScheme.primary
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FluxSurface(glow = accent, corner = 32.dp, padding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "PRIVATE NETWORK",
                            color = if (online) accent else FluxViolet,
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (status == null) "Build your private world" else status.name,
                            color = FluxText,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (status == null) "A calm command center for your P2P devices."
                            else "${status.members.size} devices · ${status.selfIp ?: "IP pending"}",
                            color = FluxMuted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FluxChip(
                                if (online) "LIVE" else "STANDBY",
                                if (online) FluxMint else FluxMuted,
                            )
                            if (status != null) {
                                FluxChip(
                                    if (status.routing) "Routing on" else "Routing off",
                                    if (status.routing) accent else FluxMuted,
                                )
                            }
                        }
                    }
                    FluxOrb(online, size = 104.dp)
                }
                Spacer(Modifier.height(6.dp))
                FluxEnergyLine(
                    online = online,
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                    height = 24.dp,
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = .12f), Color.Transparent),
                            )
                        ),
                )
                Spacer(Modifier.height(10.dp))
                FluxToggle(online, onToggle)
            }
        }
        item { StatsRow(status) }
        item { FluxSectionTitle("Command deck", "swipe to switch") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FluxActionTile(
                    "Network",
                    "Members, routing and tickets",
                    Icons.Default.Lan,
                    accent,
                    onNetwork,
                    Modifier.weight(1f),
                    index = 1,
                )
                FluxActionTile(
                    "Members",
                    "Live presence and latency",
                    Icons.Default.People,
                    FluxViolet,
                    onMembers,
                    Modifier.weight(1f),
                    index = 2,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FluxActionTile(
                    "Chat",
                    "Group chat, photos and voice",
                    Icons.Default.Chat,
                    FluxMint,
                    onChat,
                    Modifier.weight(1f),
                    index = 3,
                )
                FluxActionTile(
                    "Settings",
                    "Identity, voice and relays",
                    Icons.Default.Tune,
                    FluxRose,
                    onSettings,
                    Modifier.weight(1f),
                    index = 4,
                )
            }
        }
        item { FluxSectionTitle("Active identity") }
        item { IdentityCard(profile, onProfile) }
        item {
            Text(
                "GVAN 1.9.3 · made by sham & slanZN",
                color = FluxMuted.copy(alpha = .65f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun StatsRow(status: NetworkStatus?) {
    val accent = MaterialTheme.colorScheme.primary
    val online = status?.members?.count { it.online } ?: 0
    val total = status?.members?.size ?: 0
    val bestPing = status?.members?.mapNotNull { it.pingMs?.toInt() }?.minOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        StatPill("$total", "devices", accent, Modifier.weight(1f))
        StatPill("$online", "online", FluxMint, Modifier.weight(1f))
        StatPill(
            if (bestPing != null) "$bestPing" else "—",
            if (bestPing != null) "ms best" else "latency",
            if (bestPing != null && bestPing < 120) FluxViolet else FluxAmber,
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatPill(value: String, label: String, tint: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(FluxPanel.copy(alpha = .78f))
            .border(1.dp, tint.copy(alpha = .22f), RoundedCornerShape(18.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = tint, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            label,
            color = FluxMuted,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun IdentityCard(profile: LocalProfile, onClick: () -> Unit) {
    FluxSurface(Modifier.fillMaxWidth(), onClick = onClick, corner = 24.dp, padding = 15.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FluxAvatar(
                bitmap = profile.avatarBase64?.let { decodeAvatar(it) },
                size = 50.dp,
                label = profile.displayName,
            )
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text(
                    profile.displayName.ifBlank { "Unnamed profile" },
                    color = FluxText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    profile.bio.ifBlank { "Add a short bio to your network identity" },
                    color = FluxMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Network
// ---------------------------------------------------------------------------

@Composable
private fun NetworkTab(
    status: NetworkStatus?,
    profile: LocalProfile,
    needsConsent: Boolean,
    onEnableRouting: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onMember: (MemberView) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onAddFriend: () -> Unit,
) {
    val speakingPeers by VoiceChat.speakingPeers.collectAsState()
    val localSpeaking by VoiceChat.localSpeaking.collectAsState()
    if (status == null) {
        NoNetwork(onCreate, onJoin)
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NetworkHero(status, profile, needsConsent, onEnableRouting, onToggle, onAddFriend)
        }
        item { FluxSectionTitle("Members on this network", "${status.members.size}") }
        items(status.members, key = { it.nodeId }) { member ->
            MemberCard(
                member,
                onMember,
                speakingPeers.contains(member.nodeId) || (member.isSelf && localSpeaking),
                Modifier.animateItem(),
            )
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun NetworkHero(
    status: NetworkStatus,
    profile: LocalProfile,
    needsConsent: Boolean,
    onEnableRouting: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onAddFriend: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val role = status.members.firstOrNull { it.isSelf }?.profileKind
        ?: status.selfRole.takeIf { it.isNotBlank() }
        ?: "guest"
    FluxSurface(glow = accent, corner = 30.dp, padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FluxAvatar(
                bitmap = profile.avatarBase64?.let { decodeAvatar(it) },
                size = 62.dp,
                label = profile.displayName,
                online = status.online,
            )
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(
                    status.name,
                    color = FluxText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    profile.displayName.ifBlank { "Unnamed profile" },
                    color = accent,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${role.replaceFirstChar { it.uppercase() }} · ${profile.bio.ifBlank { "No bio yet" }}",
                    color = FluxMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FluxChip("${status.members.size} devices", accent)
            FluxChip(status.selfIp ?: "No virtual IP", FluxMuted)
            FluxChip(if (status.frozen) "Frozen" else "Open", if (status.frozen) FluxAmber else FluxMint)
        }
        Spacer(Modifier.height(8.dp))
        FluxToggle(status.online, onToggle)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onAddFriend,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = FluxInk,
                ),
            ) { Text("Add friend", fontWeight = FontWeight.Bold) }
            AnimatedVisibility(
                visible = status.online && !status.routing,
                modifier = Modifier.weight(1f),
                enter = fadeIn(tween(220)) + scaleIn(initialScale = .92f),
                exit = fadeOut(tween(160)) + scaleOut(targetScale = .94f),
            ) {
                OutlinedButton(
                    onClick = onEnableRouting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (needsConsent) "Enable · VPN" else "Enable routing", maxLines = 1) }
            }
        }
    }
}

@Composable
private fun MemberCard(
    m: MemberView,
    onMember: (MemberView) -> Unit,
    speaking: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ping = m.pingMs?.toInt()
    val pingTint = when {
        ping == null -> FluxMuted
        ping < 80 -> FluxMint
        ping < 180 -> FluxAmber
        else -> FluxRose
    }
    FluxSurface(modifier.fillMaxWidth(), onClick = { onMember(m) }, corner = 24.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FluxAvatar(
                bitmap = m.profileAvatar?.let {
                    android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap()
                },
                size = 50.dp,
                label = m.profileName ?: m.hostname ?: "?",
                online = m.online,
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (m.profileName ?: m.hostname ?: m.nodeId.take(10)) + if (m.isSelf) "  (you)" else "",
                        color = FluxText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (speaking) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = "Speaking",
                            tint = FluxMint,
                            modifier = Modifier.padding(start = 6.dp).size(15.dp),
                        )
                    }
                }
                Text(
                    listOfNotNull(
                        m.profileKind?.replaceFirstChar { it.uppercase() },
                        m.virtualIp,
                        m.role.takeIf { it.isNotBlank() },
                    ).joinToString("  ·  "),
                    color = accent,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    m.profileBio.orEmpty().ifBlank { "No bio shared" },
                    color = FluxMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (m.online) "ONLINE" else "AWAY",
                    color = if (m.online) FluxMint else FluxMuted,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = .6.sp),
                    fontWeight = FontWeight.Bold,
                )
                if (m.online && ping != null) {
                    Spacer(Modifier.height(4.dp))
                    FluxChip("$ping ms", pingTint)
                }
                m.direct?.let { direct ->
                    Spacer(Modifier.height(4.dp))
                    FluxChip(
                        if (direct) "Direct" else "Relay",
                        if (direct) FluxMint else FluxAmber,
                    )
                }
            }
        }
    }
}

@Composable
private fun MembersTab(status: NetworkStatus?, onMember: (MemberView) -> Unit) {
    val speakingPeers by VoiceChat.speakingPeers.collectAsState()
    val localSpeaking by VoiceChat.localSpeaking.collectAsState()
    if (status == null) {
        EmptyState("Join a network to view the members list")
        return
    }
    val online = status.members.count { it.online }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(
                    "Members",
                    color = FluxText,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "$online of ${status.members.size} online · names, roles, avatars and latency shared by the network",
                    color = FluxMuted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        items(status.members, key = { it.nodeId }) { member ->
            MemberCard(
                member,
                onMember,
                speakingPeers.contains(member.nodeId) || (member.isSelf && localSpeaking),
                Modifier.animateItem(),
            )
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun EmptyState(text: String) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FluxBeacon(Icons.Default.Devices, size = 128.dp, online = false)
        Spacer(Modifier.height(14.dp))
        Text(text, color = FluxMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun NoNetwork(onCreate: () -> Unit, onJoin: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxSize().padding(26.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FluxOrb(online = false, size = 168.dp)
        Spacer(Modifier.height(4.dp))
        FluxEnergyLine(
            online = false,
            modifier = Modifier.width(220.dp).height(24.dp),
            height = 24.dp,
            alpha = .7f,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Your private network",
            color = FluxText,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            "Create a P2P network or join with a five-character code.",
            color = FluxMuted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        Button(
            onClick = onCreate,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = FluxInk),
        ) { Text("Create network", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onJoin,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
        ) { Text("Join with a code") }
    }
}

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

@Composable
private fun SettingsTab(status: NetworkStatus?, onAction: (Dialog) -> Unit, onVoiceChat: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(
                    "Settings",
                    color = FluxText,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Identity, network, voice and relays.",
                    color = FluxMuted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        item { FluxSectionTitle("Identity") }
        item {
            SettingButton(
                "Profile",
                "Edit shared picture, name and short bio",
                Icons.Default.AccountCircle,
                onClick = { onAction(Dialog.Profile) },
            )
        }
        item { AccentPickerCard() }
        item { FluxSectionTitle("Voice") }
        item { VoicePanel(status, onVoiceChat) }
        item { FluxSectionTitle("Network") }
        if (status != null) {
            item {
                SettingButton(
                    "Add friend",
                    "Invite a device with a 5-character code",
                    Icons.Default.PersonAdd,
                    onClick = { onAction(Dialog.FriendInvite) },
                )
            }
        }
        item {
            SettingButton(
                "Network settings",
                "Rename, freeze, tickets and administration",
                Icons.Default.Lan,
                onClick = { onAction(Dialog.Settings) },
            )
        }
        item {
            SettingButton(
                "Activity log",
                "Review authenticated network events",
                Icons.Default.History,
                onClick = { onAction(Dialog.AuditLog) },
            )
        }
        item {
            SettingButton(
                "Relay servers",
                "Configure GVAN device-level relay fallback",
                Icons.Default.Dns,
                onClick = { onAction(Dialog.Relays) },
            )
        }
        if (status != null) {
            item { FluxSectionTitle("Danger zone") }
            item {
                SettingButton(
                    "Delete network",
                    if (status.isOriginator) "Dissolve this network for every device" else "Remove this device from the network",
                    Icons.Default.Delete,
                    onClick = { onAction(Dialog.Delete) },
                    accent = FluxRose,
                )
            }
            item {
                SettingButton(
                    "Leave network",
                    "Disconnect this device from the current network",
                    Icons.Default.Logout,
                    onClick = { onAction(Dialog.Leave) },
                    accent = FluxAmber,
                )
            }
        }
        item { FluxSectionTitle("About") }
        item {
            SettingButton(
                "Update info",
                "What's new in this build",
                Icons.Default.Info,
                onClick = { onAction(Dialog.UpdateInfo) },
            )
        }
        item {
            Text(
                "GVAN 1.9.3 · made by sham & slanZN",
                color = FluxMuted.copy(alpha = .7f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun SettingButton(
    title: String,
    detail: String,
    icon: ImageVector,
    onClick: () -> Unit,
    accent: Color = Color.Unspecified,
) {
    val tint = if (accent == Color.Unspecified) MaterialTheme.colorScheme.primary else accent
    FluxSurface(Modifier.fillMaxWidth().heightIn(min = 72.dp), onClick = onClick, corner = 22.dp, padding = 13.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = .14f))
                    .border(1.dp, tint.copy(alpha = .30f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    title,
                    color = FluxText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    detail,
                    color = FluxMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = FluxMuted.copy(alpha = .7f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun AccentPickerCard() {
    val mode by AccentStore.mode.collectAsState()
    val custom by AccentStore.custom.collectAsState()
    val accent = rememberAccentColor()
    var showHue by remember { mutableStateOf(false) }
    var hue by remember(custom) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(custom, hsv)
        mutableStateOf(hsv[0])
    }
    FluxSurface(Modifier.fillMaxWidth(), corner = 24.dp, padding = 16.dp) {
        Text(
            "Accent color",
            color = FluxText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Pick a colour or let the whole interface cycle as a rainbow.",
            color = FluxMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentStore.presets.forEach { preset ->
                val selected = mode == preset.id
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(preset.color)
                        .then(
                            if (selected) Modifier.border(2.dp, Color.White.copy(alpha = .9f), CircleShape)
                            else Modifier
                        )
                        .clickable { AccentStore.setMode(preset.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Text(
                            "✓",
                            color = Color(0xFF04121A),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                        )
                    )
                    .clickable { AccentStore.setMode(AccentStore.RAINBOW) },
                contentAlignment = Alignment.Center,
            ) {
                if (mode == AccentStore.RAINBOW) {
                    Text("✓", color = Color.Black, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .clickable { showHue = !showHue },
                contentAlignment = Alignment.Center,
            ) {
                if (mode == AccentStore.CUSTOM) {
                    Text("✓", color = Color(0xFF04121A), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            when (mode) {
                AccentStore.RAINBOW -> "Rainbow · animated"
                AccentStore.CUSTOM -> "Custom colour"
                else -> "Preset · " + (AccentStore.presets.firstOrNull { it.id == mode }?.label ?: "Cyan")
            },
            color = FluxMuted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (showHue) {
            Slider(
                value = hue,
                onValueChange = {
                    hue = it
                    AccentStore.setCustom(android.graphics.Color.HSVToColor(floatArrayOf(it, 0.62f, 1f)))
                },
                valueRange = 0f..360f,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun VoicePanel(status: NetworkStatus?, onToggle: () -> Unit) {
    val context = LocalContext.current
    val active by VoiceChat.active.collectAsState()
    val starting by VoiceChat.starting.collectAsState()
    val error by VoiceChat.error.collectAsState()
    val muted by VoiceChat.muted.collectAsState()
    val route by VoiceChat.route.collectAsState()
    val speakingPeers by VoiceChat.speakingPeers.collectAsState()
    val localSpeaking by VoiceChat.localSpeaking.collectAsState()
    val voiceLevel by VoiceChat.voiceLevel.collectAsState()
    val speakingNames = status?.members
        ?.filter { it.nodeId in speakingPeers }
        ?.map { it.profileName ?: it.hostname ?: "Member" }
        .orEmpty()
    val onlineMembers = status?.members?.count { it.online && !it.isSelf } ?: 0

    val online = status?.online == true
    LaunchedEffect(online) {
        if (!online && active) {
            VoiceChat.stop()
        }
    }

    val pulse by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 900),
        label = "voice-pulse",
    )
    val accent = MaterialTheme.colorScheme.primary
    val liveTint = if (active) FluxMint else accent

    FluxSurface(Modifier.fillMaxWidth(), glow = liveTint, corner = 24.dp, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(56.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                liveTint.copy(alpha = if (active) 0.25f else 0.05f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .clip(CircleShape)
                    .border(if (active) 2.5.dp else 1.5.dp, liveTint, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .graphicsLayer {
                            scaleX = 1f + pulse * 0.12f
                            scaleY = 1f + pulse * 0.12f
                        }
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    liveTint.copy(alpha = if (active) 0.35f else 0.1f),
                                    Color.Transparent,
                                ),
                            )
                        ),
                )
                Icon(
                    Icons.Default.Mic,
                    contentDescription = "Voice chat indicator",
                    tint = liveTint,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text(
                    "Voice chat",
                    color = FluxText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    when {
                        starting -> "Starting microphone…"
                        active && muted -> "Live · microphone muted"
                        active -> "Live · microphone on"
                        onlineMembers == 0 -> "Join a network to use voice chat"
                        else -> "$onlineMembers member${if (onlineMembers == 1) "" else "s"} ready for voice"
                    },
                    color = FluxMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (active) {
                Column(
                    Modifier.width(48.dp).height(28.dp).padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    VoiceWaveform(voiceLevel, localSpeaking || active)
                }
                Text(
                    if (muted) "MUTED" else "LIVE",
                    color = if (muted) FluxMuted else FluxMint,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onToggle,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (active) FluxMint else accent,
                    contentColor = FluxInk,
                ),
            ) {
                Text(
                    when {
                        starting -> "Cancel"
                        active -> "Stop voice"
                        else -> "Start voice"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
            if (active) {
                OutlinedButton(onClick = { VoiceChat.setMuted(!muted) }, shape = RoundedCornerShape(16.dp)) {
                    Text(if (muted) "Unmute" else "Mute")
                }
            }
        }
        AnimatedVisibility(
            visible = active,
            enter = fadeIn() + slideInVertically { it / 4 },
            exit = fadeOut() + slideOutVertically { it / 4 },
        ) {
            Column(Modifier.padding(top = 10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = route == "speaker",
                        onClick = { VoiceChat.setSpeakerOutput(context, true) },
                        label = { Text("Speaker") },
                    )
                    FilterChip(
                        selected = route == "earpiece",
                        onClick = { VoiceChat.setSpeakerOutput(context, false) },
                        label = { Text("Earpiece") },
                    )
                }
                Text(
                    when {
                        localSpeaking -> "You are speaking"
                        speakingNames.isNotEmpty() -> speakingNames.joinToString(", ") + " speaking"
                        else -> "Connected · listening"
                    },
                    color = if (localSpeaking || speakingNames.isNotEmpty()) FluxMint else FluxMuted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** Animated voice waveform: five bars whose height rises with the mic level. */
@Composable
private fun VoiceWaveform(level: Int, active: Boolean) {
    val targets = listOf(0.45f, 0.7f, 1.0f, 0.75f, 0.5f)
    val normLevel = level.coerceIn(0, 2000) / 2000f
    Row(
        Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        repeat(5) { i ->
            val barHeight by animateFloatAsState(
                targetValue = (normLevel * targets[i] * 28f).coerceIn(2f, 28f),
                animationSpec = tween(durationMillis = 60 + (i * 15)),
                label = "voice-bar-$i",
            )
            Box(
                Modifier
                    .size(6.dp, barHeight.dp)
                    .background(if (active) FluxMint else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}

package io.github.steeb_k.nullgate.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import io.github.steeb_k.nullgate.engine.EngineHolder
import io.github.steeb_k.nullgate.engine.LocalProfile
import io.github.steeb_k.nullgate.engine.VoiceChat
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus

// ---------------------------------------------------------------------------
// GVAN "Aurora" next-generation fluid UI.
//
// Visual overhaul of the 1.9.1 Neural Dark skin. Everything below keeps the
// exact same state wiring, engine callbacks and public surface as before —
// only the look, motion and micro-interactions change.
// ---------------------------------------------------------------------------

private val AuroraNight = Color(0xFF060913)
private val AuroraDeep = Color(0xFF0B1230)
private val AuroraPanel = Color(0xFF0D1426)
private val AuroraPanelBright = Color(0xFF152040)
private val AuroraMint = Color(0xFF6DF2D8)
private val AuroraBlue = Color(0xFF9DB4FF)
private val AuroraDusk = Color(0xFFFFB86B)
private val AuroraGlow = Color(0xFF63F5B0)
private val AuroraRose = Color(0xFFFF8EC8)
private val AuroraText = Color(0xFFF4F6FF)
private val AuroraMuted = Color(0xFFA9B6D6)

private val NavGradient = listOf(AuroraMint, AuroraBlue)

private data class NavDestination(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun AppScreen(
    onScanTicket: ((String?) -> Unit) -> Unit,
    onEnableRouting: () -> Unit,
    onVoiceChat: () -> Unit,
    onVoiceTest: () -> Unit,
    incomingInvite: String? = null,
    onInviteConsumed: () -> Unit = {},
) {
    val status by EngineHolder.status.collectAsState()
    val pendingJoins by EngineHolder.pendingJoins.collectAsState()
    val joinSas by EngineHolder.joinSas.collectAsState()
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
            NavDestination("Home", Icons.Default.Home),
            NavDestination("Network", Icons.Default.Lan),
            NavDestination("Members", Icons.Default.People),
            NavDestination("Chat", Icons.Default.Chat),
            NavDestination("Settings", Icons.Default.Tune),
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!isTablet) {
                FluidBottomNav(
                    destinations = destinations,
                    selected = tab,
                    onSelect = { tab = it },
                )
            }
        },
    ) { pad ->
        AuroraBackdrop(profile.backgroundBase64, Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(pad)) {
                AuroraHeader(profile, status, onProfile = { dialog = Dialog.Profile })
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val tablet = maxWidth >= 600.dp
                    Row(Modifier.fillMaxSize()) {
                        if (tablet) {
                            NavigationRail(
                                containerColor = Color.Transparent,
                            ) {
                                destinations.forEachIndexed { index, destination ->
                                    NavigationRailItem(
                                        selected = tab == index,
                                        onClick = { tab = index },
                                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                                        label = { Text(destination.label) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = AuroraNight,
                                            selectedTextColor = AuroraNight,
                                            indicatorColor = AuroraMint,
                                            unselectedIconColor = AuroraMuted,
                                            unselectedTextColor = AuroraMuted,
                                        ),
                                    )
                                }
                            }
                        }
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                ((fadeIn(tween(260)) + scaleIn(initialScale = .96f, animationSpec = spring(dampingRatio = .8f, stiffness = 380f)) + slideInHorizontally { it / 9 }) togetherWith
                                    (fadeOut(tween(180)) + scaleOut(targetScale = .97f) + slideOutHorizontally { -it / 9 }))
                                    .using(SizeTransform(clip = false))
                            },
                            label = "fluid-dashboard-tab",
                            modifier = Modifier
                                .weight(1f)
                                .then(if (tablet) Modifier else Modifier.pointerInput(tab) {
                                    var distance = 0f
                                    detectHorizontalDragGestures(
                                        onHorizontalDrag = { _, amount -> distance += amount },
                                        onDragEnd = {
                                            if (abs(distance) > 72f) {
                                                tab = (tab + if (distance < 0) 1 else -1).coerceIn(0, destinations.lastIndex)
                                            }
                                        },
                                    )
                                }),
                        ) { selected ->
                            when (selected) {
                        0 -> HomeTab(
                            status = status,
                            profile = profile,
                            onNetwork = { tab = 1 },
                            onSettings = { tab = 4 },
                            onProfile = { dialog = Dialog.Profile },
                            onToggle = { runAction { EngineHolder.setOnline(it) } },
                            onVoiceChat = onVoiceChat,
                            onVoiceTest = onVoiceTest,
                        )
                        1 -> NetworkTab(
                            status, profile, pendingJoins, needsConsent, onEnableRouting,
                            onToggle = { runAction { EngineHolder.setOnline(it) } },
                            onMember = { dialog = Dialog.MemberDetail(it) },
                            onApprove = { runAction { EngineHolder.approveJoin(it.nodeId) } },
                            onDeny = { runAction { EngineHolder.denyJoin(it.nodeId) } },
                            onCreate = { dialog = Dialog.CreateNetwork },
                            onJoin = { dialog = Dialog.Join() },
                            onAddFriend = { dialog = Dialog.FriendInvite },
                        )
                        2 -> MembersTab(status, onMember = { dialog = Dialog.MemberDetail(it) })
                        3 -> ChatTab(status)
                        else -> SettingsTab(status, onAction = { dialog = it }, onVoiceChat = onVoiceChat, onVoiceTest = onVoiceTest, onRefresh = EngineHolder::refreshUi)
                            }
                        }
                    }
                }
                Text(
                    "This was made by sham and as the owner of the nullgate discord community server",
                    color = AuroraMuted.copy(alpha = .8f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp),
                    maxLines = 2,
                )
            }
        }
    }
    joinSas?.let { JoinSasDialog(it) { EngineHolder.clearJoinSas() } }
    AppDialogs(dialog, status, { dialog = null }, onScanTicket, runAction, snackbar, { dialog = it })
}

// ---------------------------------------------------------------------------
// Backdrop: layered drifting aurora washes over a deep-space base.
// ---------------------------------------------------------------------------

@Composable
private fun AuroraBackdrop(backgroundBase64: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val transition = rememberInfiniteTransition(label = "aurora-field")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(12000), RepeatMode.Reverse),
        label = "aurora-drift",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(5200), RepeatMode.Reverse),
        label = "aurora-pulse",
    )
    val sweep by transition.animateFloat(
        initialValue = -0.15f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(17000), RepeatMode.Restart),
        label = "aurora-sweep",
    )
    Box(
        modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(AuroraNight, AuroraDeep, Color(0xFF12102E), AuroraNight),
                    start = androidx.compose.ui.geometry.Offset(drift * 720f, 0f),
                    end = androidx.compose.ui.geometry.Offset(900f - drift * 420f, 1600f),
                )
            )
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(AuroraMint.copy(alpha = .11f * pulse), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * drift, size.height * .14f),
                        radius = maxOf(size.width, size.height) * .78f,
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(AuroraBlue.copy(alpha = .12f * pulse), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * (1f - drift), size.height * .68f),
                        radius = maxOf(size.width, size.height) * .82f,
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(AuroraDusk.copy(alpha = .05f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * sweep, size.height * .94f),
                        radius = maxOf(size.width, size.height) * .55f,
                    )
                )
            }
            .graphicsLayer { alpha = .999f },
    ) {
        backgroundBase64?.let { encoded ->
            decodeAvatar(encoded)?.let { bitmap ->
                Image(bitmap, "App background", Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .16f)
            }
        }
        Column(Modifier.fillMaxSize(), content = content)
    }
}

// ---------------------------------------------------------------------------
// Bottom navigation: a floating glass pill with a mint indicator.
// ---------------------------------------------------------------------------

@Composable
private fun FluidBottomNav(destinations: List<NavDestination>, selected: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp)) {
        NavigationBar(
            containerColor = AuroraPanel.copy(alpha = .82f),
            tonalElevation = 0.dp,
            modifier = Modifier
                .clip(RoundedCornerShape(34.dp))
                .border(1.dp, AuroraMint.copy(alpha = .18f), RoundedCornerShape(34.dp)),
        ) {
            destinations.forEachIndexed { index, destination ->
                NavigationBarItem(
                    selected = selected == index,
                    onClick = { onSelect(index) },
                    icon = {
                        Icon(
                            destination.icon,
                            contentDescription = destination.label,
                            modifier = Modifier.size(if (selected == index) 26.dp else 22.dp),
                        )
                    },
                    label = { Text(destination.label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected == index) FontWeight.Bold else FontWeight.Normal) },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = AuroraMint.copy(alpha = .92f),
                        selectedIconColor = AuroraNight,
                        selectedTextColor = AuroraMint,
                        unselectedIconColor = AuroraMuted,
                        unselectedTextColor = AuroraMuted,
                    ),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Header: wordmark, live status chip, gradient-ringed avatar.
// ---------------------------------------------------------------------------

@Composable
private fun AuroraHeader(profile: LocalProfile, status: NetworkStatus?, onProfile: () -> Unit) {
    val online = status?.online == true
    val chipColor by animateColorAsState(if (online) AuroraGlow else AuroraMuted, tween(500), label = "header-chip")
    val dotPulse by rememberInfiniteTransition(label = "dot").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dot-pulse",
    )
    val memberCount = status?.members?.size ?: 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Gdroid van", color = AuroraText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(chipColor)
                        .graphicsLayer { alpha = if (online) dotPulse else 1f },
                )
                Text(
                    if (online) "ONLINE · $memberCount peers" else "STANDBY",
                    color = chipColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Brush.sweepGradient(NavGradient)),
            )
            Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 46.dp, profile.displayName, onProfile)
        }
    }
}

// ---------------------------------------------------------------------------
// Home tab.
// ---------------------------------------------------------------------------

@Composable
private fun HomeTab(status: NetworkStatus?, profile: LocalProfile, onNetwork: () -> Unit, onSettings: () -> Unit, onProfile: () -> Unit, onToggle: (Boolean) -> Unit, onVoiceChat: () -> Unit, onVoiceTest: () -> Unit) {
    val voiceActive by VoiceChat.active.collectAsState()
    val voiceTesting by VoiceChat.testing.collectAsState()
    val listState = rememberLazyListState()
    val scrollFraction by remember { derivedStateOf { ((listState.firstVisibleItemIndex * .38f) + listState.firstVisibleItemScrollOffset / 680f).coerceIn(0f, 1f) } }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        item {
            AuroraHero(
                title = if (status == null) "Build your private world" else status.name,
                subtitle = if (status == null) "A calm command center for your P2P devices." else "${status.members.size} devices · ${status.selfIp ?: "IP pending"}",
                online = status?.online == true,
                onToggle = onToggle,
                modifier = Modifier.graphicsLayer {
                    translationY = -scrollFraction * 18.dp.toPx()
                    scaleX = 1f - scrollFraction * .025f
                    scaleY = 1f - scrollFraction * .025f
                },
            )
        }
        item { ExpressiveInputBar("Configure your private network", onClick = onSettings) }
        item { VoiceChatCard(active = voiceActive, testing = voiceTesting, onClick = onVoiceChat, onTest = onVoiceTest) }
        item { NetworkPreview(status, onNetwork) }
        item { ProfileSummary(profile, onProfile) }
    }
}

@Composable
private fun VoiceChatCard(active: Boolean, testing: Boolean, onClick: () -> Unit, onTest: () -> Unit) {
    val accent by animateColorAsState(if (active) AuroraGlow else AuroraDusk, tween(420), label = "voice-accent")
    val voiceError by VoiceChat.lastError.collectAsState()
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).animateContentSize(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = AuroraPanelBright.copy(alpha = .86f)),
    ) {
        Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(accent.copy(alpha = .16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text("Voice chat", color = AuroraText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (active) "Microphone live · tap to mute" else "Talk with authenticated network members", color = AuroraMuted, style = MaterialTheme.typography.bodySmall)
            }
            Surface(shape = RoundedCornerShape(12.dp), color = accent.copy(alpha = .16f)) {
                Text(
                    if (active) "ON" else "OFF",
                    color = accent,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        TextButton(onClick = onTest, modifier = Modifier.padding(start = 58.dp, bottom = 6.dp)) { Text(if (testing) "Testing…" else "Test voice chat") }
        voiceError?.let {
            Text(it, color = AuroraRose, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 58.dp, end = 16.dp, bottom = 10.dp))
        }
    }
}

@Composable
private fun AuroraHero(title: String, subtitle: String, online: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val glow by animateColorAsState(
        if (online) AuroraMint.copy(alpha = .34f) else AuroraBlue.copy(alpha = .20f),
        tween(700), label = "hero-glow",
    )
    val corner by animateDpAsState(if (online) 38.dp else 30.dp, spring(dampingRatio = .78f, stiffness = 420f), label = "hero-morph")
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(animationSpec = spring(dampingRatio = .82f, stiffness = 360f)),
        shape = RoundedCornerShape(corner),
        colors = CardDefaults.cardColors(containerColor = AuroraPanel.copy(alpha = .94f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    ) {
        Box {
            // Soft rim light that breathes along the top edge of the hero card.
            Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(corner)).background(
                    Brush.linearGradient(listOf(glow, Color.Transparent), end = androidx.compose.ui.geometry.Offset(0f, 460f))
                )
            )
            Column(Modifier.padding(22.dp)) {
                Text("PRIVATE NETWORK", color = if (online) AuroraMint else AuroraBlue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text(title, color = AuroraText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = AuroraMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(18.dp))
                LiquidPowerToggle(online, onToggle)
            }
        }
    }
}

@Composable
private fun ExpressiveInputBar(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(AuroraPanelBright.copy(alpha = .72f))
            .border(1.dp, AuroraMint.copy(alpha = .22f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Tune, contentDescription = null, tint = AuroraMint, modifier = Modifier.size(20.dp))
        Text(label, color = AuroraMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 11.dp).weight(1f))
        Text("OPEN", color = AuroraDusk, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun SectionLabel(text: String) { Text(text, color = AuroraText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

@Composable
private fun NetworkPreview(status: NetworkStatus?, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = AuroraPanelBright.copy(alpha = .86f))) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(NavGradient)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lan, contentDescription = null, tint = AuroraNight, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Private network", color = AuroraText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (status == null) "Create or join an authenticated P2P network" else "Manage ${status.members.size} connected member profiles", color = AuroraMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text("→", color = AuroraMint, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun ProfileSummary(profile: LocalProfile, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 50.dp, profile.displayName)
            Column(Modifier.padding(start = 13.dp).weight(1f)) {
                Text("Active identity", color = AuroraMuted, style = MaterialTheme.typography.labelSmall)
                Text(profile.displayName.ifBlank { "Unnamed profile" }, color = AuroraText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(profile.bio.ifBlank { "Add a short bio to your network identity" }, color = AuroraMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = AuroraMint)
        }
    }
}

// ---------------------------------------------------------------------------
// Network tab.
// ---------------------------------------------------------------------------

@Composable
private fun NetworkTab(status: NetworkStatus?, profile: LocalProfile, pending: List<EngineHolder.PendingJoin>, needsConsent: Boolean, onEnableRouting: () -> Unit, onToggle: (Boolean) -> Unit, onMember: (MemberView) -> Unit, onApprove: (EngineHolder.PendingJoin) -> Unit, onDeny: (EngineHolder.PendingJoin) -> Unit, onCreate: () -> Unit, onJoin: () -> Unit, onAddFriend: () -> Unit) {
    val speakingPeers by VoiceChat.speakingPeers.collectAsState()
    val localSpeaking by VoiceChat.localSpeaking.collectAsState()
    if (status == null) return NoNetwork(onCreate, onJoin)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { NetworkHero(status, profile, needsConsent, onEnableRouting, onToggle, onAddFriend) }
        if (status.selfRole != "peer" && pending.isNotEmpty()) item { pending.forEach { JoinRequestCard(it, { onApprove(it) }, { onDeny(it) }) } }
        item { SectionLabel("Members on this network") }
        items(status.members, key = { it.nodeId }) { MemberCard(it, onMember, speakingPeers.contains(it.nodeId) || (it.isSelf && localSpeaking)) }
    }
}

@Composable
private fun NetworkHero(status: NetworkStatus, profile: LocalProfile, needsConsent: Boolean, onEnableRouting: () -> Unit, onToggle: (Boolean) -> Unit, onAddFriend: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 66.dp, profile.displayName)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(status.name, color = AuroraText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(profile.displayName.ifBlank { "Unnamed profile" }, color = AuroraMint, style = MaterialTheme.typography.titleMedium)
                Text("${profile.kind.label} · ${profile.bio.ifBlank { "No bio yet" }}", color = AuroraMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("${status.members.size} devices  ·  ${status.selfIp ?: "No virtual IP"}", color = AuroraMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 16.dp))
        LiquidPowerToggle(status.online, onToggle)
        GradientButton(onAddFriend, "Add friend")
        AnimatedVisibility(status.online && !status.routing, enter = fadeIn(), exit = fadeOut()) {
            OutlinedButton(onClick = onEnableRouting, modifier = Modifier.fillMaxWidth()) { Text(if (needsConsent) "Enable routing · grant VPN" else "Enable routing") }
        }
    }
}

/** Filled button washed with the aurora gradient. */
@Composable
private fun GradientButton(onClick: () -> Unit, text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(NavGradient))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = AuroraNight, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------------
// Liquid power toggle: gradient track, springing knob with a squash.
// ---------------------------------------------------------------------------

@Composable
private fun LiquidPowerToggle(online: Boolean, onToggle: (Boolean) -> Unit) {
    val track by animateColorAsState(
        if (online) Color(0xFF1B6E60) else Color(0xFF232A4A),
        tween(420), label = "power-track",
    )
    val knob by animateColorAsState(if (online) AuroraMint else Color(0xFF9AA3C7), tween(420), label = "power-knob")
    val offset by animateDpAsState(if (online) 28.dp else 4.dp, spring(dampingRatio = .72f, stiffness = 550f), label = "power-knob-position")
    val knobScale by animateFloatAsState(
        targetValue = if (online) 1f else .92f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "power-knob-scale",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable { onToggle(!online) }
            .draggable(
                state = androidx.compose.foundation.gestures.rememberDraggableState { delta ->
                    if (delta > 0f) onToggle(true) else onToggle(false)
                },
                orientation = Orientation.Horizontal,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Connection", color = AuroraText, style = MaterialTheme.typography.labelLarge)
            AnimatedContent(online, label = "power-label") { active ->
                Text(
                    if (active) "Broadcasting securely" else "Paused for this device",
                    color = if (active) AuroraGlow else AuroraMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Box(
            Modifier.size(56.dp, 32.dp).clip(RoundedCornerShape(20.dp)).background(
                if (online) Brush.linearGradient(listOf(Color(0xFF14554B), track)) else Brush.linearGradient(listOf(track, track))
            ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset(x = offset)
                    .size(24.dp)
                    .graphicsLayer { scaleX = knobScale; scaleY = knobScale }
                    .clip(CircleShape)
                    .background(knob),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Chat tab.
// ---------------------------------------------------------------------------

@Composable
private fun ChatTab(status: NetworkStatus?) {
    val messages by EngineHolder.chatMessages.collectAsState()
    val typingUsers by EngineHolder.typingUsers.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }

    if (status == null) return EmptyState("Join a network to enter the chat")

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    LaunchedEffect(draft) {
        if (draft.isBlank()) {
            EngineHolder.setChatTyping(false)
        } else {
            EngineHolder.setChatTyping(true)
            kotlinx.coroutines.delay(1200)
            EngineHolder.setChatTyping(false)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
            Text("Chat", color = AuroraText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Authenticated text chat · ${status.members.size} ahli", color = AuroraMuted, style = MaterialTheme.typography.bodyMedium)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages, key = { "${it.timestamp}-${it.senderId}-${it.text.hashCode()}" }) { item ->
                ChatBubble(item, own = item.senderId == status.selfNodeId)
            }
        }
        if (typingUsers.isNotEmpty()) {
            Text(
                typingUsers.values.joinToString(", ") + " typing . . .",
                color = AuroraMint,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(2000) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Tulis mesej…") },
                maxLines = 4,
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AuroraPanelBright.copy(alpha = .9f),
                    unfocusedContainerColor = AuroraPanelBright.copy(alpha = .8f),
                    focusedBorderColor = AuroraMint,
                    unfocusedBorderColor = AuroraBlue.copy(alpha = .3f),
                    cursorColor = AuroraMint,
                    focusedTextColor = AuroraText,
                    unfocusedTextColor = AuroraText,
                ),
            )
            IconButton(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        EngineHolder.sendChatMessage(text)
                        draft = ""
                        scope.launch { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex) }
                    }
                },
                enabled = draft.trim().isNotEmpty(),
                modifier = Modifier.padding(start = 6.dp, bottom = 4.dp).size(52.dp).clip(CircleShape).background(
                    Brush.linearGradient(NavGradient)
                ),
            ) { Icon(Icons.Default.Send, contentDescription = "Send message", tint = AuroraNight) }
        }
    }
}

@Composable
private fun ChatBubble(item: EngineHolder.ChatItem, own: Boolean) {
    if (item.system) {
        Text(item.text, color = AuroraMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), textAlign = TextAlign.Center)
        return
    }
    val colors = listOf(Color(0xFF1E4463), Color(0xFF403070), Color(0xFF1F5850), Color(0xFF63395B), Color(0xFF584A28))
    val tint = colors[(item.senderId.hashCode() and Int.MAX_VALUE) % colors.size]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (own) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (own) Color(0xFF155E56) else tint,
            shape = RoundedCornerShape(20.dp, 20.dp, if (own) 6.dp else 20.dp, if (own) 20.dp else 6.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(.86f),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                Text(if (own) "${item.displayName} (you)" else item.displayName, color = AuroraMint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(item.text, color = AuroraText, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Members tab.
// ---------------------------------------------------------------------------

@Composable private fun MembersTab(status: NetworkStatus?, onMember: (MemberView) -> Unit) {
    val speakingPeers by VoiceChat.speakingPeers.collectAsState()
    val localSpeaking by VoiceChat.localSpeaking.collectAsState()
    if (status == null) return EmptyState("Join a network to view member profiles")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { Text("Members list", color = AuroraText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("View names, roles, bios, avatars and online state shared by network members.", color = AuroraMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }; items(status.members, key = { it.nodeId }) { MemberCard(it, onMember, speakingPeers.contains(it.nodeId) || (it.isSelf && localSpeaking)) } }
}

@Composable private fun MemberCard(m: MemberView, onMember: (MemberView) -> Unit, speaking: Boolean = false) {
    GlassCard(Modifier.fillMaxWidth().clickable { onMember(m) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                if (m.online) Box(Modifier.size(56.dp).clip(CircleShape).background(Brush.linearGradient(NavGradient)))
                Avatar(m.profileAvatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }, 52.dp, m.profileName ?: m.hostname ?: "?")
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text((m.profileName ?: m.hostname ?: m.nodeId.take(10)) + if (m.isSelf) "  (you)" else "", color = AuroraText, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(m.profileKind?.replaceFirstChar { it.uppercase() }, m.virtualIp, m.role.takeIf { it.isNotBlank() }).joinToString("  ·  "), color = AuroraMint, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.profileBio.orEmpty().ifBlank { "No bio shared" }, color = AuroraMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (speaking) Icon(Icons.Default.Mic, contentDescription = "Speaking", tint = AuroraGlow, modifier = Modifier.size(20.dp))
                Text(if (m.online) "●" else "○", color = if (m.online) AuroraGlow else AuroraMuted)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Settings tab.
// ---------------------------------------------------------------------------

@Composable private fun SettingsTab(status: NetworkStatus?, onAction: (Dialog) -> Unit, onVoiceChat: () -> Unit, onVoiceTest: () -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val voiceActive by VoiceChat.active.collectAsState()
    val voiceTesting by VoiceChat.testing.collectAsState()
    val diagnostics by VoiceChat.diagnostics.collectAsState()
    val inputGain by VoiceChat.inputGain.collectAsState()
    val outputGain by VoiceChat.outputGain.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item { Text("Control center", color = AuroraText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("Manage identity, network and relay behavior.", color = AuroraMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 5.dp)) }
        item { SettingButton("Refresh interface", "Re-read network status and member presence", Icons.Default.Refresh, onClick = onRefresh, accent = AuroraMint) }
        item { SettingButton("Profile", "Edit shared picture, name and short bio", Icons.Default.AccountCircle, onClick = { onAction(Dialog.Profile) }) }
        item { SettingButton("Voice chat", if (voiceActive) "Microphone live · tap to mute" else "Talk with authenticated network members", Icons.Default.Mic, onClick = onVoiceChat, accent = if (voiceActive) AuroraGlow else AuroraMint) }
        item { SettingButton("Test voice chat", if (voiceTesting) "Playing microphone loopback…" else "Check microphone and speaker locally", Icons.Default.Mic, onClick = onVoiceTest, accent = AuroraBlue) }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Advanced audio", color = AuroraText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${diagnostics.route} · ${diagnostics.estimatedLatencyMs} ms · queue ${diagnostics.queuedFrames}/4 · dropped ${diagnostics.droppedFrames}", color = AuroraMuted, style = MaterialTheme.typography.bodySmall)
                Text("Input gain ${(inputGain * 100).toInt()}%", color = AuroraMuted, style = MaterialTheme.typography.labelMedium)
                Slider(value = inputGain, onValueChange = VoiceChat::setInputGain, valueRange = .6f..2.0f)
                Text("Output gain ${(outputGain * 100).toInt()}%", color = AuroraMuted, style = MaterialTheme.typography.labelMedium)
                Slider(value = outputGain, onValueChange = VoiceChat::setOutputGain, valueRange = .6f..2.0f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = diagnostics.route == "earpiece", onClick = { VoiceChat.setSpeakerOutput(context, false) }, label = { Text("Earpiece") })
                    FilterChip(selected = diagnostics.route == "speaker", onClick = { VoiceChat.setSpeakerOutput(context, true) }, label = { Text("Speaker") })
                }
            }
        }
        if (status != null) item { SettingButton("Add friend", "Invite a device with a QR code or share link", Icons.Default.People, onClick = { onAction(Dialog.FriendInvite) }) }
        item { SettingButton("Network settings", "Rename, freeze, tickets and administration", Icons.Default.Lan, onClick = { onAction(Dialog.Settings) }) }
        item { SettingButton("Activity log", "Review authenticated network events", Icons.Default.Tune, onClick = { onAction(Dialog.AuditLog) }) }
        item { SettingButton("Relay servers", "Configure GVAN device-level relay fallback", Icons.Default.Settings, onClick = { onAction(Dialog.Relays) }) }
        if (status != null) item {
            SettingButton(
                "Delete network",
                if (status.isOriginator) "Dissolve this network for every device" else "Remove this device from the network",
                Icons.Default.Delete,
                onClick = { onAction(Dialog.Delete) },
                accent = AuroraRose,
            )
        }
        if (status != null) item { SettingButton("Leave network", "Disconnect this device from the current network", Icons.Default.Lan, onClick = { onAction(Dialog.Leave) }) }
    }
}

// ---------------------------------------------------------------------------
// Shared building blocks.
// ---------------------------------------------------------------------------

@Composable private fun SettingButton(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, accent: Color = AuroraMint) {
    GlassCard(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.padding(start = 13.dp)) {
                Text(title, color = AuroraText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(detail, color = AuroraMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier
            .animateContentSize()
            .border(1.dp, AuroraBlue.copy(alpha = .14f), RoundedCornerShape(26.dp)),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = AuroraPanel.copy(alpha = .9f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 7.dp),
        content = { Column(Modifier.padding(18.dp), content = content) },
    )
}

@Composable private fun Avatar(bitmap: androidx.compose.ui.graphics.ImageBitmap?, size: androidx.compose.ui.unit.Dp, label: String, onClick: (() -> Unit)? = null) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(AuroraMint.copy(alpha = .85f), AuroraBlue.copy(alpha = .9f))))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize()) else Text(label.firstOrNull()?.uppercase() ?: "?", color = AuroraNight, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun EmptyState(text: String) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = AuroraMuted, modifier = Modifier.padding(30.dp)) } }

@Composable private fun NoNetwork(onCreate: () -> Unit, onJoin: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(NavGradient)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Lan, contentDescription = null, tint = AuroraNight, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("Your private network", color = AuroraText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Create a P2P network or join through a LAN Host invite.", color = AuroraMuted, modifier = Modifier.padding(vertical = 12.dp))
        GradientButton(onCreate, "Create network")
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onJoin, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(18.dp)) { Text("Join with LAN Host") }
    }
}

@Composable private fun JoinRequestCard(pj: EngineHolder.PendingJoin, onApprove: () -> Unit, onDeny: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Join request", color = AuroraDusk, style = MaterialTheme.typography.labelSmall)
        Text(pj.hostname, color = AuroraText, style = MaterialTheme.typography.titleMedium)
        Text(pj.nodeId.take(16) + "…", color = AuroraMuted, style = MaterialTheme.typography.bodySmall)
        Text(pj.sas.joinToString("  "), color = AuroraMint, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onApprove, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = AuroraMint, contentColor = AuroraNight)) { Text("Approve") }
            OutlinedButton(onClick = onDeny, Modifier.weight(1f)) { Text("Deny") }
        }
    }
}

@Composable private fun JoinSasDialog(sas: List<String>, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verify join request") },
        text = { Text(sas.joinToString("  "), fontWeight = FontWeight.Bold) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

private fun decodeAvatar(encoded: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching { android.util.Base64.decode(encoded, android.util.Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }.getOrNull()

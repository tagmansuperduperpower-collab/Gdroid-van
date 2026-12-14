package io.github.steeb_k.nullgate.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import io.github.steeb_k.nullgate.engine.EngineHolder
import io.github.steeb_k.nullgate.engine.LocalProfile
import io.github.steeb_k.nullgate.engine.VoiceChat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus

private val NeuralNight = Color(0xFF070A18)
private val NeuralPanel = Color(0xFF111832)
private val NeuralPanelBright = Color(0xFF182445)
private val NeuralCyan = Color(0xFF72E7FF)
private val NeuralViolet = Color(0xFFB99AFF)
private val NeuralPink = Color(0xFFFF8EC8)
private val NeuralText = Color(0xFFF5F5FF)
private val NeuralMuted = Color(0xFFABB8DD)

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
        containerColor = NeuralNight,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!isTablet) {
                NavigationBar(containerColor = NeuralPanel.copy(alpha = .96f), tonalElevation = 0.dp) {
                    destinations.forEachIndexed { index, destination ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        NeuralBackdrop(profile.backgroundBase64, Modifier.fillMaxSize().padding(pad)) {
            Column(Modifier.fillMaxSize()) {
                NeuralHeader(profile, status, onProfile = { dialog = Dialog.Profile })
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val tablet = maxWidth >= 600.dp
                    Row(Modifier.fillMaxSize()) {
                        if (tablet) {
                            NavigationRail(containerColor = NeuralPanel.copy(alpha = .96f)) {
                                destinations.forEachIndexed { index, destination ->
                                    NavigationRailItem(
                                        selected = tab == index,
                                        onClick = { tab = index },
                                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                                        label = { Text(destination.label) },
                                    )
                                }
                            }
                        }
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                ((fadeIn(tween(220)) + scaleIn(initialScale = .94f) + slideInHorizontally { it / 7 }) togetherWith
                                    (fadeOut(tween(160)) + scaleOut(targetScale = .97f) + slideOutHorizontally { -it / 7 }))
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
            }
        }
    }
    joinSas?.let { JoinSasDialog(it) { EngineHolder.clearJoinSas() } }
    AppDialogs(dialog, status, { dialog = null }, onScanTicket, runAction, snackbar, { dialog = it })
}

@Composable
private fun NeuralBackdrop(backgroundBase64: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val transition = rememberInfiniteTransition(label = "neural-gradient")
    // Keep the animation as a State and read it only inside drawBehind: reading it in
    // composition (as this used to) meant the whole dashboard — and the decoded
    // background JPEG — was redone on every animation frame, which was the app's
    // biggest source of jank and battery drain.
    val drift = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000), RepeatMode.Reverse),
        label = "gradient-drift",
    )
    val backdrop = remember(backgroundBase64) { backgroundBase64?.let { decodeAvatar(it) } }
    Box(
        modifier.drawBehind {
            val d = drift.value
            drawRect(
                Brush.linearGradient(
                    colors = listOf(NeuralNight, Color(0xFF111A3B), Color(0xFF211536), NeuralNight),
                    start = androidx.compose.ui.geometry.Offset(d * 900f, 0f),
                    end = androidx.compose.ui.geometry.Offset(900f - d * 500f, 1500f),
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(NeuralCyan.copy(alpha = .10f), Color.Transparent),
                    center = androidx.compose.ui.geometry.Offset(size.width * d, size.height * .18f),
                    radius = maxOf(size.width, size.height) * .72f,
                )
            )
        },
    ) {
        backdrop?.let { bitmap ->
            Image(bitmap, "App background", Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .20f)
        }
        Column(Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun NeuralHeader(profile: LocalProfile, status: NetworkStatus?, onProfile: () -> Unit) {
    // Decoded once per avatar, not on every status tick.
    val avatar = remember(profile.avatarBase64) { profile.avatarBase64?.let { decodeAvatar(it) } }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Gdroid van", color = NeuralText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(if (status?.online == true) "ONLINE" else "STANDBY", color = if (status?.online == true) NeuralCyan else NeuralMuted, style = MaterialTheme.typography.labelSmall)
        }
        Avatar(avatar, 46.dp, profile.displayName, onProfile)
    }
}

@Composable
private fun HomeTab(status: NetworkStatus?, profile: LocalProfile, onNetwork: () -> Unit, onSettings: () -> Unit, onProfile: () -> Unit, onToggle: (Boolean) -> Unit, onVoiceChat: () -> Unit, onVoiceTest: () -> Unit) {
    val voiceActive by VoiceChat.active.collectAsState()
    val voiceTesting by VoiceChat.testing.collectAsState()
    val listState = rememberLazyListState()
    val scrollFraction by remember { derivedStateOf { ((listState.firstVisibleItemIndex * .38f) + listState.firstVisibleItemScrollOffset / 680f).coerceIn(0f, 1f) } }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        item {
            NeuralHero(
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
        item { ProfileSummary(profile, onProfile) }
    }
}

@Composable
private fun VoiceChatCard(active: Boolean, testing: Boolean, onClick: () -> Unit, onTest: () -> Unit) {
    val accent by animateColorAsState(if (active) Color(0xFF63F5B0) else NeuralPink, tween(420), label = "voice-accent")
    val voiceError by VoiceChat.lastError.collectAsState()
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = NeuralPanelBright.copy(alpha = .88f)),
    ) {
        Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = accent)
            }
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text("Voice chat", color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (active) "Microphone live · tap to mute" else "Talk with authenticated network members", color = NeuralMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text(if (active) "ON" else "OFF", color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onTest, modifier = Modifier.padding(start = 58.dp, bottom = 6.dp)) { Text(if (testing) "Testing…" else "Test voice chat") }
        voiceError?.let {
            Text(it, color = NeuralPink, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 58.dp, end = 16.dp, bottom = 10.dp))
        }
    }
}

@Composable
private fun NeuralHero(title: String, subtitle: String, online: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val glow by animateColorAsState(if (online) NeuralCyan.copy(alpha = .30f) else NeuralViolet.copy(alpha = .22f), tween(700), label = "hero-glow")
    val corner by animateDpAsState(if (online) 34.dp else 24.dp, spring(dampingRatio = .78f, stiffness = 420f), label = "hero-morph")
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(animationSpec = spring(dampingRatio = .82f, stiffness = 360f)),
        shape = RoundedCornerShape(corner),
        colors = CardDefaults.cardColors(containerColor = NeuralPanel.copy(alpha = .92f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    ) {
        Column(Modifier.background(Brush.linearGradient(listOf(glow, Color.Transparent))).padding(22.dp)) {
            Text("PRIVATE NETWORK", color = if (online) NeuralCyan else NeuralViolet, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(title, color = NeuralText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(18.dp))
            AnimatedPowerToggle(online, onToggle)
        }
    }
}

@Composable
private fun ExpressiveInputBar(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(22.dp)).background(NeuralPanelBright.copy(alpha = .82f)).clickable(onClick = onClick).padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Tune, contentDescription = null, tint = NeuralCyan, modifier = Modifier.size(20.dp))
        Text(label, color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 11.dp).weight(1f))
        Text("OPEN", color = NeuralPink, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun SectionLabel(text: String) { Text(text, color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

@Composable
private fun NetworkPreview(status: NetworkStatus?, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = NeuralPanelBright.copy(alpha = .88f))) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(NeuralCyan, NeuralViolet))), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lan, contentDescription = null, tint = NeuralNight, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Private network", color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (status == null) "Create or join an authenticated P2P network" else "Manage ${status.members.size} connected member profiles", color = NeuralMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text("→", color = NeuralCyan, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun ProfileSummary(profile: LocalProfile, onClick: () -> Unit) {
    val avatar = remember(profile.avatarBase64) { profile.avatarBase64?.let { decodeAvatar(it) } }
    GlassCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(avatar, 50.dp, profile.displayName)
            Column(Modifier.padding(start = 13.dp).weight(1f)) {
                Text("Active identity", color = NeuralMuted, style = MaterialTheme.typography.labelSmall)
                Text(profile.displayName.ifBlank { "Unnamed profile" }, color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(profile.bio.ifBlank { "Add a short bio to your network identity" }, color = NeuralMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = NeuralCyan)
        }
    }
}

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
    val avatar = remember(profile.avatarBase64) { profile.avatarBase64?.let { decodeAvatar(it) } }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(avatar, 66.dp, profile.displayName)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(status.name, color = NeuralText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(profile.displayName.ifBlank { "Unnamed profile" }, color = NeuralCyan, style = MaterialTheme.typography.titleMedium)
                Text("${if (status.isOriginator) "Host" else "Guest"} · ${profile.bio.ifBlank { "No bio yet" }}", color = NeuralMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("${status.members.size} devices  ·  ${status.selfIp ?: "No virtual IP"}", color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 16.dp))
        AnimatedPowerToggle(status.online, onToggle)
        OutlinedButton(onClick = onAddFriend, modifier = Modifier.fillMaxWidth()) { Text("Add friend") }
        AnimatedVisibility(status.online && !status.routing, enter = fadeIn(), exit = fadeOut()) { OutlinedButton(onClick = onEnableRouting, modifier = Modifier.fillMaxWidth()) { Text(if (needsConsent) "Enable routing · grant VPN" else "Enable routing") } }
    }
}

@Composable
private fun AnimatedPowerToggle(online: Boolean, onToggle: (Boolean) -> Unit) {
    val track by animateColorAsState(if (online) Color(0xFF216C79) else Color(0xFF292D4D), tween(420), label = "power-track")
    val knob by animateColorAsState(if (online) NeuralCyan else Color(0xFF9AA3C7), tween(420), label = "power-knob")
    val offset by animateDpAsState(if (online) 28.dp else 4.dp, spring(dampingRatio = .72f, stiffness = 550f), label = "power-knob-position")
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
            Text("Connection", color = NeuralText, style = MaterialTheme.typography.labelLarge)
            AnimatedContent(online, label = "power-label") { active -> Text(if (active) "Broadcasting securely" else "Paused for this device", color = if (active) Color(0xFF63F5B0) else NeuralMuted, style = MaterialTheme.typography.bodySmall) }
        }
        Box(
            Modifier.size(56.dp, 32.dp).clip(RoundedCornerShape(20.dp)).background(track),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.offset(x = offset).size(24.dp).clip(CircleShape).background(knob),
            )
        }
    }
}

@Composable
private fun ChatTab(status: NetworkStatus?) {
    val messages by EngineHolder.chatMessages.collectAsState()
    val typingUsers by EngineHolder.typingUsers.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var sendError by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }

    if (status == null) return EmptyState("Join a network to enter the chat")

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    // Debounced typing state: this used to broadcast on every keystroke (a gossip
    // frame per character, each one blocking the UI thread), which both spammed the
    // network and made typing stutter.
    LaunchedEffect(Unit) {
        snapshotFlow { draft.isNotBlank() }
            .distinctUntilChanged()
            .collectLatest { typing ->
                if (typing) {
                    EngineHolder.setChatTyping(true)
                    delay(2_500)
                    EngineHolder.setChatTyping(false)
                } else {
                    EngineHolder.setChatTyping(false)
                }
            }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
            Text("Chat", color = NeuralText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Authenticated text chat · ${status.members.size} ahli", color = NeuralMuted, style = MaterialTheme.typography.bodyMedium)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The index keeps keys unique: identical text sent twice in the same
            // millisecond used to produce a duplicate key, which crashes a LazyColumn.
            itemsIndexed(messages, key = { index, item -> "$index-${item.timestamp}-${item.senderId}" }) { _, item ->
                ChatBubble(item, own = item.senderId == status.selfNodeId)
            }
        }
        if (typingUsers.isNotEmpty()) {
            Text(
                typingUsers.values.joinToString(", ") + " typing . . .",
                color = NeuralCyan,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
        }
        if (!status.online) {
            Text(
                "Go online to send messages",
                color = NeuralPink,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
        }
        sendError?.let {
            Text(
                it,
                color = NeuralPink,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(2000); sendError = null },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Tulis mesej…") },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
            )
            IconButton(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty() && !sending) {
                        // Keep the draft until the engine confirms the broadcast: a
                        // send that fails must not make the text disappear.
                        sending = true
                        scope.launch {
                            runCatching { EngineHolder.sendChatMessage(text) }
                                .onSuccess {
                                    draft = ""
                                    sendError = null
                                    if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                                }
                                .onFailure { sendError = it.message ?: "Could not send the message" }
                            sending = false
                        }
                    }
                },
                enabled = draft.trim().isNotEmpty() && status.online && !sending,
                modifier = Modifier.padding(start = 6.dp, bottom = 4.dp).size(52.dp).clip(CircleShape).background(if (status.online) NeuralCyan else NeuralMuted),
            ) { Icon(Icons.Default.Send, contentDescription = "Send message", tint = NeuralNight) }
        }
    }
}

@Composable
private fun ChatBubble(item: EngineHolder.ChatItem, own: Boolean) {
    if (item.system) {
        Text(item.text, color = NeuralMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        return
    }
    val colors = listOf(Color(0xFF244B68), Color(0xFF4B376E), Color(0xFF315C51), Color(0xFF70435D), Color(0xFF65522E))
    val tint = colors[(item.senderId.hashCode() and Int.MAX_VALUE) % colors.size]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (own) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (own) Color(0xFF1F6A65) else tint,
            shape = RoundedCornerShape(18.dp, 18.dp, if (own) 4.dp else 18.dp, if (own) 18.dp else 4.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(.86f),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                Text(if (own) "${item.displayName} (you)" else item.displayName, color = NeuralCyan, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(item.text, color = NeuralText, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable private fun MembersTab(status: NetworkStatus?, onMember: (MemberView) -> Unit) {
    val speakingPeers by VoiceChat.speakingPeers.collectAsState()
    val localSpeaking by VoiceChat.localSpeaking.collectAsState()
    if (status == null) return EmptyState("Join a network to view member profiles")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { Text("Members list", color = NeuralText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("View names, roles, bios, avatars and online state shared by network members.", color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }; items(status.members, key = { it.nodeId }) { MemberCard(it, onMember, speakingPeers.contains(it.nodeId) || (it.isSelf && localSpeaking)) } }
}

@Composable private fun MemberCard(m: MemberView, onMember: (MemberView) -> Unit, speaking: Boolean = false) {
    // Decode once per member/avatar instead of on every recomposition: the raw
    // BitmapFactory call here ran for every visible row on every status update and
    // scroll frame.
    val avatar = remember(m.nodeId, m.profileAvatar?.contentHashCode()) {
        m.profileAvatar?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
    }
    GlassCard(Modifier.fillMaxWidth().clickable { onMember(m) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(avatar, 52.dp, m.profileName ?: m.hostname ?: "?")
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text((m.profileName ?: m.hostname ?: m.nodeId.take(10)) + if (m.isSelf) "  (you)" else "", color = NeuralText, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(m.profileKind?.replaceFirstChar { it.uppercase() }, m.virtualIp, m.role.takeIf { it.isNotBlank() }).joinToString("  ·  "), color = NeuralCyan, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.profileBio.orEmpty().ifBlank { "No bio shared" }, color = NeuralMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (speaking) Icon(Icons.Default.Mic, contentDescription = "Speaking", tint = Color(0xFF63F5B0), modifier = Modifier.size(20.dp))
                Text(if (m.online) "●" else "○", color = if (m.online) Color(0xFF63F5B0) else NeuralMuted)
            }
        }
    }
}

@Composable private fun SettingsTab(status: NetworkStatus?, onAction: (Dialog) -> Unit, onVoiceChat: () -> Unit, onVoiceTest: () -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val voiceActive by VoiceChat.active.collectAsState()
    val voiceTesting by VoiceChat.testing.collectAsState()
    val diagnostics by VoiceChat.diagnostics.collectAsState()
    val inputGain by VoiceChat.inputGain.collectAsState()
    val outputGain by VoiceChat.outputGain.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item { Text("Control center", color = NeuralText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("Manage identity, network and relay behavior.", color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 5.dp)) }
        item { SettingButton("Refresh interface", "Re-read network status and member presence", Icons.Default.Refresh, onClick = onRefresh, accent = NeuralCyan) }
        item { SettingButton("Profile", "Edit shared picture, name and short bio", Icons.Default.AccountCircle, onClick = { onAction(Dialog.Profile) }) }
        item { SettingButton("Voice chat", if (voiceActive) "Microphone live · tap to mute" else "Talk with authenticated network members", Icons.Default.Mic, onClick = onVoiceChat, accent = if (voiceActive) Color(0xFF63F5B0) else NeuralCyan) }
        item { SettingButton("Test voice chat", if (voiceTesting) "Playing microphone loopback…" else "Check microphone and speaker locally", Icons.Default.Mic, onClick = onVoiceTest, accent = NeuralViolet) }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Advanced audio", color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${diagnostics.route} · ${diagnostics.estimatedLatencyMs} ms · queue ${diagnostics.queuedFrames}/4 · dropped ${diagnostics.droppedFrames}", color = NeuralMuted, style = MaterialTheme.typography.bodySmall)
                Text("Input gain ${(inputGain * 100).toInt()}%", color = NeuralMuted, style = MaterialTheme.typography.labelMedium)
                Slider(value = inputGain, onValueChange = VoiceChat::setInputGain, valueRange = .6f..2.0f)
                Text("Output gain ${(outputGain * 100).toInt()}%", color = NeuralMuted, style = MaterialTheme.typography.labelMedium)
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
                accent = NeuralPink,
            )
        }
        if (status != null) item { SettingButton("Leave network", "Disconnect this device from the current network", Icons.Default.Lan, onClick = { onAction(Dialog.Leave) }) }
        // The credit lives only here, in the control center — not under every tab.
        item {
            Text(
                "This was made by sham and as the owner of the nullgate discord community server",
                color = NeuralMuted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable private fun SettingButton(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, accent: Color = NeuralCyan) { GlassCard(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onClick)) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp)); Column(Modifier.padding(start = 13.dp)) { Text(title, color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Text(detail, color = NeuralMuted, style = MaterialTheme.typography.bodySmall) } } } }
@Composable private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) { Card(modifier, shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = NeuralPanel.copy(alpha = .9f)), elevation = CardDefaults.cardElevation(defaultElevation = 7.dp), content = { Column(Modifier.padding(18.dp), content = content) }) }
@Composable private fun Avatar(bitmap: androidx.compose.ui.graphics.ImageBitmap?, size: androidx.compose.ui.unit.Dp, label: String, onClick: (() -> Unit)? = null) { Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(NeuralCyan.copy(alpha = .82f), NeuralViolet.copy(alpha = .88f)))).then(if (onClick != null) Modifier.clickable { onClick() } else Modifier), contentAlignment = Alignment.Center) { if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize()) else Text(label.firstOrNull()?.uppercase() ?: "?", color = NeuralNight, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) } }
@Composable private fun EmptyState(text: String) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = NeuralMuted, modifier = Modifier.padding(30.dp)) } }
@Composable private fun NoNetwork(onCreate: () -> Unit, onJoin: () -> Unit) { Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { Text("Your private network", color = NeuralText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text("Create a P2P network or join through a LAN Host invite.", color = NeuralMuted, modifier = Modifier.padding(vertical = 12.dp)); Button(onClick = onCreate, Modifier.fillMaxWidth()) { Text("Create network") }; Spacer(Modifier.height(10.dp)); OutlinedButton(onClick = onJoin, Modifier.fillMaxWidth()) { Text("Join with LAN Host") } } }
@Composable private fun JoinRequestCard(pj: EngineHolder.PendingJoin, onApprove: () -> Unit, onDeny: () -> Unit) { GlassCard(Modifier.fillMaxWidth()) { Text("Join request", color = NeuralViolet, style = MaterialTheme.typography.labelSmall); Text(pj.hostname, color = NeuralText, style = MaterialTheme.typography.titleMedium); Text(pj.nodeId.take(16) + "…", color = NeuralMuted, style = MaterialTheme.typography.bodySmall); Text(pj.sas.joinToString("  "), color = NeuralCyan, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Button(onClick = onApprove, Modifier.weight(1f)) { Text("Approve") }; OutlinedButton(onClick = onDeny, Modifier.weight(1f)) { Text("Deny") } } } }
@Composable private fun JoinSasDialog(sas: List<String>, onDismiss: () -> Unit) { androidx.compose.material3.AlertDialog(onDismissRequest = onDismiss, title = { Text("Verify join request") }, text = { Text(sas.joinToString("  ")) }, confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Got it") } }) }
private fun decodeAvatar(encoded: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching { android.util.Base64.decode(encoded, android.util.Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }.getOrNull()

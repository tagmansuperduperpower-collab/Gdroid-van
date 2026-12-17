package io.github.steeb_k.nullgate.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.ScaffoldDefaults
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import io.github.steeb_k.nullgate.engine.EngineHolder
import io.github.steeb_k.nullgate.engine.LocalProfile
import io.github.steeb_k.nullgate.engine.VoiceChat
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus

private val NeuralNight = Color(0xFF070A18)
private val NeuralPanel = Color(0xFF111832)
private val NeuralPanelBright = Color(0xFF182445)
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
    incomingInvite: String? = null,
    onInviteConsumed: () -> Unit = {},
) {
    val status by EngineHolder.status.collectAsState()
    val pendingJoins by EngineHolder.pendingJoins.collectAsState()
    val joinCode by EngineHolder.joinCode.collectAsState()
    val needsConsent by EngineHolder.needsVpnConsent.collectAsState()
    // Once the join handshake completes there is no code left to show: close the
    // "waiting for approval" dialog by itself instead of leaving a stale code on
    // screen. (A joiner has no status until admission succeeds.)
    LaunchedEffect(status?.selfNodeId) {
        if (status != null) EngineHolder.clearJoinCode()
    }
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

    // On the chat tab the keyboard must not leave the bottom bar in the layout:
    // Scaffold would pad the content by the bar and the IME would lift it again,
    // leaving the composer floating with a gap. Hide the bar and let the chat
    // tab handle the IME/navigation-bar inset itself.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val chatTyping = tab == 3 && imeVisible
    val showBottomBar = !isTablet && !chatTyping

    Scaffold(
        containerColor = NeuralNight,
        contentWindowInsets = if (tab == 3) {
            WindowInsets.statusBars.only(WindowInsetsSides.Top)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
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
        NeuralBackdrop(profile.backgroundBase64, profile.backgroundVideoUri, Modifier.fillMaxSize().padding(pad)) {
            Column(Modifier.fillMaxSize()) {
                // While typing in chat the header folds away so the keyboard
                // leaves the whole screen to the conversation.
                if (!chatTyping) NeuralHeader(profile, status, onProfile = { dialog = Dialog.Profile })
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
                        3 -> ChatTab(status, bottomBarVisible = showBottomBar)
                        else -> SettingsTab(status, onAction = { dialog = it }, onVoiceChat = onVoiceChat)
                            }
                        }
                    }
                }
            }
        }
    }
    joinCode?.let { ApprovalCodeDialog(it) { EngineHolder.clearJoinCode() } }
    AppDialogs(dialog, status, { dialog = null }, onScanTicket, runAction, snackbar, { dialog = it })
}

@Composable
private fun NeuralBackdrop(backgroundBase64: String?, backgroundVideoUri: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "neural-gradient")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000), RepeatMode.Reverse),
        label = "gradient-drift",
    )
    Box(
        modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(NeuralNight, Color(0xFF111A3B), Color(0xFF211536), NeuralNight),
                    start = androidx.compose.ui.geometry.Offset(drift * 900f, 0f),
                    end = androidx.compose.ui.geometry.Offset(900f - drift * 500f, 1500f),
                )
            )
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = .10f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * drift, size.height * .18f),
                        radius = maxOf(size.width, size.height) * .72f,
                    )
                )
            }
            .graphicsLayer { alpha = .999f },
    ) {
        if (backgroundVideoUri != null) {
            VideoBackdrop(backgroundVideoUri, Modifier.fillMaxSize(), alpha = .42f)
        } else backgroundBase64?.let { encoded ->
            decodeAvatar(encoded)?.let { bitmap ->
                Image(bitmap, "App background", Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .20f)
            }
        }
        Column(Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun NeuralHeader(profile: LocalProfile, status: NetworkStatus?, onProfile: () -> Unit) {
    val online = status?.online == true
    val statusTint by animateColorAsState(if (online) MaterialTheme.colorScheme.primary else NeuralMuted, tween(460), label = "header-status")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Gdroid van", color = NeuralText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            AnimatedContent(online, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "header-online") { active ->
                Text(if (active) "ONLINE" else "STANDBY", color = statusTint, style = MaterialTheme.typography.labelSmall)
            }
        }
        Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 46.dp, profile.displayName, pulse = online, onClick = onProfile)
    }
}

@Composable
private fun HomeTab(status: NetworkStatus?, profile: LocalProfile, onNetwork: () -> Unit, onSettings: () -> Unit, onProfile: () -> Unit, onToggle: (Boolean) -> Unit) {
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
        item { ProfileSummary(profile, onProfile) }
    }
}

@Composable
private fun NeuralHero(title: String, subtitle: String, online: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val glow by animateColorAsState(if (online) MaterialTheme.colorScheme.primary.copy(alpha = .30f) else NeuralViolet.copy(alpha = .22f), tween(700), label = "hero-glow")
    val corner by animateDpAsState(if (online) 34.dp else 24.dp, spring(dampingRatio = .78f, stiffness = 420f), label = "hero-morph")
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(animationSpec = spring(dampingRatio = .82f, stiffness = 360f)),
        shape = RoundedCornerShape(corner),
        colors = CardDefaults.cardColors(containerColor = NeuralPanel.copy(alpha = .92f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    ) {
        Column(Modifier.background(Brush.linearGradient(listOf(glow, Color.Transparent))).padding(22.dp)) {
            Text("PRIVATE NETWORK", color = if (online) MaterialTheme.colorScheme.primary else NeuralViolet, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(22.dp)).background(NeuralPanelBright.copy(alpha = .82f))
            .fluidPress(source).clickable(source, indication = null, onClick = onClick).padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 11.dp).weight(1f))
        Text("OPEN", color = NeuralPink, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun SectionLabel(text: String) { Text(text, color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

@Composable
private fun NetworkPreview(status: NetworkStatus?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Card(modifier = Modifier.fillMaxWidth().fluidPress(source).clickable(source, indication = null, onClick = onClick), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = NeuralPanelBright.copy(alpha = .88f))) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, NeuralViolet))), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lan, contentDescription = null, tint = NeuralNight, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Private network", color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (status == null) "Create or join an authenticated P2P network" else "Manage ${status.members.size} connected member profiles", color = NeuralMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text("→", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun ProfileSummary(profile: LocalProfile, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 50.dp, profile.displayName)
            Column(Modifier.padding(start = 13.dp).weight(1f)) {
                Text("Active identity", color = NeuralMuted, style = MaterialTheme.typography.labelSmall)
                Text(profile.displayName.ifBlank { "Unnamed profile" }, color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(profile.bio.ifBlank { "Add a short bio to your network identity" }, color = NeuralMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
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
        items(status.members, key = { it.nodeId }) { MemberCard(it, onMember, speakingPeers.contains(it.nodeId) || (it.isSelf && localSpeaking), Modifier.animateItem()) }
    }
}

@Composable
private fun NetworkHero(status: NetworkStatus, profile: LocalProfile, needsConsent: Boolean, onEnableRouting: () -> Unit, onToggle: (Boolean) -> Unit, onAddFriend: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 66.dp, profile.displayName)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(status.name, color = NeuralText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(profile.displayName.ifBlank { "Unnamed profile" }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                val role = status.members.firstOrNull { it.isSelf }?.profileKind
                    ?: status.selfRole.takeIf { it.isNotBlank() }
                    ?: "guest"
                Text("${role.replaceFirstChar { it.uppercase() }} · ${profile.bio.ifBlank { "No bio yet" }}", color = NeuralMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    val knob by animateColorAsState(if (online) MaterialTheme.colorScheme.primary else Color(0xFF9AA3C7), tween(420), label = "power-knob")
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

@Composable private fun MembersTab(status: NetworkStatus?, onMember: (MemberView) -> Unit) {
    val speakingPeers by VoiceChat.speakingPeers.collectAsState()
    val localSpeaking by VoiceChat.localSpeaking.collectAsState()
    if (status == null) return EmptyState("Join a network to view members list")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { Text("Members list", color = NeuralText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("View names, roles, bios, avatars and online state shared by network members.", color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }; items(status.members, key = { it.nodeId }) { MemberCard(it, onMember, speakingPeers.contains(it.nodeId) || (it.isSelf && localSpeaking), Modifier.animateItem()) } }
}

@Composable private fun MemberCard(m: MemberView, onMember: (MemberView) -> Unit, speaking: Boolean = false, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), onClick = { onMember(m) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(m.profileAvatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }, 52.dp, m.profileName ?: m.hostname ?: "?")
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text((m.profileName ?: m.hostname ?: m.nodeId.take(10)) + if (m.isSelf) "  (you)" else "", color = NeuralText, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(m.profileKind?.replaceFirstChar { it.uppercase() }, m.virtualIp, m.role.takeIf { it.isNotBlank() }).joinToString("  ·  "), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.profileBio.orEmpty().ifBlank { "No bio shared" }, color = NeuralMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (speaking) Icon(Icons.Default.Mic, contentDescription = "Speaking", tint = Color(0xFF63F5B0), modifier = Modifier.size(20.dp))
                Text(if (m.online) "●" else "○", color = if (m.online) Color(0xFF63F5B0) else NeuralMuted)
                val ping = m.pingMs?.toInt()
                if (m.online && ping != null) {
                    Text(
                        "$ping ms",
                        color = when {
                            ping < 80 -> Color(0xFF63F5B0)
                            ping < 180 -> Color(0xFFFFD166)
                            else -> Color(0xFFFF7A7A)
                        },
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable private fun SettingsTab(status: NetworkStatus?, onAction: (Dialog) -> Unit, onVoiceChat: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item { Text("Settings", color = NeuralText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("Manage identity, network, voice and relays.", color = NeuralMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 5.dp)) }
        item { SettingButton("Profile", "Edit shared picture, name and short bio", Icons.Default.AccountCircle, onClick = { onAction(Dialog.Profile) }) }
        item { AccentPickerCard() }
        item { VoicePanel(status, onVoiceChat) }
        if (status != null) item { SettingButton("Add friend", "Invite a device with a 5-character code", Icons.Default.People, onClick = { onAction(Dialog.FriendInvite) }) }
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
                "Credit · made by sham & slanZN",
                color = NeuralMuted.copy(alpha = .8f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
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
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Accent color", color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Pick a colour or let the whole app cycle as a rainbow.",
            color = NeuralMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AccentStore.presets.forEach { preset ->
                val selected = mode == preset.id
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(preset.color)
                        .clickable { AccentStore.setMode(preset.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Text("✓", color = Color(0xFF04121A), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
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
                        ),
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
            color = NeuralMuted,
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
    val scope = rememberCoroutineScope()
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

    // If the device goes offline (or the network drops) while voice is
    // running, stop the session: audio has nowhere to go.
    val online = status?.online == true
    LaunchedEffect(online) {
        if (!online && active) {
            VoiceChat.stop()
        }
    }

    // Animate the indicator when voice is active; pulse speed tracks mic level.
    val pulse by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 900),
        label = "voice-pulse",
    )

    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Voice-chat indicator only: a mic glyph inside a breathing ring.
            // The ring pulses around the fixed icon; nothing here is a logo.
            Box(
                Modifier
                    .size(56.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF63F5B0).copy(alpha = if (active) 0.25f else 0.05f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .clip(CircleShape)
                    .border(
                        if (active) 2.5.dp else 1.5.dp,
                        if (active) Color(0xFF63F5B0) else MaterialTheme.colorScheme.primary,
                        CircleShape,
                    ),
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
                                    Color(0xFF63F5B0).copy(alpha = if (active) 0.35f else 0.1f),
                                    Color.Transparent,
                                ),
                            )
                        ),
                )
                Icon(
                    Icons.Default.Mic,
                    contentDescription = "Voice chat indicator",
                    tint = if (active) Color(0xFF63F5B0) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text("Voice chat", color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        starting -> "Starting microphone…"
                        active && muted -> "Live · microphone muted"
                        active -> "Live · microphone on"
                        onlineMembers == 0 -> "Join a network to use voice chat"
                        else -> "$onlineMembers member${if (onlineMembers == 1) "" else "s"} ready for voice"
                    },
                    color = NeuralMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            // Animated waveform bars — height tracks mic level, so you see voice
            // activity as moving bars instead of a dead icon.
            if (active) {
                Column(
                    Modifier
                        .width(48.dp)
                        .height(28.dp)
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    VoiceWaveform(voiceLevel, localSpeaking || active)
                }
                if (active) {
                    Text(
                        if (muted) "MUTED" else "LIVE",
                        color = if (muted) NeuralMuted else Color(0xFF63F5B0),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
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
            Button(onClick = onToggle, modifier = Modifier.weight(1f)) {
                Text(when {
                    starting -> "Cancel"
                    active -> "Stop voice"
                    else -> "Start voice"
                })
            }
            if (active) {
                OutlinedButton(onClick = { VoiceChat.setMuted(!muted) }) {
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
                    color = if (localSpeaking || speakingNames.isNotEmpty()) Color(0xFF63F5B0) else NeuralMuted,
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
                    .background(if (active) Color(0xFF63F5B0) else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable private fun SettingButton(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, accent: Color = Color.Unspecified) { GlassCard(Modifier.fillMaxWidth().heightIn(min = 72.dp), onClick = onClick) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, contentDescription = null, tint = if (accent == Color.Unspecified) MaterialTheme.colorScheme.primary else accent, modifier = Modifier.size(24.dp)); Column(Modifier.padding(start = 13.dp)) { Text(title, color = NeuralText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Text(detail, color = NeuralMuted, style = MaterialTheme.typography.bodySmall) } } } }
@Composable private fun GlassCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    FluidAppear {
        Card(
            modifier = modifier
                .then(if (onClick != null) Modifier.fluidPress(source).clickable(source, indication = null, onClick = onClick) else Modifier)
                .animateContentSize(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = NeuralPanel.copy(alpha = .9f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 7.dp),
        ) { Column(Modifier.padding(18.dp), content = content) }
    }
}
@Composable private fun Avatar(bitmap: androidx.compose.ui.graphics.ImageBitmap?, size: androidx.compose.ui.unit.Dp, label: String, pulse: Boolean = false, onClick: (() -> Unit)? = null) {
    val source = remember { MutableInteractionSource() }
    val breath = rememberInfiniteTransition(label = "avatar-breath")
    val scale by breath.animateFloat(
        initialValue = 1f,
        targetValue = if (pulse) 1.045f else 1f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "avatar-breath-scale",
    )
    Box(
        Modifier.size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = .82f), NeuralViolet.copy(alpha = .88f))))
            .then(if (onClick != null) Modifier.fluidPress(source).clickable(source, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize()) else Text(label.firstOrNull()?.uppercase() ?: "?", color = NeuralNight, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
}
@Composable private fun EmptyState(text: String) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = NeuralMuted, modifier = Modifier.padding(30.dp)) } }
@Composable private fun NoNetwork(onCreate: () -> Unit, onJoin: () -> Unit) { Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { Text("Your private network", color = NeuralText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text("Create a P2P network or join with a five-character code.", color = NeuralMuted, modifier = Modifier.padding(vertical = 12.dp)); Button(onClick = onCreate, Modifier.fillMaxWidth()) { Text("Create network") }; Spacer(Modifier.height(10.dp)); OutlinedButton(onClick = onJoin, Modifier.fillMaxWidth()) { Text("Join with a code") } } }
@Composable private fun JoinRequestCard(pj: EngineHolder.PendingJoin, onApprove: () -> Unit, onDeny: () -> Unit) {
    // Approving means typing the 5-digit code shown on the joining device, so the
    // approve button stays disabled until the code matches the handshake's SAS.
    var typed by remember(pj.nodeId) { mutableStateOf("") }
    val matches = typed.length == 5 && typed == pj.code
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Join request", color = NeuralViolet, style = MaterialTheme.typography.labelSmall)
        Text(pj.hostname, color = NeuralText, style = MaterialTheme.typography.titleMedium)
        Text(pj.nodeId.take(16) + "…", color = NeuralMuted, style = MaterialTheme.typography.bodySmall)
        Text(
            "Type the 5-digit code shown on that device to approve it.",
            color = NeuralMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp),
        )
        OutlinedTextField(
            value = typed,
            onValueChange = { v -> typed = v.filter(Char::isDigit).take(5) },
            singleLine = true,
            label = { Text("Approval code") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
            Button(onClick = onApprove, enabled = matches, modifier = Modifier.weight(1f)) { Text("Approve") }
            OutlinedButton(onClick = onDeny, modifier = Modifier.weight(1f)) { Text("Deny") }
        }
    }
}
@Composable private fun ApprovalCodeDialog(code: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Approval code") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Show this code to the host of the network. They type it on their device to let this one in.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    code,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                Text(
                    "Waiting for the host to approve…",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Hide") } },
    )
}
private fun decodeAvatar(encoded: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching { android.util.Base64.decode(encoded, android.util.Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }.getOrNull()

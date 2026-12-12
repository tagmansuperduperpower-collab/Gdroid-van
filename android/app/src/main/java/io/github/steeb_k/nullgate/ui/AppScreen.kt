package io.github.steeb_k.nullgate.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.steeb_k.nullgate.engine.EngineHolder
import io.github.steeb_k.nullgate.engine.LocalProfile
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus

private val Night = Color(0xFF080B20)
private val Glass = Color(0xFF151A3A)
private val Cyan = Color(0xFF65E7FF)
private val Violet = Color(0xFFB78CFF)

@Composable
fun AppScreen(onScanTicket: ((String?) -> Unit) -> Unit, onEnableRouting: () -> Unit) {
    val status by EngineHolder.status.collectAsState()
    val pendingJoins by EngineHolder.pendingJoins.collectAsState()
    val joinSas by EngineHolder.joinSas.collectAsState()
    val needsConsent by EngineHolder.needsVpnConsent.collectAsState()
    val profile by EngineHolder.activeProfile.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    val runAction: (suspend () -> Unit) -> Unit = { action ->
        scope.launch { runCatching { action() }.onFailure { snackbar.showSnackbar(it.message ?: "Action failed") } }
    }
    LaunchedEffect(Unit) { EngineHolder.toasts.collect { snackbar.showSnackbar(it) } }

    Scaffold(containerColor = Night, snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).background(Brush.verticalGradient(listOf(Night, Color(0xFF10133A))))) {
            DashboardHeader(profile = profile, tab = tab, onTab = { tab = it }, onProfile = { dialog = Dialog.Profiles })
            AnimatedContent(targetState = tab, label = "dashboard-tab") { selected ->
                Box(Modifier.weight(1f)) {
                    when (selected) {
                        0 -> NetworkTab(status, profile, pendingJoins, needsConsent, onEnableRouting,
                            onToggle = { runAction { EngineHolder.setOnline(it) } },
                            onMember = { dialog = Dialog.MemberDetail(it) },
                            onApprove = { runAction { EngineHolder.approveJoin(it.nodeId) } },
                            onDeny = { runAction { EngineHolder.denyJoin(it.nodeId) } },
                            onCreate = { dialog = Dialog.CreateNetwork }, onJoin = { dialog = Dialog.Join })
                        1 -> MembersTab(status, onMember = { dialog = Dialog.MemberDetail(it) })
                        else -> SettingsTab(status, onAction = { dialog = it })
                    }
                }
            }
            Text("This was made by sham and as the owner of the nullgate discord community server",
                color = Color(0xFFAEB7DE), style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), maxLines = 2)
        }
    }
    joinSas?.let { JoinSasDialog(it) { EngineHolder.clearJoinSas() } }
    AppDialogs(dialog, status, { dialog = null }, onScanTicket, runAction, snackbar, { dialog = it })
}

@Composable private fun DashboardHeader(profile: LocalProfile, tab: Int, onTab: (Int) -> Unit, onProfile: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("Gdroid van", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text("PRIVATE P2P NETWORK", color = Cyan, style = MaterialTheme.typography.labelSmall) }
        Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 42.dp, profile.displayName) { onProfile() }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
        listOf("Network", "Members", "Settings").forEachIndexed { index, label ->
            FilterChip(selected = tab == index, onClick = { onTab(index) }, label = { Text(label) }, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable private fun NetworkTab(status: NetworkStatus?, profile: LocalProfile, pending: List<EngineHolder.PendingJoin>, needsConsent: Boolean, onEnableRouting: () -> Unit, onToggle: (Boolean) -> Unit, onMember: (MemberView) -> Unit, onApprove: (EngineHolder.PendingJoin) -> Unit, onDeny: (EngineHolder.PendingJoin) -> Unit, onCreate: () -> Unit, onJoin: () -> Unit) {
    if (status == null) return NoNetwork(onCreate, onJoin)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = true
    ) {
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                        slideInHorizontally(initialOffsetX = { -it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "network-hero"
            ) {
                NetworkHero(status, profile, needsConsent, onEnableRouting, onToggle)
            }
        }
        if (status.selfRole != "peer" && pending.isNotEmpty()) {
            item {
                AnimatedVisibility(
                    enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                    exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                    label = "join-requests"
                ) {
                    pending.forEach { JoinRequestCard(it, { onApprove(it) }, { onDeny(it) }) }
                }
            }
        }
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "members-header"
            ) {
                Text("Members on this network", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        items(
            items = status.members,
            key = { it.nodeId },
            itemContent = { MemberCard(it, onMember) }
        )
    }
}

@Composable private fun NetworkHero(status: NetworkStatus, profile: LocalProfile, needsConsent: Boolean, onEnableRouting: () -> Unit, onToggle: (Boolean) -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.avatarBase64?.let { decodeAvatar(it) }, 68.dp, profile.displayName)
            Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) {
                Text(status.name, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(profile.displayName.ifBlank { "Unnamed profile" }, color = Cyan, style = MaterialTheme.typography.titleMedium)
                Text("${profile.kind.label}  ·  ${profile.bio.ifBlank { "No bio yet" }}", color = Color(0xFFB8C0E5), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(if (status.online) "ONLINE" else "OFFLINE", color = if (status.online) Color(0xFF63F5B0) else Color(0xFFFF879F), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(18.dp)); Text("${status.members.size} devices  ·  ${status.selfIp ?: "No virtual IP"}", color = Color(0xFFC4CCEF), style = MaterialTheme.typography.bodyMedium)
        AnimatedPowerToggle(online = status.online, onToggle = onToggle)
        AnimatedVisibility(status.online && !status.routing, enter = fadeIn(), exit = fadeOut()) { OutlinedButton(onClick = onEnableRouting, modifier = Modifier.fillMaxWidth()) { Text(if (needsConsent) "Enable routing · grant VPN" else "Enable routing") } }
    }
}

@Composable
private fun AnimatedPowerToggle(online: Boolean, onToggle: (Boolean) -> Unit) {
    val track by animateColorAsState(
        targetValue = if (online) Color(0xFF216C79) else Color(0xFF292D4D),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "power-track"
    )
    val knob by animateColorAsState(
        targetValue = if (online) Cyan else Color(0xFF9AA3C7),
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "power-knob"
    )
    val offset by animateDpAsState(
        targetValue = if (online) 28.dp else 4.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "power-knob-position"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = { onToggle(!online) })
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .animateContentSize(
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Connection", color = Color.White, style = MaterialTheme.typography.labelLarge)
            AnimatedContent(online, label = "power-label") { active ->
                Text(
                    text = if (active) "Broadcasting securely" else "Paused for this device",
                    color = if (active) Color(0xFF63F5B0) else Color(0xFFB8C0E5),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Box(Modifier.size(56.dp, 32.dp).clip(RoundedCornerShape(20.dp)).background(track)) {
            Box(Modifier.padding(start = offset).size(24.dp).clip(CircleShape).background(knob))
        }
    }
}

@Composable private fun MembersTab(status: NetworkStatus?, onMember: (MemberView) -> Unit) {
    if (status == null) return EmptyState("Join a network to see the member gallery")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = true
    ) {
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "members-header"
            ) {
                Text("Network members", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        items(
            items = status.members,
            key = { it.nodeId },
            itemContent = { MemberCard(it, onMember) }
        )
    }
}

@Composable private fun MemberCard(m: MemberView, onMember: (MemberView) -> Unit) {
    AnimatedVisibility(
        modifier = Modifier.fillMaxWidth(),
        enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                 slideInHorizontally(initialOffsetX = { -it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
        exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
               slideInHorizontally(targetOffsetX = { it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
        label = "member-card-${m.nodeId}"
    ) {
        GlassCard(Modifier.fillMaxWidth().clickable { onMember(m) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(m.profileAvatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }, 52.dp, m.profileName ?: m.label ?: "?")
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = (m.profileName ?: m.label ?: m.hostname ?: m.nodeId.take(10)) + if (m.isSelf) "  (you)" else "",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(m.profileKind?.replaceFirstChar { it.uppercase() }, m.virtualIp, m.role.takeIf { it.isNotBlank() }).joinToString("  ·  "),
                        color = Cyan,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = m.profileBio.orEmpty().ifBlank { "No bio shared" },
                        color = Color(0xFFB8C0E5),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (m.online) "●" else "○",
                    color = if (m.online) Color(0xFF63F5B0) else Color(0xFF7780A8)
                )
            }
        }
    }
}

@Composable private fun SettingsTab(status: NetworkStatus?, onAction: (Dialog) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = true
    ) {
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "settings-header"
            ) {
                Text("Control center", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
            }
        }
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                        slideInHorizontally(initialOffsetX = { -it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "setting-profiles"
            ) {
                SettingButton("Profiles", "Edit picture, nickname and short bio") { onAction(Dialog.Profiles) }
            }
        }
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                        slideInHorizontally(initialOffsetX = { -it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "setting-network"
            ) {
                SettingButton("Network settings", "Rename, freeze, tickets and administration") { onAction(Dialog.Settings) }
            }
        }
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                        slideInHorizontally(initialOffsetX = { -it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "setting-audit"
            ) {
                SettingButton("Activity log", "Review authenticated network events") { onAction(Dialog.AuditLog) }
            }
        }
        item {
            AnimatedVisibility(
                enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                        slideInHorizontally(initialOffsetX = { -it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                label = "setting-relays"
            ) {
                SettingButton("Relay servers", "Configure device-level relay fallback") { onAction(Dialog.Relays) }
            }
        }
        if (status != null) {
            item {
                AnimatedVisibility(
                    enter = fadeIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                            slideInHorizontally(initialOffsetX = { -it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                    exit = fadeOut(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)),
                    label = "setting-leave"
                ) {
                    SettingButton("Leave network", "Disconnect this device from the current network") { onAction(Dialog.Leave) }
                }
            }
        }
    }
}

@Composable private fun SettingButton(title: String, detail: String, onClick: () -> Unit) { GlassCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) { Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium); Text(detail, color = Color(0xFFB8C0E5), style = MaterialTheme.typography.bodySmall) } }
@Composable private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val elevation = CardDefaults.cardElevation(
        defaultElevation = 8.dp,
        pressedElevation = 8.dp,
        focusedElevation = 8.dp,
        hoveredElevation = 8.dp,
        disabledElevation = 8.dp
    )
    Card(
        modifier = modifier
            .animateContentSize(
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            .fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Glass.copy(alpha = .88f)),
        elevation = elevation,
        content = { Column(Modifier.padding(18.dp), content = content) }
    )
}
@Composable private fun Avatar(bitmap: androidx.compose.ui.graphics.ImageBitmap?, size: androidx.compose.ui.unit.Dp, label: String, onClick: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Cyan.copy(alpha = .75f), Violet.copy(alpha = .8f)),
                    start = Offset.Zero,
                    end = Offset(size.toPx(), size.toPx())
                )
            )
            .then(if (onClick != null) Modifier.clickable(onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
                    .clip(CircleShape)
            )
        } else {
            Text(
                text = label.firstOrNull()?.uppercase() ?: "?",
                color = Night,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
@Composable private fun EmptyState(text: String) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = Color(0xFFB8C0E5), modifier = Modifier.padding(30.dp)) } }
@Composable private fun NoNetwork(onCreate: () -> Unit, onJoin: () -> Unit) { Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { Text("Your private network", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text("Create a P2P network or join one with a ticket.", color = Color(0xFFB8C0E5), modifier = Modifier.padding(vertical = 12.dp)); Button(onClick = onCreate, Modifier.fillMaxWidth()) { Text("Create network") }; Spacer(Modifier.height(10.dp)); OutlinedButton(onClick = onJoin, Modifier.fillMaxWidth()) { Text("Join with ticket") } } }

@Composable private fun JoinRequestCard(pj: EngineHolder.PendingJoin, onApprove: () -> Unit, onDeny: () -> Unit) { GlassCard(Modifier.fillMaxWidth()) { Text("Join request", color = Violet, style = MaterialTheme.typography.labelSmall); Text(pj.hostname, color = Color.White, style = MaterialTheme.typography.titleMedium); Text(pj.nodeId.take(16) + "…", color = Color(0xFFB8C0E5), style = MaterialTheme.typography.bodySmall); Text(pj.sas.joinToString("  "), color = Cyan, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Button(onClick = onApprove, Modifier.weight(1f)) { Text("Approve") }; OutlinedButton(onClick = onDeny, Modifier.weight(1f)) { Text("Deny") } } } }
@Composable private fun JoinSasDialog(sas: List<String>, onDismiss: () -> Unit) { androidx.compose.material3.AlertDialog(onDismissRequest = onDismiss, title = { Text("Verify join request") }, text = { Text(sas.joinToString("  ")) }, confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Got it") } }) }

private fun decodeAvatar(encoded: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching { android.util.Base64.decode(encoded, android.util.Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }.getOrNull()

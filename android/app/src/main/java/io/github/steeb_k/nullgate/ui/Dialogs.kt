package io.github.steeb_k.nullgate.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.util.Base64
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import io.github.steeb_k.nullgate.engine.EngineHolder
import io.github.steeb_k.nullgate.engine.LocalProfile
import io.github.steeb_k.nullgate.engine.ProfileKind
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus

/** Which modal is currently open. */
sealed interface Dialog {
    data object CreateNetwork : Dialog
    data class Join(val prefill: String? = null) : Dialog
    data object PeerTicket : Dialog
    data object FriendInvite : Dialog
    data object ControllerTicket : Dialog
    data object AuditLog : Dialog
    data object Settings : Dialog
    /** Device-level, so it is reachable with or without a network. */
    data object Relays : Dialog
    data object Rename : Dialog
    data object ToggleFreeze : Dialog
    data object OriginatorKey : Dialog
    data object RestoreOriginator : Dialog
    data object Rotate : Dialog
    data object Delete : Dialog
    data object Leave : Dialog
    data object Profile : Dialog
    data object ProfileEdit : Dialog
    data class MemberDetail(val member: MemberView) : Dialog
}

@Composable
fun AppDialogs(
    dialog: Dialog?,
    status: NetworkStatus?,
    onDismiss: () -> Unit,
    onScanTicket: ((String?) -> Unit) -> Unit,
    run: (suspend () -> Unit) -> Unit,
    snackbar: androidx.compose.material3.SnackbarHostState,
    open: (Dialog) -> Unit,
) {
    when (dialog) {
        null -> Unit
        Dialog.CreateNetwork -> CreateNetworkDialog(onDismiss)
        is Dialog.Join -> JoinDialog(onDismiss, onScanTicket, dialog.prefill)
        Dialog.PeerTicket -> PeerTicketDialog(status, onDismiss)
        Dialog.FriendInvite -> FriendInviteDialog(status, onDismiss)
        Dialog.ControllerTicket -> SimpleTicketDialog("Controller ticket", onDismiss) {
            EngineHolder.controllerTicket()
        }
        Dialog.AuditLog -> AuditLogDialog(onDismiss)
        Dialog.Settings -> SettingsDialog(status, onDismiss)
        Dialog.Relays -> RelaysDialog(onDismiss)
        Dialog.Rename -> TextPromptDialog(
            title = "Rename network",
            initial = status?.name.orEmpty(),
            label = "Network name",
            onDismiss = onDismiss,
        ) { run { EngineHolder.setNetworkName(it) }; onDismiss() }
        Dialog.ToggleFreeze -> ConfirmDialog(
            title = if (status?.frozen == true) "Unfreeze network?" else "Freeze network?",
            body = if (status?.frozen == true)
                "New devices will be able to join again."
            else "No new devices can join while frozen.",
            onDismiss = onDismiss,
        ) { run { EngineHolder.setFrozen(status?.frozen != true) }; onDismiss() }
        Dialog.OriginatorKey -> OriginatorKeyDialog(onDismiss, allowExport = true)
        Dialog.RestoreOriginator -> OriginatorKeyDialog(onDismiss, allowExport = false)
        Dialog.Rotate -> ConfirmDialog(
            title = "Rotate network?",
            body = "This revokes every current member and issues a fresh ticket. Members must " +
                "re-join with the new ticket.",
            onDismiss = onDismiss,
        ) { run { EngineHolder.rotateNetwork() }; onDismiss() }
        Dialog.Delete -> ConfirmDialog(
            title = if (status?.isOriginator == true) "Delete network?" else "Delete network from this device?",
            body = if (status?.isOriginator == true)
                "This dissolves the network for everyone. This cannot be undone."
            else
                "This removes your device from the network and clears its local membership. Other members will no longer see your profile.",
            onDismiss = onDismiss,
        ) {
            run {
                if (status?.isOriginator == true) EngineHolder.deleteNetwork()
                else EngineHolder.forgetNetworkOnDevice()
            }
            onDismiss()
        }
        Dialog.Leave -> ConfirmDialog(
            title = "Leave network?",
            body = "This device will forget the network. You can re-join later with a ticket.",
            onDismiss = onDismiss,
        ) { run { EngineHolder.leaveNetwork() }; onDismiss() }
        Dialog.Profile -> ProfileDialog(onDismiss, onEdit = { onDismiss(); open(Dialog.ProfileEdit) })
        Dialog.ProfileEdit -> ProfileEditDialog(onDismiss)
        is Dialog.MemberDetail -> MemberDetailDialog(dialog.member, status, onDismiss, run)
    }
}

@Composable
private fun ProfileDialog(onDismiss: () -> Unit, onEdit: (Dialog) -> Unit) {
    val profile by EngineHolder.activeProfile.collectAsState()
    val kind = if (EngineHolder.status.value?.isOriginator == true) ProfileKind.HOST else ProfileKind.GUEST
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profile") },
        text = {
            Column {
                Text(
                    "One shared identity per device. The network assigns exactly one status: Host for the creator or Guest for a ticket joiner.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(12.dp))
                androidx.compose.material3.Card(
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .62f),
                    ),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        ProfileThumb(profile.avatarBase64)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(profile.displayName.ifBlank { "Unnamed profile" }, style = MaterialTheme.typography.titleLarge)
                            Text("${kind.label} · shared with network", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(profile.bio.ifBlank { "No bio yet" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onEdit(Dialog.ProfileEdit) }) { Text("Edit profile") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun ProfileEditDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current by EngineHolder.activeProfile.collectAsState()
    var displayName by remember(current) { mutableStateOf(current.displayName) }
    var bio by remember(current) { mutableStateOf(current.bio) }
    var avatarBase64 by remember(current) { mutableStateOf(current.avatarBase64) }
    var backgroundBase64 by remember(current) { mutableStateOf(current.backgroundBase64) }
    val kind = if (EngineHolder.status.value?.isOriginator == true) ProfileKind.HOST else ProfileKind.GUEST
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val source = BitmapFactory.decodeStream(input) ?: return@use
                val edge = maxOf(source.width, source.height)
                val scaled = if (edge > 512) {
                    val ratio = 512f / edge
                    Bitmap.createScaledBitmap(source, (source.width * ratio).toInt().coerceAtLeast(1), (source.height * ratio).toInt().coerceAtLeast(1), true)
                } else source
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                val bytes = out.toByteArray()
                if (bytes.size <= 16 * 1024) avatarBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (scaled !== source) scaled.recycle()
                source.recycle()
            }
        }
    }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val source = BitmapFactory.decodeStream(input) ?: return@use
                val edge = maxOf(source.width, source.height)
                val ratio = if (edge > 1600) 1600f / edge else 1f
                val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(source, (source.width * ratio).toInt().coerceAtLeast(1), (source.height * ratio).toInt().coerceAtLeast(1), true) else source
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                val bytes = out.toByteArray()
                if (bytes.size <= 256 * 1024) backgroundBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (scaled !== source) scaled.recycle()
                source.recycle()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                androidx.compose.material3.Card(
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .62f)),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        ProfileThumb(avatarBase64)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(displayName.ifBlank { "Unnamed profile" }, style = MaterialTheme.typography.titleLarge)
                            Text("${kind.label} · assigned by network", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(bio.ifBlank { "Add a short bio" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                OutlinedTextField(value = displayName, onValueChange = { displayName = it.take(32) }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.size(8.dp))
                Text("Network status", style = MaterialTheme.typography.labelLarge)
                Text("${kind.label} (assigned by network; cannot be changed here)", color = MaterialTheme.colorScheme.primary)
                Text("Profile picture", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { picker.launch("image/*") }) { Text(if (avatarBase64 == null) "Choose image" else "Change image") }
                    if (avatarBase64 != null) TextButton(onClick = { avatarBase64 = null }) { Text("Remove") }
                }
                OutlinedTextField(value = bio, onValueChange = { bio = it.take(120) }, label = { Text("Short bio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.size(10.dp))
                Text("App background", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { backgroundPicker.launch("image/*") }) { Text(if (backgroundBase64 == null) "Choose image" else "Change image") }
                    if (backgroundBase64 != null) TextButton(onClick = { backgroundBase64 = null }) { Text("Reset") }
                }
                Text("Stored only on this device; compressed and limited to 256 KB.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                EngineHolder.saveProfile(context, current.copy(displayName = displayName, bio = bio, avatarBase64 = avatarBase64, backgroundBase64 = backgroundBase64))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ProfileThumb(encoded: String?) {
    val bitmap = remember(encoded) {
        encoded?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    androidx.compose.foundation.layout.Box(
        Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF65E7FF), androidx.compose.ui.graphics.Color(0xFFB78CFF)))),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap, "Profile picture", Modifier.fillMaxSize())
        else Text("?", color = androidx.compose.ui.graphics.Color(0xFF080B20), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CreateNetworkDialog(onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var ticket by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ticket == null) "Create a network" else "Network created") },
        text = {
            if (ticket == null) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Network name") },
                    singleLine = true,
                )
            } else {
                Column {
                    Text("Network ready. Share this friend invite to let a device join:")
                    Spacer(Modifier.size(8.dp))
                    QrAndText(InviteLink.build(ticket!!, name, EngineHolder.activeProfile.value.displayName))
                }
            }
        },
        confirmButton = {
            if (ticket == null) {
                TextButton(enabled = name.isNotBlank() && !busy, onClick = {
                    busy = true
                    scope.launch {
                        runCatching { EngineHolder.createNetwork(name.trim()) }
                            .onSuccess { ticket = it }
                            .onFailure { onDismiss() }
                        busy = false
                    }
                }) { Text("Create") }
            } else {
                TextButton(onClick = {
                    val invite = InviteLink.build(ticket!!, name, EngineHolder.activeProfile.value.displayName)
                    clipboard.setText(AnnotatedString(invite)); onDismiss()
                }) { Text("Copy invite & close") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun JoinDialog(onDismiss: () -> Unit, onScanTicket: ((String?) -> Unit) -> Unit, prefill: String?) {
    var ticket by remember(prefill) { mutableStateOf(prefill.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        // While the handshake is in flight the dialog stays put: dismissing it used to
        // cancel the join (dialog-scoped coroutine), and every failure was swallowed,
        // so a join that didn't work looked exactly like one that did.
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (busy) "Joining…" else "Join with LAN Host") },
        text = {
            Column {
                if (busy) {
                    Text(
                        "Waiting for a member of that network to approve this device. Keep both devices online.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.size(8.dp))
                }
                OutlinedTextField(
                    value = ticket,
                    onValueChange = { ticket = it; error = null },
                    label = { Text("LAN Host invite or link") },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!busy) {
                    Spacer(Modifier.size(8.dp))
                    TextButton(onClick = { onScanTicket { it?.let { s -> ticket = s; error = null } } }) {
                        Text("Scan invite QR")
                    }
                }
                error?.let {
                    Spacer(Modifier.size(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && ticket.isNotBlank(), onClick = {
                val invite = InviteLink.parse(ticket)
                if (invite == null) {
                    error = "Invalid LAN Host invite. Scan a GVAN QR or paste an ng1 ticket."
                } else {
                    error = null
                    busy = true
                    scope.launch {
                        try {
                            // Runs inside the dialog's scope on purpose: the dialog stays
                            // open until the engine answers, so the coroutine isn't
                            // cancelled mid-join, and a failure lands right here.
                            EngineHolder.joinNetwork(invite.ticket)
                            onDismiss()
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            error = e.message ?: "Could not join the network"
                            busy = false
                        }
                    }
                }
            }) { Text(if (busy) "Joining…" else "Join") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun FriendInviteDialog(status: NetworkStatus?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var invite by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(status?.name) {
        invite = runCatching {
            val ticket = EngineHolder.ticket()
            InviteLink.build(ticket, status?.name.orEmpty(), EngineHolder.activeProfile.value.displayName)
        }.onFailure { error = it.message ?: "Could not create invite" }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add friend") },
        text = {
            Column {
                Text("Share this LAN Host invite with a friend. They can scan it or open the link directly. The normal authenticated join and SAS approval still protect your VPN network.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.size(10.dp))
                invite?.let { QrAndText(it) } ?: Text(error ?: "Preparing secure invite…")
            }
        },
        confirmButton = {
            TextButton(enabled = invite != null, onClick = {
                val text = invite ?: return@TextButton
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }, "Share GVAN invite"))
            }) { Text("Share") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun PeerTicketDialog(status: NetworkStatus?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ticket by remember { mutableStateOf<String?>(null) }
    var singleUse by remember { mutableStateOf(status?.peerTicketSingleUse ?: false) }
    LaunchedEffect(Unit) { ticket = runCatching { EngineHolder.ticket() }.getOrNull() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join ticket") },
        text = {
            Column {
                val t = ticket
                if (t == null) Text("Loading…") else QrAndText(t)
                // The single-use switch is an originator control (matches the desktop
                // admin section); Controllers can still view/share the ticket itself.
                if (status?.isOriginator == true) {
                    Spacer(Modifier.size(12.dp))
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Switch(checked = singleUse, onCheckedChange = {
                            singleUse = it
                            scope.launch {
                                runCatching { EngineHolder.setPeerTicketSingleUse(it) }
                                ticket = runCatching { EngineHolder.ticket() }.getOrNull()
                            }
                        })
                        Spacer(Modifier.size(8.dp))
                        Text("Single-use ticket")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SimpleTicketDialog(
    title: String,
    onDismiss: () -> Unit,
    load: suspend () -> String,
) {
    var ticket by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { ticket = runCatching { load() }.getOrElse { "Error: ${it.message}" } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { ticket?.let { QrAndText(it) } ?: Text("Loading…") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun AuditLogDialog(onDismiss: () -> Unit) {
    var entries by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(Unit) {
        entries = runCatching {
            EngineHolder.auditLog().map { "${it.action} — ${it.actorName ?: it.actorNodeId.take(10)}" }
        }.getOrElse { listOf("Error: ${it.message}") }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Activity log") },
        text = {
            val e = entries
            if (e == null) Text("Loading…")
            else Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                if (e.isEmpty()) Text("No activity yet.")
                e.forEach { Text(it, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SettingsDialog(status: NetworkStatus?, onDismiss: () -> Unit) {
    val self = status?.members?.firstOrNull { it.isSelf }
    var hidden by remember { mutableStateOf(self?.hidden ?: false) }
    var accessOff by remember { mutableStateOf(self?.accessDisabled ?: false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column {
                ToggleRow("Disable remote access", "Block others from reaching this device (you can still reach them).", accessOff) {
                    accessOff = it
                    scope.launch { runCatching { EngineHolder.setRemoteAccessDisabled(it) } }
                }
                Spacer(Modifier.size(8.dp))
                ToggleRow("Hide from member list", "Ask other members not to show this device (implies the block).", hidden) {
                    hidden = it
                    scope.launch { runCatching { EngineHolder.setHidden(it) } }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/**
 * Master-key export/import. With [allowExport] (originator only) this backs up the key
 * *and* offers import; without it, it's the "Restore originator access" flow any member
 * can use to take over originator control by pasting a key exported elsewhere. Mirrors the
 * desktop Administration flyout, which shows backup-vs-restore by originator status.
 */
@Composable
private fun OriginatorKeyDialog(onDismiss: () -> Unit, allowExport: Boolean) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var exported by remember { mutableStateOf<String?>(null) }
    var importCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (allowExport) "Originator key" else "Restore originator access") },
        text = {
            Column {
                Text(
                    if (allowExport)
                        "Export the master recovery key, or import one on a new device."
                    else
                        "Paste the master recovery key exported from the originator device to " +
                            "take over originator control on this device.",
                )
                Spacer(Modifier.size(8.dp))
                if (allowExport) {
                    exported?.let {
                        Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { clipboard.setText(AnnotatedString(it)) }) { Text("Copy") }
                    }
                    TextButton(onClick = {
                        scope.launch { exported = runCatching { EngineHolder.exportOriginatorKey() }.getOrNull() }
                    }) { Text("Export key") }
                    Spacer(Modifier.size(12.dp))
                }
                OutlinedTextField(
                    value = importCode,
                    onValueChange = { importCode = it },
                    label = { Text("Import (ngkey1…)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = importCode.isNotBlank(), onClick = {
                val code = importCode.trim()
                scope.launch { runCatching { EngineHolder.importOriginatorKey(code) } }
                onDismiss()
            }) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun MemberDetailDialog(
    member: MemberView,
    status: NetworkStatus?,
    onDismiss: () -> Unit,
    run: (suspend () -> Unit) -> Unit,
) {
    val isOriginator = status?.isOriginator == true
    val canRemove = !member.isSelf && (isOriginator ||
        (status?.selfRole == "controller" && member.role == "peer"))
    val sharedName = member.profileName?.takeIf { it.isNotBlank() }
        ?: member.hostname ?: member.nodeId.take(12)
    val avatar = member.profileAvatar?.let { Base64.encodeToString(it, Base64.NO_WRAP) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Member profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                androidx.compose.material3.Card(
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f),
                    ),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        ProfileThumb(avatar)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(sharedName, style = MaterialTheme.typography.titleLarge)
                            Text(
                                listOfNotNull(member.profileKind?.replaceFirstChar { it.uppercase() }, member.role.takeIf { it.isNotBlank() })
                                    .joinToString(" · ").ifBlank { "Network member" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                member.profileBio?.takeIf { it.isNotBlank() } ?: "No bio shared yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                DetailLine("Status", if (member.online) "Online" else "Offline")
                DetailLine("Node", member.nodeId)
                member.virtualIp?.let { DetailLine("Virtual IP", it) }
                member.localIp?.let { DetailLine("Local IP", it) }
                member.publicIp?.let { DetailLine("Public IP", it) }
                member.location?.let { DetailLine("Location", it) }
                member.observedAddr?.let { DetailLine("Observed", it) }
                if (!member.isSelf && isOriginator) {
                    Spacer(Modifier.size(8.dp))
                    val controller = member.role == "controller"
                    TextButton(onClick = {
                        run { EngineHolder.setMemberRole(member.nodeId, !controller) }; onDismiss()
                    }) { Text(if (controller) "Demote to Peer" else "Promote to Controller") }
                }
                if (canRemove) {
                    TextButton(onClick = {
                        run { EngineHolder.removeMember(member.nodeId) }; onDismiss()
                    }) { Text("Remove from network") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

// --- small reusable pieces -------------------------------------------------

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TextPromptDialog(
    title: String,
    initial: String,
    label: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(enabled = value.isNotBlank(), onClick = { onConfirm(value.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
    }
}

/** A copyable string with a QR code above it (tickets / recovery keys). */
@Composable
private fun QrAndText(text: String) {
    val clipboard = LocalClipboardManager.current
    val bmp = remember(text) {
        runCatching {
            BarcodeEncoder().encodeBitmap(text, BarcodeFormat.QR_CODE, 600, 600)
        }.getOrNull()
    }
    Column {
        bmp?.let {
            Image(it.asImageBitmap(), contentDescription = "QR code", modifier = Modifier.size(220.dp))
        }
        Spacer(Modifier.size(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        TextButton(onClick = { clipboard.setText(AnnotatedString(text)) }) { Text("Copy") }
    }
}

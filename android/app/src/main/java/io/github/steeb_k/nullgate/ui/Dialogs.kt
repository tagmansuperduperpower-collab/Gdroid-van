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
import android.util.Log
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import io.github.steeb_k.nullgate.engine.EngineHolder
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
    data object UpdateInfo : Dialog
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
        Dialog.UpdateInfo -> UpdateInfoDialog(onDismiss)
        is Dialog.MemberDetail -> MemberDetailDialog(dialog.member, status, onDismiss, run)
    }
}

/**
 * The five-character join code for [ticket]. It is published to the code relay as
 * soon as the dialog opens, so the other device only has to type five characters
 * instead of a long ticket. The QR stays below as the offline alternative.
 */
@Composable
private fun JoinCodeCard(ticket: String?, modifier: Modifier = Modifier) {
    val source = ticket?.trim().orEmpty()
    // All state/effects are declared unconditionally (never after an early return):
    // the dialog first renders with no ticket and fills it in a moment later, and
    // the remember keys follow `source` so the code is published once it arrives.
    var code by remember(source) { mutableStateOf<String?>(null) }
    var error by remember(source) { mutableStateOf<String?>(null) }
    var attempt by remember(source) { mutableStateOf(0) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(source, attempt) {
        code = null
        error = null
        if (source.isEmpty()) return@LaunchedEffect
        if (!source.startsWith("ng1")) {
            error = "This ticket is not in the expected format."
            return@LaunchedEffect
        }
        val fresh = JoinCode.forTicket(source)
        JoinCode.publish(fresh, source)
            .onSuccess {
                Log.i("JoinCode", "published join code")
                code = fresh
            }
            .onFailure {
                Log.w("JoinCode", "publish failed", it)
                error = "Could not create a join code (${it.message ?: it.javaClass.simpleName}). Check your internet and tap Try again."
            }
    }
    if (source.isEmpty()) return
    Column(
        modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Text(
            "JOIN CODE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 2.sp,
        )
        Text(
            code ?: "•••••",
            modifier = Modifier.padding(vertical = 2.dp),
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 8.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
        )
        if (code != null) {
            Text(
                "Type this code on the other device. Scanning the QR below works too.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = { clipboard.setText(AnnotatedString(code.orEmpty())) }) {
                Text("Copy code")
            }
        } else {
            Text(
                error ?: "Creating code…",
                style = MaterialTheme.typography.bodySmall,
                color = if (error != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (error != null) {
                TextButton(onClick = { attempt++ }) { Text("Try again") }
            }
        }
    }
}

@Composable
private fun CreateNetworkDialog(onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var ticket by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    FluxDialog(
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
                    Text("Network ready. On the other device choose Join a network and enter this code:")
                    JoinCodeCard(ticket)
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
    var input by remember(prefill) { mutableStateOf(prefill.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join a network") },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; error = null },
                    label = { Text("5-character code") },
                    placeholder = { Text("e.g. K7QM2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "Enter the 5-character code from the host and you join straight away — no host approval needed. The code works from anywhere (same Wi-Fi or mobile data). A QR or invite link is accepted too.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.size(4.dp))
                TextButton(onClick = { onScanTicket { it?.let { s -> input = s; error = null } } }) {
                    Text("Scan invite QR")
                }
                if (busy) Text("Looking up the code…", style = MaterialTheme.typography.bodySmall)
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = input.isNotBlank() && !busy, onClick = {
                error = null
                busy = true
                scope.launch {
                    if (JoinCode.looksLikeCode(input)) {
                        val code = JoinCode.normalise(input)
                        JoinCode.fetch(code)
                            .onFailure { e ->
                                Log.w("JoinCode", "fetch failed", e)
                                error = when {
                                    e.message?.startsWith("No network found") == true ->
                                        "Code $code not found. Ask the host to open the join code again."
                                    else ->
                                        "Could not reach the code relay (${e.message ?: e.javaClass.simpleName}). Check your internet and try again."
                                }
                                busy = false
                            }
                            .onSuccess { ticket ->
                                runCatching { EngineHolder.joinNetwork(ticket) }
                                    .onSuccess { onDismiss() }
                                    .onFailure {
                                        error = it.message ?: "Could not join with that code"
                                        busy = false
                                    }
                            }
                    } else {
                        val invite = InviteLink.parse(input)
                        if (invite == null) {
                            error = "Enter the 5-character code, or scan the host's QR."
                            busy = false
                        } else {
                            runCatching { EngineHolder.joinNetwork(invite.ticket) }
                                .onSuccess { onDismiss() }
                                .onFailure {
                                    error = it.message ?: "Could not join with that invite"
                                    busy = false
                                }
                        }
                    }
                }
            }) { Text("Join") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add friend") },
        text = {
            Column {
                Text("Share this code or the QR with a friend. On their device they choose Join a network and enter the code to join straight away.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.size(6.dp))
                JoinCodeCard(invite?.let { InviteLink.parse(it)?.ticket })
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

    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join ticket") },
        text = {
            Column {
                val t = ticket
                if (t == null) Text("Loading…") else {
                    JoinCodeCard(t)
                    QrAndText(t)
                }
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
    FluxDialog(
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
    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Activity log") },
        text = {
            val e = entries
            if (e == null) Text("Loading…")
            else Column {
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

    FluxDialog(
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

    FluxDialog(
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

    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Member profile") },
        text = {
            Column {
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
                if (!member.isSelf) {
                    val ping = member.pingMs?.toInt()
                    val path = when (member.direct) {
                        true -> "Direct connection"
                        false -> "Relayed connection"
                        null -> "Path not measured yet"
                    }
                    DetailLine(
                        "Latency",
                        if (ping != null) "$ping ms · $path" else path,
                    )
                    if (member.direct == false) {
                        Text(
                            "Traffic to this member is going through a relay. For lower ping, add a relay server near both devices in Settings → Relay servers, or enable IPv6 / port forwarding so a direct path can form.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    } else if (member.direct == true) {
                        Text(
                            "Traffic is taking a direct path to this member. Route quality depends on the Wi-Fi/mobile network between the two devices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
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
    FluxDialog(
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
    FluxDialog(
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
    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
        bmp?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = "QR code",
                modifier = Modifier
                    .size(190.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Color.White)
                    .padding(8.dp),
            )
        }
        Spacer(Modifier.size(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = { clipboard.setText(AnnotatedString(text)) }) { Text("Copy invite link") }
    }
}

@Composable
private fun UpdateInfoDialog(onDismiss: () -> Unit) {
    val changes = listOf(
        "Complete interface rebuild: a new FLUX design language replaces the old screens — aurora backdrop, glass surfaces, floating dock and spring motion everywhere.",
        "New home screen: a live network core, device and latency stats, and one-tap access to Network, Members, Chat and Settings.",
        "Chat restyled: gradient bubbles, a glass composer, a presence-aware header and the same WhatsApp-style grouping, photos, replies and voice.",
        "Members and network screens rebuilt with presence rings, latency chips and clear Direct or Relay labels.",
        "Settings reorganised into Identity, Voice, Network, Danger zone and About groups with a cleaner row layout.",
        "Every tab now slides and scales with shared-axis motion; cards rise in a staggered flow and press with a spring.",
        "Accent colours now apply across the whole new interface, including the dock, the network core and glass borders.",
        "Profile backgrounds and looping video still work behind the new aurora layer.",
        "Fixed crashes in profile editing, member details, activity log and update info: dialogs now use a single scroll area.",
        "Ping is steadier and relay selection is smarter on mobile data, where UDP is often blocked.",
        "Final GVAN release: 1.9.3 is the last version. Credit · made by sham & slanZN",
    )
    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update info") },
        text = {
            Column {
                changes.forEach { line ->
                    Text(
                        "•  $line",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

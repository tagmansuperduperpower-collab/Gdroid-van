package io.github.steeb_k.nullgate.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import io.github.steeb_k.nullgate.engine.CHAT_MEDIA_PREFIX
import io.github.steeb_k.nullgate.engine.EngineHolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus

internal val ChatBg = Color(0xFF070A18)
internal val ChatPanel = Color(0xFF111832)
internal val ChatPanelBright = Color(0xFF182445)
internal val ChatText = Color(0xFFF5F5FF)
internal val ChatMuted = Color(0xFFABB8DD)

// ---------------------------------------------------------------------------
// Rebuilt profile dialogs
// ---------------------------------------------------------------------------

@Composable
fun ProfileDialog(onDismiss: () -> Unit, onEdit: (Dialog) -> Unit) {
    val profile by EngineHolder.activeProfile.collectAsState()
    val status by EngineHolder.status.collectAsState()
    val kind = status?.members?.firstOrNull { it.isSelf }?.profileKind
        ?: if (status?.isOriginator == true) "host" else "guest"
    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profile") },
        text = {
            Column {
                Text(
                    "One profile for this device. Host or Guest is assigned by the network.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChatPanelBright),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileThumb(profile.avatarBase64, 48.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(
                                profile.displayName.ifBlank { "No display name yet" },
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                "${kind.replaceFirstChar { it.uppercase() }} · shared with the network",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                profile.bio.ifBlank { "No bio yet" },
                                style = MaterialTheme.typography.bodySmall,
                                color = ChatMuted,
                            )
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
fun ProfileEditDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current by EngineHolder.activeProfile.collectAsState()
    var displayName by remember(current) { mutableStateOf(current.displayName) }
    var bio by remember(current) { mutableStateOf(current.bio) }
    var avatarBase64 by remember(current) { mutableStateOf(current.avatarBase64) }
    var backgroundBase64 by remember(current) { mutableStateOf(current.backgroundBase64) }
    var backgroundVideoUri by remember(current) { mutableStateOf(current.backgroundVideoUri) }
    var avatarError by remember { mutableStateOf<String?>(null) }
    var backgroundError by remember { mutableStateOf<String?>(null) }
    var backgroundNote by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val encoded = encodeImage(context, uri, maxEdge = 512, maxBytes = 16 * 1024)
            if (encoded == null) {
                avatarError = "That image could not be processed or is over 16 KB."
            } else {
                avatarError = null
                avatarBase64 = encoded
            }
        }
    }
    // One picker for the background: the system picker grants access to the
    // gallery, and either an image (compressed and stored locally) or a video
    // (content URI that loops full screen) can be chosen.
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            backgroundError = null
            backgroundNote = null
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            if (mime.startsWith("video/")) {
                val kept = runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }.isSuccess
                backgroundVideoUri = uri.toString()
                backgroundBase64 = null
                if (!kept) {
                    backgroundNote = "This video could not be remembered across restarts. If the background disappears, pick it again."
                }
            } else {
                val encoded = runCatching {
                    encodeImage(context, uri, maxEdge = 1600, maxBytes = 256 * 1024)
                }.getOrNull()
                if (encoded == null) {
                    backgroundError = "That file could not be opened as a photo. Try a JPG or PNG image."
                } else {
                    backgroundBase64 = encoded
                    backgroundVideoUri = null
                }
            }
        }
    }
    // Photos access is optional: the system picker can open the gallery without
    // it. We still ask once, as requested, and always continue to the picker —
    // a denied permission must never leave the user stuck.
    val galleryPermission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val backgroundPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            backgroundNote = "Photos access was denied. The system picker still works — choose your background from there."
        }
        backgroundPicker.launch(arrayOf("image/*", "video/*"))
    }
    val openBackgroundPicker = {
        val granted = ContextCompat.checkSelfPermission(context, galleryPermission) ==
            PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ) == PackageManager.PERMISSION_GRANTED)
        if (granted) {
            backgroundPicker.launch(arrayOf("image/*", "video/*"))
        } else {
            backgroundPermission.launch(galleryPermission)
        }
    }

    FluxDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit profile") },
        text = {
            Column {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChatPanelBright),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileThumb(avatarBase64, 48.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(
                                displayName.ifBlank { "No display name yet" },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                bio.ifBlank { "Add a short bio" },
                                style = MaterialTheme.typography.bodySmall,
                                color = ChatMuted,
                            )
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(32) },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(8.dp))
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(120) },
                    label = { Text("Short bio") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(12.dp))
                Text("Profile picture", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { avatarPicker.launch("image/*") }) {
                        Text(if (avatarBase64 == null) "Choose picture" else "Change picture")
                    }
                    if (avatarBase64 != null) {
                        TextButton(onClick = { avatarBase64 = null; avatarError = null }) { Text("Remove") }
                    }
                }
                avatarError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.size(8.dp))
                Text("Add background", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val hasBackground = backgroundBase64 != null || backgroundVideoUri != null
                    TextButton(onClick = openBackgroundPicker) {
                        Text(if (hasBackground) "Change background" else "Add background")
                    }
                    if (hasBackground) {
                        TextButton(onClick = {
                            backgroundBase64 = null
                            backgroundVideoUri = null
                            backgroundError = null
                            backgroundNote = null
                        }) { Text("Remove") }
                    }
                }
                Text(
                    when {
                        backgroundVideoUri != null -> "Video background chosen. Loops full screen behind the app; stored on this device only."
                        backgroundBase64 != null -> "Image background chosen. Stored on this device only."
                        else -> "Choose an image or a looping video from the gallery. Stored on this device only."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                backgroundError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                backgroundNote?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = displayName.trim().isNotEmpty(),
                onClick = {
                    EngineHolder.saveProfile(
                        context,
                        current.copy(
                            displayName = displayName,
                            bio = bio,
                            avatarBase64 = avatarBase64,
                            backgroundBase64 = backgroundBase64,
                            backgroundVideoUri = backgroundVideoUri,
                        ),
                    )
                    onDismiss()
                },
            ) { Text("Save & share") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ProfileThumb(encoded: String?, size: Dp = 40.dp) {
    val bitmap = remember(encoded) {
        encoded?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF65E7FF), Color(0xFFB78CFF)))),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = "Profile picture", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text("?", color = ChatBg, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Decode, scale and JPEG-compress a picked image until it fits [maxBytes]. */
internal fun encodeImage(context: Context, uri: Uri, maxEdge: Int, maxBytes: Int): String? {
    val source = runCatching {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull() ?: return null
    val edge = maxOf(source.width, source.height)
    val ratio = if (edge > maxEdge) maxEdge.toFloat() / edge else 1f
    var current = if (ratio < 1f) {
        Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true,
        ).also { if (it !== source) source.recycle() }
    } else {
        source
    }
    var bytes = compressJpeg(current, 84, maxBytes)
    while (bytes.size > maxBytes && current.width > 128 && current.height > 128) {
        val nextWidth = (current.width * 3 / 4).coerceAtLeast(1)
        val nextHeight = (current.height * 3 / 4).coerceAtLeast(1)
        val next = Bitmap.createScaledBitmap(current, nextWidth, nextHeight, true)
        if (next !== current) current.recycle()
        current = next
        bytes = compressJpeg(current, 76, maxBytes)
    }
    current.recycle()
    return if (bytes.size <= maxBytes) Base64.encodeToString(bytes, Base64.NO_WRAP) else null
}

private fun compressJpeg(bitmap: Bitmap, startQuality: Int, maxBytes: Int): ByteArray {
    var quality = startQuality
    var bytes: ByteArray
    while (true) {
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        bytes = out.toByteArray()
        if (bytes.size <= maxBytes || quality <= 36) return bytes
        quality -= 8
    }
}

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

private val ChatBg = Color(0xFF070A18)
private val ChatPanel = Color(0xFF111832)
private val ChatPanelBright = Color(0xFF182445)
private val ChatText = Color(0xFFF5F5FF)
private val ChatMuted = Color(0xFFABB8DD)

// ---------------------------------------------------------------------------
// Rebuilt chat screen
// ---------------------------------------------------------------------------

@Composable
fun ChatTab(status: NetworkStatus?, bottomBarVisible: Boolean = false) {
    val messages by EngineHolder.chatMessages.collectAsState()
    val typingUsers by EngineHolder.typingUsers.collectAsState()
    val profile by EngineHolder.activeProfile.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Pair<String, String>?>(null) }
    val context = LocalContext.current
    var mediaError by remember { mutableStateOf<String?>(null) }
    var viewerPhoto by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val encoded = encodeImage(context, uri, maxEdge = 720, maxBytes = 48 * 1024)
            if (encoded == null) {
                mediaError = "That photo could not be processed or is too large."
            } else {
                mediaError = null
                EngineHolder.sendChatMessage(CHAT_MEDIA_PREFIX + encoded, replyTo)
                replyTo = null
            }
        }
    }

    if (status == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Join a network to use chat",
                color = ChatMuted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }

    // Only follow new messages when the reader is already at the bottom; while
    // they scroll up to read history the list must not jump under their finger.
    val atBottom by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            last == null || last.index >= messages.lastIndex - 1
        }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && atBottom) listState.animateScrollToItem(messages.lastIndex)
    }
    // Broadcast the typing state only when it changes: one datagram when typing
    // starts and one when it stops, instead of one per keystroke.
    var typingSent by remember { mutableStateOf(false) }
    LaunchedEffect(draft) {
        if (draft.isBlank()) {
            if (typingSent) {
                EngineHolder.setChatTyping(false)
                typingSent = false
            }
        } else {
            if (!typingSent) {
                EngineHolder.setChatTyping(true)
                typingSent = true
            }
            delay(1400)
            EngineHolder.setChatTyping(false)
            typingSent = false
        }
    }

    val onlineCount = status.members.count { it.online }
    val selfName = profile.displayName.trim().ifBlank { "You" }
    // One lookup table for the whole list instead of a linear scan per message.
    val membersById = remember(status.members) { status.members.associateBy { it.nodeId } }
    // When the bottom bar is hidden (keyboard open, or tablet) the chat tab owns
    // the bottom inset: max(IME, navigation bar) so the composer sits flush on
    // the keyboard without a gap and never floats.
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
            .then(
                // API 30+ runs with adjustNothing, so the window is not resized
                // by the keyboard and the IME inset is applied here exactly once
                // (the composer sits flush on the keyboard, no empty gap).
                // API < 30 resizes the window itself (adjustResize), so no extra
                // bottom inset is added there.
                if (bottomBarVisible || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) Modifier
                else Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                )
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(ChatPanel.copy(alpha = .94f), ChatPanelBright.copy(alpha = .78f)),
                    )
                )
                .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, FluxViolet),
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Chat,
                    contentDescription = null,
                    tint = FluxInk,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    status.name.ifBlank { "Network chat" },
                    color = ChatText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${status.members.size} members · $onlineCount online",
                    color = ChatMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FluxChip("LIVE", FluxMint)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(MaterialTheme.colorScheme.primary.copy(alpha = .28f), Color.Transparent),
                                )
                            )
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .35f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Chat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Spacer(Modifier.size(14.dp))
                    Text(
                        "No messages yet",
                        color = ChatText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Send the first message to your network.",
                        color = ChatMuted,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(messages, key = { _, item -> item.key }) { index, item ->
                        val previous = messages.getOrNull(index - 1)
                        // WhatsApp-style grouping: consecutive messages from the
                        // same sender within five minutes share one header, so a
                        // burst of short messages reads as one block.
                        val showHeader = previous == null || previous.system ||
                            previous.senderId != item.senderId ||
                            item.timestamp - previous.timestamp > 5 * 60_000L
                        ChatBubble(
                            item = item,
                            own = item.senderId == status.selfNodeId,
                            member = membersById[item.senderId],
                            showHeader = showHeader,
                            ownName = selfName,
                            onReply = {
                                val who = if (item.senderId == status.selfNodeId) selfName
                                else item.displayName.ifBlank { "Member" }
                                val preview = if (item.text.startsWith(CHAT_MEDIA_PREFIX)) "Photo" else item.text
                                replyTo = who to preview.take(160)
                            },
                            onDelete = {
                                // Only your own messages can be deleted.
                                if (item.senderId == status.selfNodeId) {
                                    EngineHolder.deleteChatMessage(item.senderId, item.timestamp)
                                }
                            },
                            onMediaClick = { viewerPhoto = it },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = typingUsers.isNotEmpty(),
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut() + slideOutVertically { -it / 3 },
        ) {
            val typingEntries = typingUsers.entries.take(3)
            // Prominent pill above the composer: profile picture(s), who is
            // typing and animated dots, so it is clear who is writing.
            Row(
                Modifier.padding(start = 4.dp, top = 3.dp, bottom = 3.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ChatPanel.copy(alpha = 0.92f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                typingEntries.forEach { (id, _) ->
                    val member = status.members.firstOrNull { it.nodeId == id }
                    val avatar = remember(member?.profileAvatar) {
                        member?.profileAvatar?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                    }
                    Box(Modifier.padding(end = 4.dp)) {
                        ProfileThumb(avatar, 22.dp)
                    }
                }
                val names = typingEntries.joinToString(", ") { it.value.ifBlank { "Someone" } }
                Text(
                    if (typingEntries.size == 1) "$names is typing" else "$names are typing",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 190.dp),
                )
                TypingDots()
            }
        }
        AnimatedVisibility(
            visible = replyTo != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            val replying = replyTo
            if (replying != null) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ChatPanel)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(width = 3.dp, height = 28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(
                            "Replying to ${replying.first}",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            replying.second,
                            color = ChatMuted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = { replyTo = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text("Cancel", color = ChatMuted, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
        mediaError?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        ) {
            val attachSource = remember { MutableInteractionSource() }
            IconButton(
                interactionSource = attachSource,
                onClick = { photoPicker.launch("image/*") },
                modifier = Modifier
                    .padding(end = 4.dp, bottom = 1.dp)
                    .fluidPress(attachSource)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(ChatPanelBright, ChatPanel)))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .26f), CircleShape),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Send photo",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            // Compact FLUX composer: one glass pill that starts at a single
            // line and grows to five, lighting its edge while you type.
            val composerEdge by animateColorAsState(
                targetValue = if (draft.isNotEmpty()) MaterialTheme.colorScheme.primary.copy(alpha = .55f)
                else Color.White.copy(alpha = .10f),
                animationSpec = tween(240),
                label = "composer-edge",
            )
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(ChatPanel, ChatPanelBright.copy(alpha = .82f))))
                    .border(1.dp, composerEdge, RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    Text(
                        "Message",
                        color = ChatMuted.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it.take(2000) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = ChatText),
                    maxLines = 5,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val canSend = draft.trim().isNotEmpty()
            val sendSource = remember { MutableInteractionSource() }
            IconButton(
                interactionSource = sendSource,
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        EngineHolder.sendChatMessage(text, replyTo)
                        replyTo = null
                        draft = ""
                        scope.launch {
                            if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                        }
                    }
                },
                enabled = canSend,
                modifier = Modifier
                    .padding(start = 6.dp, bottom = 1.dp)
                    .fluidPress(sendSource)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (canSend) Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, FluxViolet),
                        ) else Brush.linearGradient(listOf(ChatPanelBright, ChatPanel))
                    )
                    .border(
                        1.dp,
                        if (canSend) Color.White.copy(alpha = .30f) else Color.White.copy(alpha = .08f),
                        CircleShape,
                    ),
            ) {
                Icon(
                    Icons.Default.Send,
                    contentDescription = "Send message",
                    tint = if (canSend) FluxInk else ChatMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    viewerPhoto?.let { photo ->
        MediaViewerDialog(photo) { viewerPhoto = null }
    }
}

@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing-dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "typing-phase",
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
        val active = phase.toInt() % 3
        repeat(3) { i ->
            Box(
                Modifier.padding(horizontal = 1.5.dp).size(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (i == active) MaterialTheme.colorScheme.primary
                        else ChatMuted.copy(alpha = 0.35f)
                    ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    item: EngineHolder.ChatItem,
    own: Boolean,
    ownName: String = "You",
    member: MemberView? = null,
    showHeader: Boolean = true,
    onReply: () -> Unit = {},
    onDelete: () -> Unit = {},
    onMediaClick: (androidx.compose.ui.graphics.ImageBitmap) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (item.system) {
        Text(
            item.text,
            color = ChatMuted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            textAlign = TextAlign.Center,
        )
        return
    }
    val idx = (item.senderId.hashCode() and Int.MAX_VALUE) % 5
    val bubblePalette = listOf(
        Color(0xFF1E3A4F),
        Color(0xFF3A2E56),
        Color(0xFF214A41),
        Color(0xFF533247),
        Color(0xFF4A3D22),
    )
    val namePalette = listOf(
        Color(0xFF6FE3FF),
        Color(0xFFC9A2FF),
        Color(0xFF6EE7A8),
        Color(0xFFFF9BC8),
        Color(0xFFFFD166),
    )
    val bubbleColor = if (own) Color(0xFF1B5E58) else bubblePalette[idx]
    val accent = MaterialTheme.colorScheme.primary
    val bubbleShape = RoundedCornerShape(
        topStart = if (showHeader) 20.dp else 8.dp,
        topEnd = if (showHeader) 20.dp else 8.dp,
        bottomStart = if (own) 20.dp else 5.dp,
        bottomEnd = if (own) 5.dp else 20.dp,
    )
    val bubbleBrush = if (own) {
        Brush.linearGradient(listOf(accent.copy(alpha = .34f), Color(0xFF3B2E72).copy(alpha = .62f)))
    } else {
        Brush.linearGradient(listOf(bubbleColor.copy(alpha = .92f), FluxPanelHi.copy(alpha = .88f)))
    }
    val bubbleEdge = if (own) {
        Brush.linearGradient(listOf(accent.copy(alpha = .65f), FluxViolet.copy(alpha = .45f)))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .03f)))
    }
    val senderColor = if (own) Color(0xFF9CF5E6) else namePalette[idx]
    val isHost = member?.profileKind == "host"
    val isMedia = item.text.startsWith(CHAT_MEDIA_PREFIX)
    val time = DateFormat.format("HH:mm", item.timestamp).toString()
    val photo = remember(item.key, isMedia) {
        if (!isMedia) null else runCatching {
            val bytes = Base64.decode(item.text.removePrefix(CHAT_MEDIA_PREFIX), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    val density = LocalDensity.current
    val photoSize = remember(photo, density) {
        photo?.let { bmp ->
            val maxW = with(density) { 220.dp.toPx() }
            val maxH = with(density) { 280.dp.toPx() }
            val s = minOf(maxW / bmp.width, maxH / bmp.height)
            with(density) { (bmp.width * s).toDp() to (bmp.height * s).toDp() }
        }
    }
    // Swipe a message sideways to quote it in the reply bar. The bubble follows
    // the finger a little so the gesture feels connected, then springs back.
    var dragX by remember(item.key) { mutableStateOf(0f) }
    // Long-press opens the per-message menu: copy, reply and (own only) delete.
    var showMenu by remember(item.key) { mutableStateOf(false) }
    val menuScale by animateFloatAsState(
        targetValue = if (showMenu) 0.985f else 1f,
        animationSpec = spring(dampingRatio = .62f, stiffness = 620f),
        label = "bubble-menu-scale",
    )
    val context = LocalContext.current
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .pointerInput(item.key) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(dragX) > 90f) onReply()
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                ) { _, dragAmount ->
                    dragX = (dragX + dragAmount).coerceIn(-140f, 140f)
                }
            },
    ) {
        val maxBubbleWidth = maxWidth * 0.80f
        if (kotlin.math.abs(dragX) > 24f) {
            Text(
                "Reply",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(if (own) Alignment.CenterStart else Alignment.CenterEnd),
            )
        }
        Row(
            Modifier.fillMaxWidth().offset { IntOffset(dragX.roundToInt(), 0) },
            horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
        ) {
            // FLUX bubble: gradient glass with a lit edge. It still wraps its
            // text (or the photo's own aspect ratio) instead of stretching.
            Surface(
                color = Color.Transparent,
                shape = bubbleShape,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .widthIn(max = maxBubbleWidth)
                    .graphicsLayer { scaleX = menuScale; scaleY = menuScale }
                    .clip(bubbleShape)
                    .background(bubbleBrush)
                    .border(1.dp, bubbleEdge, bubbleShape)
                    .combinedClickable(
                        onClick = { if (isMedia && photo != null) onMediaClick(photo) },
                        onLongClick = { showMenu = true },
                    ),
            ) {
                Box {
                    Column(
                        Modifier.padding(
                            horizontal = if (isMedia) 4.dp else 10.dp,
                            vertical = if (isMedia) 4.dp else if (showHeader) 6.dp else 4.dp,
                        ),
                    ) {
                        if (showHeader) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(
                                    start = if (isMedia) 4.dp else 0.dp,
                                    end = if (isMedia) 4.dp else 0.dp,
                                    top = if (isMedia) 2.dp else 0.dp,
                                ),
                            ) {
                                Text(
                                    if (own) ownName else item.displayName.ifBlank { "Member" },
                                    color = senderColor,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isHost) {
                                    Text(
                                        "Host",
                                        color = Color(0xFF63F5B0),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(start = 5.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color.White.copy(alpha = 0.10f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        if (item.replySender != null && item.replyText != null) {
                            Column(
                                Modifier
                                    .padding(
                                        start = if (isMedia) 4.dp else 0.dp,
                                        end = if (isMedia) 4.dp else 0.dp,
                                        top = 3.dp,
                                        bottom = 2.dp,
                                    )
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color.Black.copy(alpha = 0.24f))
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    item.replySender,
                                    color = Color(0xFF9CF5E6),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    item.replyText,
                                    color = ChatText.copy(alpha = 0.86f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isMedia) {
                            if (photo != null && photoSize != null) {
                                val (mediaW, mediaH) = photoSize
                                // The media bubble follows the photo's real aspect
                                // ratio (horizontal and vertical) up to 220×280 dp.
                                Box(
                                    Modifier
                                        .padding(top = 2.dp)
                                        .size(mediaW, mediaH)
                                        .clip(RoundedCornerShape(10.dp)),
                                ) {
                                    Image(
                                        photo,
                                        contentDescription = "Shared photo. Tap to open full screen.",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Text(
                                        time,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(5.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.48f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            } else {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        "Photo unavailable",
                                        color = ChatMuted,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Spacer(Modifier.size(width = 8.dp, height = 1.dp))
                                    Text(
                                        time,
                                        color = ChatMuted.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                    )
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    item.text,
                                    color = ChatText,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.size(width = 8.dp, height = 1.dp))
                                Text(
                                    time,
                                    color = ChatMuted.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                    modifier = Modifier.padding(bottom = 1.dp),
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.width(182.dp),
                    ) {
                        val enter = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            enter.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
                        }
                        var itemIndex = 0
                        if (!isMedia) {
                            FluidMenuItem(
                                icon = Icons.Default.ContentCopy,
                                label = "Copy",
                                tint = ChatText,
                                progress = enter.value,
                                index = itemIndex++,
                            ) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as android.content.ClipboardManager
                                clipboard.setPrimaryClip(
                                    android.content.ClipData.newPlainText("Chat message", item.text),
                                )
                                showMenu = false
                            }
                        }
                        FluidMenuItem(
                            icon = Icons.Default.Reply,
                            label = "Reply",
                            tint = MaterialTheme.colorScheme.primary,
                            progress = enter.value,
                            index = itemIndex++,
                        ) {
                            showMenu = false
                            onReply()
                        }
                        if (own) {
                            FluidMenuItem(
                                icon = Icons.Default.Delete,
                                label = "Delete for everyone",
                                tint = Color(0xFFFF8A9B),
                                progress = enter.value,
                                index = itemIndex++,
                            ) {
                                showMenu = false
                                onDelete()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FluidMenuItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    progress: Float,
    index: Int,
    onClick: () -> Unit,
) {
    val alpha = ((progress - index * 0.16f) / 0.60f).coerceIn(0f, 1f)
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .graphicsLayer {
                this.alpha = alpha
                translationX = (1f - alpha) * 30f
                scaleX = 0.92f + 0.08f * alpha
                scaleY = 0.92f + 0.08f * alpha
            }
            .clip(RoundedCornerShape(12.dp))
            .fluidPress(source, pressedScale = 0.93f)
            .clickable(source, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(10.dp))
        Text(label, color = tint, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MediaViewerDialog(photo: androidx.compose.ui.graphics.ImageBitmap, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        var scale by remember(photo) { mutableStateOf(1f) }
        var offset by remember(photo) { mutableStateOf(Offset.Zero) }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Image(
                photo,
                contentDescription = "Shared photo full screen",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(photo) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val next = (scale * zoom).coerceIn(1f, 5f)
                            scale = next
                            offset = if (next > 1f) {
                                val boundX = size.width * (next - 1f) / 2f
                                val boundY = size.height * (next - 1f) / 2f
                                Offset(
                                    (offset.x + pan.x).coerceIn(-boundX, boundX),
                                    (offset.y + pan.y).coerceIn(-boundY, boundY),
                                )
                            } else Offset.Zero
                        }
                    }
                    .pointerInput(photo) {
                        detectTapGestures(onDoubleTap = {
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        })
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close photo", tint = Color.White)
                }
                Text(
                    if (scale > 1f) "Double-tap to reset · pinch to zoom" else "Pinch or double-tap to zoom",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 26.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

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
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
private fun encodeImage(context: Context, uri: Uri, maxEdge: Int, maxBytes: Int): String? {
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

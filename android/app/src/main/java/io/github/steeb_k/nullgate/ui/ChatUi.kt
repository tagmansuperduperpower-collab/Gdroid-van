package io.github.steeb_k.nullgate.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.steeb_k.nullgate.engine.CHAT_MEDIA_PREFIX
import io.github.steeb_k.nullgate.engine.EngineHolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.ipn_mobile.MemberView
import uniffi.ipn_mobile.NetworkStatus
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Chat UI state kept above the tab content. Switching tabs disposes the
 * ChatTab composable, so the list state and "follow newest" flag live here:
 * coming back to Chat returns to the exact spot you left instead of jumping
 * back to the first message.
 */
class ChatUiState {
    val listState = LazyListState()
    var followLatest by mutableStateOf(true)
    var initialized by mutableStateOf(false)
    var autoScroll by mutableStateOf(false)
    var draft by mutableStateOf("")
    var replyTo by mutableStateOf<Pair<String, String>?>(null)
    var networkKey by mutableStateOf<String?>(null)
}

// ---------------------------------------------------------------------------
// Chat screen
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatTab(status: NetworkStatus?, bottomBarVisible: Boolean, ui: ChatUiState) {
    val messages by EngineHolder.chatMessages.collectAsState()
    val typingUsers by EngineHolder.typingUsers.collectAsState()
    val profile by EngineHolder.activeProfile.collectAsState()
    val listState = ui.listState
    val scope = rememberCoroutineScope()
    val draft = ui.draft
    val context = LocalContext.current
    var mediaError by remember { mutableStateOf<String?>(null) }
    var viewerPhoto by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val encoded = encodeImage(context, uri, maxEdge = 720, maxBytes = 48 * 1024)
            if (encoded == null) {
                mediaError = "That photo could not be read or is too large."
            } else {
                mediaError = null
                ui.followLatest = true
                EngineHolder.sendChatMessage(CHAT_MEDIA_PREFIX + encoded, ui.replyTo)
                ui.replyTo = null
            }
        }
    }

    if (status == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Join a network to use chat",
                color = ChatMuted,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }

    // Starting a different network resets the composer and the follow state,
    // while a normal tab switch keeps the scroll position, draft and reply.
    val networkKey = status.selfNodeId + "|" + status.name
    LaunchedEffect(networkKey) {
        if (ui.networkKey != networkKey) {
            ui.networkKey = networkKey
            ui.followLatest = true
            ui.initialized = false
            ui.autoScroll = false
            ui.draft = ""
            ui.replyTo = null
        }
    }

    // Follow new messages while the reader is at the bottom. If they scrolled
    // up to read older messages, new arrivals must not move the list.
    LaunchedEffect(ui) {
        // First time: start at the newest message.
        if (!ui.initialized) {
            ui.initialized = true
            ui.followLatest = true
            if (messages.isNotEmpty()) {
                ui.autoScroll = true
                try {
                    listState.scrollToItem(messages.lastIndex)
                } finally {
                    ui.autoScroll = false
                }
            }
        } else if (messages.isNotEmpty() && ui.followLatest) {
            // Returned to the tab while following: catch up quietly.
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            if (lastVisible < messages.lastIndex) {
                ui.autoScroll = true
                try {
                    listState.scrollToItem(messages.lastIndex)
                } finally {
                    ui.autoScroll = false
                }
            }
        }
        // Track only user scrolling. Programmatic scrolls set autoScroll, so
        // they never clear followLatest on their way to the bottom.
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.collect { (last, total) ->
            if (!ui.autoScroll && total > 0 && last >= 0) {
                ui.followLatest = last >= total - 2
            }
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.key) {
        if (ui.initialized && ui.followLatest && messages.isNotEmpty()) {
            ui.autoScroll = true
            try {
                listState.animateScrollToItem(messages.lastIndex)
            } finally {
                ui.autoScroll = false
            }
        }
    }

    // Broadcast the typing state only when it changes: one datagram when typing
    // starts and one when it stops, instead of one per keystroke.
    var typingSent by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { EngineHolder.setChatTyping(false) }
    }
    LaunchedEffect(ui.draft) {
        if (ui.draft.isBlank()) {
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
    val membersById = remember(status.members) { status.members.associateBy { it.nodeId } }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp)
            .then(
                // API 30+ runs with adjustNothing, so the window is not resized
                // by the keyboard and the IME inset is applied here exactly once.
                // API < 30 resizes the window itself (adjustResize), so no extra
                // bottom inset is added there.
                if (bottomBarVisible || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) Modifier
                else Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                )
            ),
    ) {
        ChatHeader(
            status = status,
            onlineCount = onlineCount,
            onClear = { showClearConfirm = true },
        )
        FluxEnergyLine(
            online = status.online,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(16.dp),
            height = 16.dp,
            alpha = .85f,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            ChatAurora(Modifier.fillMaxSize())
            if (messages.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    FluxBeacon(
                        Icons.Default.Chat,
                        size = 152.dp,
                        online = status.online,
                    )
                    Spacer(Modifier.size(16.dp))
                    Text(
                        "No messages yet",
                        color = ChatText,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Say hello to your network.",
                        color = ChatMuted,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(messages, key = { _, item -> item.key }) { index, item ->
                        val previous = messages.getOrNull(index - 1)
                        // Consecutive messages from the same sender within five
                        // minutes share one header.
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
                                ui.replyTo = who to preview.take(160)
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

            // Jump back to the newest message when reading older ones.
            AnimatedVisibility(
                visible = !ui.followLatest && messages.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                enter = fadeIn(tween(180)) + scaleIn(initialScale = .78f, animationSpec = spring(dampingRatio = .52f, stiffness = 520f)) +
                    slideInVertically(spring(dampingRatio = .55f, stiffness = 480f)) { it / 2 },
                exit = fadeOut(tween(140)) + scaleOut(targetScale = .82f),
            ) {
                val jumpSource = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .fluidPress(jumpSource, pressedScale = .92f)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(listOf(ChatPanelBright, ChatPanel)))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .55f), RoundedCornerShape(50))
                        .clickable(jumpSource, indication = null) {
                            ui.followLatest = true
                            ui.autoScroll = true
                            scope.launch {
                                try {
                                    if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                                } finally {
                                    ui.autoScroll = false
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Latest",
                        color = ChatText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = typingUsers.isNotEmpty(),
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut() + slideOutVertically { -it / 3 },
        ) {
            val typingEntries = typingUsers.entries.take(3)
            Row(
                Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ChatPanel.copy(alpha = 0.95f))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .24f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                typingEntries.forEach { (id, _) ->
                    val member = status.members.firstOrNull { it.nodeId == id }
                    val avatar = remember(member?.profileAvatar) {
                        member?.profileAvatar?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                    }
                    Box(Modifier.padding(end = 4.dp)) {
                        ProfileThumb(avatar, 24.dp)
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
            visible = ui.replyTo != null,
            enter = fadeIn(tween(160)) + slideInVertically(spring(dampingRatio = .62f, stiffness = 420f)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 2 },
        ) {
            val replying = ui.replyTo
            if (replying != null) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ChatPanel)
                        .border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(width = 3.dp, height = 30.dp)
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
                        onClick = { ui.replyTo = null },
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp),
        ) {
            val attachSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(48.dp)
                    .padding(bottom = 5.dp)
                    .fluidPress(attachSource, pressedScale = .88f)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(ChatPanelBright, ChatPanel)))
                    .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = .30f), CircleShape)
                    .clickable(attachSource, indication = null) { photoPicker.launch("image/*") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Send a photo",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(23.dp),
                )
            }

            // Composer glass: grows with the text, lights its edge on focus and
            // carries a moving sheen while there is something to send.
            var composerFocused by remember { mutableStateOf(false) }
            val composerScale by animateFloatAsState(
                targetValue = if (composerFocused || draft.isNotEmpty()) 1.012f else 1f,
                animationSpec = spring(dampingRatio = .6f, stiffness = 520f),
                label = "composer-scale",
            )
            val composerEdge by animateColorAsState(
                targetValue = if (draft.isNotEmpty() || composerFocused) MaterialTheme.colorScheme.primary.copy(alpha = .62f)
                else Color.White.copy(alpha = .10f),
                animationSpec = tween(240),
                label = "composer-edge",
            )
            val sheenPhase by rememberInfiniteTransition(label = "composer-sheen")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(3000, easing = LinearEasing)),
                    label = "composer-sheen-x",
                )
            Box(
                Modifier
                    .weight(1f)
                    .graphicsLayer { scaleX = composerScale; scaleY = composerScale }
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(Brush.linearGradient(listOf(ChatPanel, ChatPanelBright.copy(alpha = .88f))))
                    .border(1.2.dp, composerEdge, RoundedCornerShape(25.dp)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(Modifier.matchParentSize()) {
                    if (draft.isNotEmpty()) {
                        val band = size.width * .42f
                        val x = -band + sheenPhase * (size.width + band * 1.5f)
                        drawRect(
                            brush = Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = .055f), Color.Transparent),
                                start = Offset(x, 0f),
                                end = Offset(x + band, size.height),
                            ),
                            topLeft = Offset(x, 0f),
                            size = androidx.compose.ui.geometry.Size(band, size.height),
                        )
                    }
                }
                if (draft.isEmpty()) {
                    Text(
                        "Message…",
                        color = ChatMuted.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                BasicTextField(
                    value = ui.draft,
                    onValueChange = { ui.draft = it.take(2000) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = ChatText),
                    maxLines = 5,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { composerFocused = it.isFocused }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            val canSend = draft.trim().isNotEmpty()
            FluxSendButton(canSend = canSend) {
                val text = draft.trim()
                if (text.isNotEmpty()) {
                    ui.followLatest = true
                    EngineHolder.sendChatMessage(text, ui.replyTo)
                    ui.replyTo = null
                    ui.draft = ""
                }
            }
        }
    }

    if (showClearConfirm) {
        FluxDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear chat on this phone?") },
            text = {
                Text("This removes the messages shown here. Other members still have their copy.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    EngineHolder.clearChatHistory()
                    ui.followLatest = true
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            },
        )
    }

    viewerPhoto?.let { photo ->
        MediaViewerDialog(photo) { viewerPhoto = null }
    }
}

@Composable
private fun ChatHeader(status: NetworkStatus, onlineCount: Int, onClear: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val pulse by rememberInfiniteTransition(label = "chat-header").animateFloat(
        initialValue = .45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "chat-header-pulse",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(ChatPanel.copy(alpha = .96f), ChatPanelBright.copy(alpha = .84f)),
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = .42f),
                        Color.White.copy(alpha = .12f),
                        FluxViolet.copy(alpha = .28f),
                    )
                ),
                RoundedCornerShape(24.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = .32f * pulse), Color.Transparent),
                    ),
                    radius = size.minDimension / 2f,
                )
            }
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(accent, FluxViolet)))
                    .border(1.dp, Color.White.copy(alpha = .26f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Chat,
                    contentDescription = null,
                    tint = FluxInk,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                status.name.ifBlank { "Network chat" },
                color = ChatText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${status.members.size} members · $onlineCount online",
                color = ChatMuted,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FluxChip(if (status.online) "LIVE" else "OFFLINE", if (status.online) FluxMint else FluxMuted)
        IconButton(
            onClick = onClear,
            modifier = Modifier.padding(start = 2.dp).size(36.dp),
        ) {
            Icon(
                Icons.Default.DeleteSweep,
                contentDescription = "Clear chat on this phone",
                tint = ChatMuted,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/** Slow moving colour pools and light beams behind the message list. */
@Composable
private fun ChatAurora(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val phase by rememberInfiniteTransition(label = "chat-aurora").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing)),
        label = "chat-aurora-phase",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val ph = phase
        fun pool(cx: Float, cy: Float, radius: Float, color: Color) {
            drawCircle(
                brush = Brush.radialGradient(listOf(color, Color.Transparent), center = Offset(cx, cy), radius = radius),
                radius = radius,
                center = Offset(cx, cy),
            )
        }
        pool(w * (.18f + .16f * sin(ph * 6.2831f)), h * (.20f + .06f * cos(ph * 6.2831f)), w * .72f, accent.copy(alpha = .11f))
        pool(w * (.82f - .18f * sin(ph * 6.2831f)), h * (.58f + .08f * cos(ph * 5.1f)), w * .70f, FluxViolet.copy(alpha = .10f))
        pool(w * (.48f + .20f * cos(ph * 4.2f)), h * .86f, w * .62f, FluxRose.copy(alpha = .07f))
        repeat(5) { i ->
            val y = h * ((i + .5f) / 5f + .04f * sin(ph * 6.2831f + i * 1.3f))
            val x = w * (-.2f + ((ph + i * .23f) % 1f) * 1.4f)
            drawLine(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = .035f), Color.Transparent),
                    start = Offset(x, y),
                    end = Offset(x + w * .45f, y - h * .06f),
                ),
                start = Offset(x, y),
                end = Offset(x + w * .45f, y - h * .06f),
                strokeWidth = 1.2f,
            )
        }
    }
}

/** Wild, eye-catching send button: spinning light ring, glow and a burst on tap. */
@Composable
private fun FluxSendButton(canSend: Boolean, onSend: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val source = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val burst = remember { Animatable(1f) }
    val loop = rememberInfiniteTransition(label = "send-button")
    val spin by loop.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "send-spin",
    )
    val pulse by loop.animateFloat(
        initialValue = .35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1250, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "send-pulse",
    )
    val sheen by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing)),
        label = "send-sheen",
    )
    val active by animateFloatAsState(
        targetValue = if (canSend) 1f else 0f,
        animationSpec = tween(260),
        label = "send-active",
    )

    Box(Modifier.size(60.dp).padding(bottom = 1.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            if (active > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = .42f * active * pulse), FluxViolet.copy(alpha = .16f * active), Color.Transparent),
                        center = c,
                        radius = r,
                    ),
                    radius = r,
                    center = c,
                )
            }
            val b = burst.value
            if (b > 0f && b < 1f) {
                val e = 1f - (1f - b) * (1f - b)
                drawCircle(
                    color = accent.copy(alpha = .62f * (1f - b)),
                    radius = r * (.56f + .76f * e),
                    center = c,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f + 4.5f * (1f - b)),
                )
                drawCircle(
                    color = Color.White.copy(alpha = .55f * (1f - b)),
                    radius = r * (.42f + .44f * e),
                    center = c,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f + 2f * (1f - b)),
                )
            }
        }
        // Spinning gradient ring.
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = spin * active
                    alpha = .25f + .75f * active
                },
        ) {
            val r = size.minDimension / 2f
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, accent, FluxViolet, FluxRose, accent, Color.Transparent),
                    center = center,
                ),
                startAngle = 0f,
                sweepAngle = 305f,
                useCenter = false,
                topLeft = Offset(center.x - r * .90f, center.y - r * .90f),
                size = androidx.compose.ui.geometry.Size(r * 1.80f, r * 1.80f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 2.6.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                ),
            )
        }
        Box(
            Modifier
                .size(46.dp)
                .fluidPress(source, pressedScale = .84f)
                .clip(CircleShape)
                .background(
                    if (canSend) Brush.linearGradient(listOf(accent, FluxViolet, accent))
                    else Brush.linearGradient(listOf(ChatPanelBright, ChatPanel))
                )
                .border(
                    1.2.dp,
                    Color.White.copy(alpha = .18f + .24f * active),
                    CircleShape,
                )
                .clickable(
                    enabled = canSend,
                    interactionSource = source,
                    indication = null,
                ) {
                    onSend()
                    scope.launch {
                        burst.snapTo(0f)
                        burst.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Shine sweeping across the button.
            Canvas(Modifier.matchParentSize()) {
                if (active > 0.01f) {
                    val band = size.width * .55f
                    val x = -band + sheen * (size.width + band * 1.4f)
                    drawRect(
                        brush = Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = .34f * active), Color.Transparent),
                            start = Offset(x, 0f),
                            end = Offset(x + band, size.height),
                        ),
                        topLeft = Offset(x, 0f),
                        size = androidx.compose.ui.geometry.Size(band, size.height),
                    )
                }
            }
            val b = burst.value
            val fly = (b / 0.5f).coerceIn(0f, 1f)
            val back = ((b - 0.5f) / 0.5f).coerceIn(0f, 1f)
            Icon(
                Icons.Default.Send,
                contentDescription = "Send message",
                tint = if (canSend) FluxInk else ChatMuted,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        translationX = if (b < 0.5f) fly * 24.dp.toPx() else (1f - back) * -24.dp.toPx()
                        alpha = if (b >= 1f) 1f else if (b < 0.5f) 1f - fly else back
                        scaleX = 1f - .18f * abs(fly - back)
                        scaleY = 1f - .18f * abs(fly - back)
                        rotationZ = if (b < 0.5f) fly * 38f else -38f * (1f - back)
                    },
            )
        }
    }
}

@Composable
private fun TypingDots() {
    val accent = MaterialTheme.colorScheme.primary
    val phase by rememberInfiniteTransition(label = "typing-dots").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing)),
        label = "typing-phase",
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 7.dp)) {
        repeat(3) { i ->
            val p = ((phase + i * 0.19f) % 1f)
            val bounce = sin(p * PI.toFloat()).coerceAtLeast(0f)
            Box(
                Modifier
                    .padding(horizontal = 1.6.dp)
                    .size(7.dp)
                    .graphicsLayer {
                        translationY = -7.dp.toPx() * bounce
                        scaleX = .78f + .55f * bounce
                        scaleY = .78f + .55f * bounce
                        alpha = .35f + .65f * bounce
                    }
                    .clip(CircleShape)
                    .background(if (i == 1) FluxViolet else accent),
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
        Box(modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(
                item.text,
                color = ChatMuted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ChatPanel.copy(alpha = .82f))
                    .border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                textAlign = TextAlign.Center,
            )
        }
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
        topStart = if (showHeader) 22.dp else 9.dp,
        topEnd = if (showHeader) 22.dp else 9.dp,
        bottomStart = if (own) 22.dp else 6.dp,
        bottomEnd = if (own) 6.dp else 22.dp,
    )
    val bubbleBrush = if (own) {
        Brush.linearGradient(listOf(accent.copy(alpha = .38f), Color(0xFF3B2E72).copy(alpha = .68f)))
    } else {
        Brush.linearGradient(listOf(bubbleColor.copy(alpha = .94f), FluxPanelHi.copy(alpha = .90f)))
    }
    val bubbleEdge = if (own) {
        Brush.linearGradient(listOf(accent.copy(alpha = .72f), FluxViolet.copy(alpha = .52f)))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = .18f), Color.White.copy(alpha = .04f)))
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
    val avatar = remember(member?.profileAvatar) {
        member?.profileAvatar?.let {
            runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull()
        }
    }
    val density = LocalDensity.current
    val photoSize = remember(photo, density) {
        photo?.let { bmp ->
            val maxW = with(density) { 240.dp.toPx() }
            val maxH = with(density) { 310.dp.toPx() }
            val s = min(maxW / bmp.width, maxH / bmp.height)
            with(density) { (bmp.width * s).toDp() to (bmp.height * s).toDp() }
        }
    }

    // Swipe a message sideways to quote it in the reply bar.
    var dragX by remember(item.key) { mutableStateOf(0f) }
    var showMenu by remember(item.key) { mutableStateOf(false) }
    val menuScale by animateFloatAsState(
        targetValue = if (showMenu) 0.975f else 1f,
        animationSpec = spring(dampingRatio = .62f, stiffness = 620f),
        label = "bubble-menu-scale",
    )

    // Lively entrance: each new bubble springs in from its own side with a
    // little twist. It runs once per message key.
    var entered by remember(item.key) { mutableStateOf(false) }
    LaunchedEffect(item.key) { entered = true }
    val enterScale by animateFloatAsState(
        targetValue = if (entered) 1f else .70f,
        animationSpec = spring(dampingRatio = .48f, stiffness = 430f),
        label = "bubble-enter-scale",
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(200),
        label = "bubble-enter-alpha",
    )
    val enterX by animateFloatAsState(
        targetValue = if (entered) 0f else if (own) 44f else -44f,
        animationSpec = spring(dampingRatio = .56f, stiffness = 380f),
        label = "bubble-enter-x",
    )
    val enterY by animateFloatAsState(
        targetValue = if (entered) 0f else 30f,
        animationSpec = spring(dampingRatio = .54f, stiffness = 400f),
        label = "bubble-enter-y",
    )
    val enterRot by animateFloatAsState(
        targetValue = if (entered) 0f else if (own) 5f else -5f,
        animationSpec = spring(dampingRatio = .46f, stiffness = 360f),
        label = "bubble-enter-rot",
    )
    val context = LocalContext.current

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .pointerInput(item.key) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(dragX) > 88f) onReply()
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                ) { _, dragAmount ->
                    dragX = (dragX + dragAmount).coerceIn(-150f, 150f)
                }
            },
    ) {
        val maxBubbleWidth = if (own) maxWidth * 0.84f else maxWidth * 0.80f
        if (abs(dragX) > 26f) {
            Row(
                Modifier.align(if (own) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Reply,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = if (own) 0f else 180f
                        alpha = (abs(dragX) / 90f).coerceIn(.3f, 1f)
                    }.size(17.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "Reply",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragX.roundToInt(), 0) }
                .graphicsLayer {
                    alpha = enterAlpha
                    translationX = enterX
                    translationY = enterY
                    rotationZ = enterRot
                },
            horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom,
        ) {
            if (!own) {
                if (showHeader) {
                    val fallback = item.displayName.ifBlank { "?" }.firstOrNull()?.uppercase() ?: "?"
                    Box(
                        Modifier
                            .padding(end = 6.dp, bottom = 2.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(accent, FluxViolet)))
                            .border(1.dp, Color.White.copy(alpha = .24f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatar != null) {
                            Image(
                                avatar,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        } else {
                            Text(
                                fallback,
                                color = FluxInk,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.width(36.dp))
                }
            }
            // FLUX bubble: gradient glass with a lit edge, wraps its content.
            Surface(
                color = Color.Transparent,
                shape = bubbleShape,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .widthIn(max = maxBubbleWidth)
                    .graphicsLayer {
                        val s = menuScale * enterScale
                        scaleX = s
                        scaleY = s
                    }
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
                            horizontal = if (isMedia) 4.dp else 12.dp,
                            vertical = if (isMedia) 4.dp else if (showHeader) 7.dp else 5.dp,
                        ),
                    ) {
                        if (showHeader) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(
                                    start = if (isMedia) 5.dp else 0.dp,
                                    end = if (isMedia) 5.dp else 0.dp,
                                    top = if (isMedia) 3.dp else 0.dp,
                                    bottom = if (isMedia) 3.dp else 1.dp,
                                ),
                            ) {
                                Text(
                                    if (own) ownName else item.displayName.ifBlank { "Member" },
                                    color = senderColor,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isHost) {
                                    Text(
                                        "Host",
                                        color = Color(0xFF63F5B0),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(start = 6.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                                    )
                                }
                            }
                        }
                        if (item.replySender != null && item.replyText != null) {
                            Row(
                                Modifier
                                    .padding(
                                        start = if (isMedia) 5.dp else 0.dp,
                                        end = if (isMedia) 5.dp else 0.dp,
                                        top = 4.dp,
                                        bottom = 3.dp,
                                    )
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color.Black.copy(alpha = 0.26f))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(width = 2.5.dp, height = 28.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(accent.copy(alpha = .85f)),
                                )
                                Column(Modifier.padding(start = 7.dp)) {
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
                                        color = ChatText.copy(alpha = 0.88f),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (isMedia) {
                            if (photo != null && photoSize != null) {
                                val (mediaW, mediaH) = photoSize
                                Box(
                                    Modifier
                                        .padding(top = 2.dp)
                                        .size(mediaW, mediaH)
                                        .clip(RoundedCornerShape(12.dp)),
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
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.50f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            } else {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        "Photo unavailable",
                                        color = ChatMuted,
                                        style = MaterialTheme.typography.bodyLarge,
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
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 21.sp),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.size(width = 9.dp, height = 1.dp))
                                Text(
                                    time,
                                    color = ChatMuted.copy(alpha = 0.80f),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                    modifier = Modifier.padding(bottom = 1.5.dp),
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.width(196.dp),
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
                translationX = (1f - alpha) * 34f
                scaleX = 0.90f + 0.10f * alpha
                scaleY = 0.90f + 0.10f * alpha
            }
            .clip(RoundedCornerShape(12.dp))
            .fluidPress(source, pressedScale = 0.93f)
            .clickable(source, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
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

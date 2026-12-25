package io.github.steeb_k.nullgate.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------
// FLUX design language (GVAN 1.9.3)
//
// A single source of truth for the next-generation interface: deep-space
// surfaces, aurora light, gradient glass, a floating dock and spring-driven
// motion. Every screen composes these pieces so the whole app feels like one
// continuous surface instead of separate pages.
// ---------------------------------------------------------------------------

val FluxInk = Color(0xFF04060E)
val FluxInkRaised = Color(0xFF080D1C)
val FluxPanel = Color(0xFF0D1528)
val FluxPanelHi = Color(0xFF15203A)
val FluxText = Color(0xFFF2F5FF)
val FluxMuted = Color(0xFF93A1C4)
val FluxLine = Color(0xFF2A3654)
val FluxMint = Color(0xFF5FF2B8)
val FluxViolet = Color(0xFFA78BFA)
val FluxRose = Color(0xFFFF7AA8)
val FluxAmber = Color(0xFFFFC861)

/** Decode a base64 avatar/background once and cache it for this composition. */
fun decodeAvatar(encoded: String): ImageBitmap? = runCatching {
    android.util.Base64.decode(encoded, android.util.Base64.DEFAULT).let {
        android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap()
    }
}.getOrNull()

// ---------------------------------------------------------------------------
// Ambient background
// ---------------------------------------------------------------------------

/**
 * Animated aurora backdrop: three drifting colour fields, a fine technical
 * grid, twinkling dust and a vignette. Everything is read in the draw phase,
 * so the app content is never recomposed for the animation.
 */
@Composable
fun FluxBackdrop(
    backgroundBase64: String?,
    backgroundVideoUri: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "flux-aurora")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)),
        label = "flux-drift",
    )
    val swirl by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(17000, easing = LinearEasing)),
        label = "flux-swirl",
    )
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(13000, easing = LinearEasing)),
        label = "flux-sweep",
    )
    val breathe by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "flux-breathe",
    )
    val dust = remember {
        val rnd = java.util.Random(19)
        List(48) { Offset(rnd.nextFloat(), rnd.nextFloat()) to (0.10f + rnd.nextFloat() * 0.45f) }
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val d = drift
            val s = swirl
            val lum = .15f + .11f * breathe
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF02040A), FluxInk, Color(0xFF081022), Color(0xFF04060E)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                )
            )

            fun blob(cx: Float, cy: Float, radius: Float, color: Color) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, Color.Transparent),
                        center = Offset(cx, cy),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(cx, cy),
                )
            }
            blob(w * (0.16f + 0.32f * d), h * (0.10f + 0.04f * breathe), w * 0.92f, accent.copy(alpha = .18f))
            blob(w * (0.98f - 0.38f * d), h * (0.40f + 0.12f * d), w * 0.82f, FluxViolet.copy(alpha = .16f))
            blob(w * (0.40f + 0.22f * (1f - d)), h * 1.04f, w * 1.0f, FluxRose.copy(alpha = .12f))
            // A slow lantern of light crossing the darkness.
            blob(w * (sweep * 1.2f - .1f), h * (0.22f + .08f * sin(s * 6.2831f)), w * .50f, Color.White.copy(alpha = .035f))

            // Liquid light ribbons weaving through the backdrop.
            fun ribbon(baseY: Float, amp: Float, freq: Float, offset: Float, phase: Float, colorA: Color, colorB: Color, width: Float) {
                val path = Path()
                val steps = 28
                var i = 0
                while (i <= steps) {
                    val t = i / steps.toFloat()
                    val x = w * t
                    val y = h * (baseY + sin(t * freq + phase * 6.2831f) * amp + sin(t * freq * 2.3f + offset) * amp * .35f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    i++
                }
                drawPath(
                    path,
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            colorA.copy(alpha = lum),
                            colorB.copy(alpha = lum * .85f),
                            Color.Transparent,
                        )
                    ),
                    style = Stroke(width = width, cap = StrokeCap.Round),
                )
            }
            ribbon(.30f, .065f, 6.8f, 1.1f, s, accent, FluxViolet, 1.4.dp.toPx())
            ribbon(.43f, .050f, 8.5f, 2.4f, s + .37f, FluxViolet, FluxRose, 1.0.dp.toPx())
            ribbon(.69f, .080f, 5.6f, .7f, 1f - s, accent, FluxMint, 1.1.dp.toPx())

            // technical grid
            val gridStep = 58.dp.toPx()
            var gx = (w % gridStep) / 2f
            while (gx < w) {
                drawLine(Color.White.copy(alpha = .018f), Offset(gx, 0f), Offset(gx, h), 1f)
                gx += gridStep
            }
            var gy = (h * .04f * d) % gridStep
            while (gy < h) {
                drawLine(Color.White.copy(alpha = .018f), Offset(0f, gy), Offset(w, gy), 1f)
                gy += gridStep
            }

            // drifting dust with gentle parallax
            dust.forEachIndexed { i, pair ->
                val p = pair.first
                val a = pair.second
                val twinkle = 0.45f + 0.55f * sin(breathe * 6.2831f + i * 1.7f)
                val x = p.x * w + sin(drift * 6.2831f + i * 2.1f) * 12f
                val y = p.y * h + cos(drift * 4.1f + i * 1.3f) * 9f
                drawCircle(
                    color = Color.White.copy(alpha = a * 0.45f * twinkle * (.65f + .35f * breathe)),
                    radius = if (i % 11 == 0) 2.0f else 1.0f,
                    center = Offset(x, y),
                )
            }

            drawRect(
                Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = .48f)),
                    center = Offset(w / 2f, h * .40f),
                    radius = h * .95f,
                )
            )
        }

        if (backgroundVideoUri != null) {
            VideoBackdrop(backgroundVideoUri, Modifier.fillMaxSize(), alpha = .38f)
        } else {
            backgroundBase64?.let { encoded ->
                decodeAvatar(encoded)?.let { bitmap ->
                    Image(
                        bitmap,
                        contentDescription = "App background",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alpha = .16f,
                    )
                }
            }
        }
        content()
    }
}

// ---------------------------------------------------------------------------
// Glass surface
// ---------------------------------------------------------------------------

/**
 * The core FLUX surface: gradient glass, a lit top edge and an optional accent
 * glow. It rises into place on first composition and springs under the finger
 * when clickable.
 */
@Composable
fun FluxSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    glow: Color = Color.Transparent,
    corner: Dp = 28.dp,
    padding: Dp = 18.dp,
    index: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(corner)
    val edgeGlow = if (glow.alpha > 0f) glow.copy(alpha = .42f) else Color.White.copy(alpha = .08f)
    val hasGlow = glow.alpha > 0f
    FluidAppear(modifier = modifier, index = index) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (hasGlow) Modifier.drawBehind {
                        // Soft halo lifts glowing cards off the backdrop.
                        val spread = 7.dp.toPx()
                        drawRoundRect(
                            color = glow.copy(alpha = .13f),
                            topLeft = Offset(-spread, -spread),
                            size = Size(size.width + spread * 2, size.height + spread * 2),
                            cornerRadius = CornerRadius((corner + 7.dp).toPx()),
                        )
                    } else Modifier
                )
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(FluxPanel.copy(alpha = .90f), FluxPanelHi.copy(alpha = .74f)),
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = .18f),
                            edgeGlow,
                            Color.White.copy(alpha = .05f),
                        ),
                    ),
                    shape = shape,
                )
                .then(
                    if (onClick != null) {
                        Modifier.fluidPress(source).clickable(source, indication = null, onClick = onClick)
                    } else Modifier
                ),
        ) {
            if (hasGlow) {
                // A light sheen drifts across the hero cards every few seconds.
                val sheenTransition = rememberInfiniteTransition(label = "flux-sheen")
                val sheen by sheenTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(4600, easing = FastOutSlowInEasing)),
                    label = "flux-sheen-x",
                )
                Canvas(Modifier.matchParentSize().clip(shape)) {
                    val band = size.width * .32f
                    val x = -band + sheen * (size.width + band * 1.5f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = .065f), Color.Transparent),
                            start = Offset(x, 0f),
                            end = Offset(x + band, size.height * .7f),
                        ),
                        topLeft = Offset(x, 0f),
                        size = Size(band, size.height),
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = .32f), Color.Transparent),
                        )
                    ),
            )
            Column(Modifier.padding(padding), content = content)
        }
    }
}

@Composable
fun FluxSectionTitle(text: String, hint: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 4.dp, height = 18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.primary, FluxViolet),
                    )
                ),
        )
        Text(
            text,
            color = FluxText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 10.dp).weight(1f),
        )
        if (hint != null) {
            Text(
                hint,
                color = FluxMuted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun FluxChip(
    text: String,
    tint: Color = FluxMuted,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = .12f))
            .border(1.dp, tint.copy(alpha = .26f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            color = tint,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------
// Navigation
// ---------------------------------------------------------------------------

data class FluxNavItem(val label: String, val icon: ImageVector)

/** Floating glass dock with a sliding accent pill and spring icon lift. */
@Composable
fun FluxDock(
    items: List<FluxNavItem>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val bob = rememberInfiniteTransition(label = "dock-bob")
    val bobPhase by bob.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dock-bob-phase",
    )
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        val itemWidth = maxWidth / items.size
        val indicatorX by animateDpAsState(
            targetValue = itemWidth * selected,
            animationSpec = spring(dampingRatio = .58f, stiffness = 300f),
            label = "dock-slide",
        )
        val dockShape = RoundedCornerShape(34.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationY = -bobPhase * 3f }
                .drawBehind {
                    val spread = 6.dp.toPx()
                    drawRoundRect(
                        color = accent.copy(alpha = .12f),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2, size.height + spread * 2),
                        cornerRadius = CornerRadius((34.dp).toPx() + spread),
                    )
                }
                .height(74.dp)
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        listOf(FluxPanelHi.copy(alpha = .97f), FluxPanel.copy(alpha = .99f)),
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = .22f),
                            accent.copy(alpha = .32f),
                            Color.White.copy(alpha = .05f),
                        ),
                    ),
                    dockShape,
                ),
        ) {
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .padding(horizontal = 7.dp, vertical = 8.dp)
                    .width(itemWidth - 14.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val s = 1f + .025f * bobPhase
                        scaleX = s
                        scaleY = s
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = .34f), FluxViolet.copy(alpha = .24f)),
                        )
                    )
                    .border(1.dp, accent.copy(alpha = .44f), RoundedCornerShape(26.dp)),
            )
            Row(Modifier.fillMaxSize()) {
                items.forEachIndexed { index, item ->
                    val active = index == selected
                    val lift by animateFloatAsState(
                        targetValue = if (active) 1.12f else 1f,
                        animationSpec = spring(dampingRatio = .48f, stiffness = 620f),
                        label = "dock-icon-$index",
                    )
                    val tint by animateColorAsState(
                        targetValue = if (active) accent else FluxMuted,
                        animationSpec = tween(240),
                        label = "dock-tint-$index",
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    scaleX = lift
                                    scaleY = lift
                                    translationY = if (active) -2.5f * bobPhase else 0f
                                    rotationZ = if (active) sin(bobPhase * 6.2831f) * 3.5f else 0f
                                },
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            item.label,
                            color = tint,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = .2.sp),
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Tablet side rail built from the same vocabulary as the dock. */
@Composable
fun FluxRail(
    items: List<FluxNavItem>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .width(92.dp)
            .fillMaxHeight()
            .padding(start = 12.dp, top = 8.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(FluxPanelHi.copy(alpha = .95f), FluxPanel.copy(alpha = .98f))))
            .border(1.dp, Color.White.copy(alpha = .12f), RoundedCornerShape(28.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { index, item ->
            val active = index == selected
            val tint by animateColorAsState(if (active) accent else FluxMuted, tween(240), label = "rail-tint-$index")
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active) accent.copy(alpha = .16f) else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(item.icon, contentDescription = item.label, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(3.dp))
                Text(
                    item.label,
                    color = tint,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------

@Composable
fun FluxTopBar(
    profile: io.github.steeb_k.nullgate.engine.LocalProfile,
    online: Boolean,
    onProfile: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val statusTint by animateColorAsState(
        targetValue = if (online) FluxMint else FluxMuted,
        animationSpec = tween(420),
        label = "top-status",
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(accent, FluxViolet)))
                .border(1.dp, Color.White.copy(alpha = .28f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "G",
                color = FluxInk,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                "GVAN",
                color = FluxText,
                style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 3.sp),
                fontWeight = FontWeight.Bold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FluxPulseDot(online)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (online) "Connected" else "Offline",
                    color = statusTint,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = .5.sp),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        FluxAvatar(
            bitmap = profile.avatarBase64?.let { decodeAvatar(it) },
            size = 44.dp,
            label = profile.displayName,
            online = online,
            pulse = online,
            onClick = onProfile,
        )
    }
}

@Composable
fun FluxPulseDot(online: Boolean, size: Dp = 7.dp) {
    val wave: State<Float>? = if (online) {
        val transition = rememberInfiniteTransition(label = "pulse-dot")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
            label = "pulse-dot-wave",
        )
    } else null
    val color = if (online) FluxMint else FluxMuted
    Box(Modifier.size(size * 2.4f), contentAlignment = Alignment.Center) {
        if (wave != null) {
            Box(
                Modifier
                    .size(size * 2.2f)
                    .graphicsLayer {
                        val w = wave.value
                        val s = .42f + w * .58f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - w).coerceIn(0f, 1f)
                    }
                    .clip(CircleShape)
                    .background(color.copy(alpha = .24f)),
            )
        }
        Box(Modifier.size(size).clip(CircleShape).background(color))
    }
}

// ---------------------------------------------------------------------------
// Hero orb and power control
// ---------------------------------------------------------------------------

/**
 * The network core: counter-rotating light arcs around a breathing plasma
 * centre. Online turns the whole thing electric; standby leaves it cold.
 */
@Composable
fun FluxOrb(online: Boolean, modifier: Modifier = Modifier, size: Dp = 140.dp) {
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "flux-orb")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing)),
        label = "orb-spin",
    )
    val counter by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(22000, easing = LinearEasing)),
        label = "orb-counter",
    )
    val breathe by transition.animateFloat(
        initialValue = .94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb-breathe",
    )
    val core = if (online) accent else FluxMuted
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val c = center
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(core.copy(alpha = if (online) .30f else .12f), core.copy(alpha = .05f), Color.Transparent),
                    center = c,
                    radius = r,
                ),
                radius = r,
                center = c,
            )
            rotate(spin, c) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, core.copy(alpha = .85f), Color.Transparent),
                        center = c,
                    ),
                    startAngle = 0f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * .88f, c.y - r * .88f),
                    size = Size(r * 1.76f, r * 1.76f),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            rotate(counter, c) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, FluxViolet.copy(alpha = .8f), Color.Transparent),
                        center = c,
                    ),
                    startAngle = 60f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * .68f, c.y - r * .68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            repeat(36) { i ->
                val angle = Math.toRadians((i * 10.0 + counter * .25f))
                val inner = r * .95f
                val outer = if (i % 3 == 0) r * .99f else r * .975f
                drawLine(
                    color = Color.White.copy(alpha = if (online) .22f else .08f),
                    start = Offset(c.x + cos(angle).toFloat() * inner, c.y + sin(angle).toFloat() * inner),
                    end = Offset(c.x + cos(angle).toFloat() * outer, c.y + sin(angle).toFloat() * outer),
                    strokeWidth = 1.2f,
                )
            }
            if (online) {
                // Two satellites ride the light arcs and leave a soft trail.
                listOf(spin to 122f, counter to -58f).forEach { (angleDeg, offset) ->
                    val a = Math.toRadians((angleDeg + offset).toDouble())
                    val orbit = r * .78f
                    val sat = Offset(c.x + cos(a).toFloat() * orbit, c.y + sin(a).toFloat() * orbit)
                    drawCircle(color = core.copy(alpha = .22f), radius = 9.dp.toPx(), center = sat)
                    drawCircle(color = Color.White.copy(alpha = .95f), radius = 2.2.dp.toPx(), center = sat)
                }
                // Breathing halo that expands as the core inhales.
                val halo = r * (.62f + .12f * breathe)
                drawCircle(
                    color = core.copy(alpha = .10f + .08f * (1f - breathe)),
                    radius = halo,
                    center = c,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }
        }
        Box(
            Modifier
                .size(size * .46f)
                .graphicsLayer { scaleX = breathe; scaleY = breathe }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = if (online) .95f else .35f), core, core.copy(alpha = .45f)),
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Bolt,
                contentDescription = null,
                tint = FluxInk.copy(alpha = if (online) .92f else .55f),
                modifier = Modifier.size(size * .21f),
            )
        }
    }
}

@Composable
fun FluxToggle(online: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val track by animateColorAsState(
        targetValue = if (online) accent.copy(alpha = .26f) else Color.White.copy(alpha = .06f),
        animationSpec = tween(400),
        label = "flux-track",
    )
    val knob by animateColorAsState(
        targetValue = if (online) accent else FluxMuted,
        animationSpec = tween(400),
        label = "flux-knob",
    )
    val shift by animateDpAsState(
        targetValue = if (online) 29.dp else 3.dp,
        animationSpec = spring(dampingRatio = .62f, stiffness = 520f),
        label = "flux-shift",
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onChange(!online) }
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Connection",
                color = FluxText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (online) "Broadcasting securely" else "Paused on this device",
                color = if (online) FluxMint else FluxMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Box(
            Modifier
                .size(56.dp, 32.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(track)
                .border(1.dp, knob.copy(alpha = .40f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset(x = shift)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(knob),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Avatar, tiles, dialogs
// ---------------------------------------------------------------------------

@Composable
fun FluxAvatar(
    bitmap: ImageBitmap?,
    size: Dp,
    label: String,
    online: Boolean? = null,
    pulse: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val source = remember { MutableInteractionSource() }
    // Only avatars that actually pulse carry an infinite animation; the many
    // static avatars in lists cost nothing per frame.
    val breath: State<Float>? = if (pulse) {
        val transition = rememberInfiniteTransition(label = "avatar-breath")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.035f,
            animationSpec = infiniteRepeatable(tween(1700), RepeatMode.Reverse),
            label = "avatar-breath-scale",
        )
    } else null
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                val s = breath?.value ?: 1f
                scaleX = s
                scaleY = s
            }
            .then(
                if (onClick != null) {
                    Modifier.fluidPress(source).clickable(source, indication = null, onClick = onClick)
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Brush.sweepGradient(listOf(accent, FluxViolet, FluxRose, accent))),
        )
        Box(
            Modifier
                .fillMaxSize()
                .padding(2.dp)
                .clip(CircleShape)
                .background(FluxInk),
        )
        Box(
            Modifier
                .fillMaxSize()
                .padding(3.5.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent.copy(alpha = .55f), FluxViolet.copy(alpha = .55f)))),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(
                    label.firstOrNull()?.uppercase() ?: "?",
                    color = FluxInk,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                )
            }
        }
        if (online != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * .26f)
                    .clip(CircleShape)
                    .background(if (online) FluxMint else FluxMuted)
                    .border(2.dp, FluxInk, CircleShape),
            )
        }
    }
}

@Composable
fun FluxActionTile(
    title: String,
    detail: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
) {
    val source = remember { MutableInteractionSource() }
    FluidAppear(modifier = modifier, index = index) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 108.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(FluxPanel.copy(alpha = .92f), tint.copy(alpha = .10f)),
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color.White.copy(alpha = .15f), tint.copy(alpha = .32f))),
                    RoundedCornerShape(24.dp),
                )
                .fluidPress(source)
                .clickable(source, indication = null, onClick = onClick)
                .padding(14.dp),
        ) {
            Column {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(tint.copy(alpha = .16f))
                        .border(1.dp, tint.copy(alpha = .34f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(10.dp))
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
        }
    }
}

/** Rounded gradient action with a slow moving shine and springy press. */
@Composable
fun FluxPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val source = remember { MutableInteractionSource() }
    val shift = rememberInfiniteTransition(label = "flux-button")
    val sweep by shift.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing)),
        label = "flux-button-sweep",
    )
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .heightIn(min = 52.dp)
            .graphicsLayer { alpha = if (enabled) 1f else .45f }
            .fluidPress(source, pressedScale = .95f)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(tint, FluxViolet, tint)))
            .border(1.dp, Color.White.copy(alpha = .24f), shape)
            .clickable(enabled = enabled, interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val band = size.width * .34f
            val x = -band + sweep * (size.width + band * 1.4f)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = .30f), Color.Transparent),
                    start = Offset(x, 0f),
                    end = Offset(x + band, size.height),
                ),
                topLeft = Offset(x, 0f),
                size = Size(band, size.height),
            )
        }
        Text(
            text,
            color = FluxInk,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
        )
    }
}

/** Glass outlined action that dips and tilts with the same spring as cards. */
@Composable
fun FluxOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .heightIn(min = 52.dp)
            .graphicsLayer { alpha = if (enabled) 1f else .45f }
            .fluidPress(source, pressedScale = .95f)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(FluxPanelHi.copy(alpha = .88f), FluxPanel.copy(alpha = .94f)),
                )
            )
            .border(
                1.5.dp,
                Brush.linearGradient(
                    listOf(
                        tint.copy(alpha = .78f),
                        FluxViolet.copy(alpha = .55f),
                        tint.copy(alpha = .28f),
                    )
                ),
                shape,
            )
            .clickable(enabled = enabled, interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = FluxText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
        )
    }
}

/**
 * Dialog replacement for AlertDialog with the FLUX surface: springs and tilts
 * in, gradient glass, and one scrollable body (the content itself must not
 * add another vertical scroll).
 */
@Composable
fun FluxDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else .78f,
        animationSpec = spring(dampingRatio = .60f, stiffness = 340f),
        label = "flux-dialog-scale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(180),
        label = "flux-dialog-alpha",
    )
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        rotationZ = (1f - scale) * -26f
                        translationY = (1f - scale) * 44f
                        this.alpha = alpha
                    }
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(34.dp))
                    .background(Brush.verticalGradient(listOf(FluxPanelHi, FluxPanel)))
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = .48f),
                                Color.White.copy(alpha = .16f),
                                Color.Transparent,
                            ),
                        ),
                        RoundedCornerShape(34.dp),
                    )
                    .padding(24.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = .22f)),
                )
                Spacer(Modifier.height(14.dp))
                CompositionLocalProvider(LocalContentColor provides FluxText) {
                    title()
                }
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    CompositionLocalProvider(LocalContentColor provides FluxMuted) {
                        text()
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke()
                    Spacer(Modifier.width(6.dp))
                    confirmButton()
                }
            }
        }
    }
}

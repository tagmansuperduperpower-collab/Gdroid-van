package io.github.steeb_k.nullgate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val IntroNight = Color(0xFF04060D)
private val IntroText = Color(0xFFF5F5FF)
private val IntroViolet = Color(0xFFB99AFF)
private val IntroRose = Color(0xFFFF7AA8)
private val IntroMuted = Color(0xFF9FB0DA)

private fun seg(t: Float, start: Float, end: Float): Float =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

private fun easeOut(p: Float): Float {
    val q = 1f - p
    return 1f - q * q * q
}

private fun smooth(p: Float): Float = p * p * (3f - 2f * p)

private fun easeOutBack(p: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = p - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

/**
 * GVAN startup intro (4.2 s, tap anywhere to skip). One master clock drives
 * an energetic, overlapping sequence:
 *  1. warp-speed streaks, rotating light arcs and a pulsing core explode out;
 *  2. the GVAN mark whips in with a barrel flip, pops past full size and shakes
 *     while triple shockwaves, lightning bolts and glitch bars fire;
 *  3. the mark rolls away as a light beam slices across;
 *  4. the creators' credit lands letter by letter over a growing glow bar,
 *     with orbiting sparks and a diagonal shimmer;
 *  5. the whole scene zooms and flashes out.
 */
@Composable
fun GvanIntro(onFinished: () -> Unit) {
    val clock = remember { Animatable(0f) }
    val blocker = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    var finished by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary

    fun finish() {
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        clock.animateTo(1f, tween(durationMillis = 4200, easing = LinearEasing))
        finish()
    }

    if (finished) return
    val p = clock.value

    val appear = easeOut(seg(p, 0f, 0.18f))
    val markPop = easeOutBack(seg(p, 0.02f, 0.25f))
    val shock = seg(p, 0.17f, 0.45f)
    val shock2 = seg(p, 0.21f, 0.52f)
    val shock3 = seg(p, 0.25f, 0.60f)
    val slide = smooth(seg(p, 0.27f, 0.47f))
    val roll = smooth(seg(p, 0.43f, 0.58f))
    val logoGone = smooth(seg(p, 0.44f, 0.56f))
    val creditAny = easeOut(seg(p, 0.47f, 0.64f))
    val sub = smooth(seg(p, 0.62f, 0.75f))
    val orbit = seg(p, 0.22f, 0.96f)
    val exit = smooth(seg(p, 0.86f, 1f))
    val flash = seg(p, 0.82f, 0.96f)
    val impact = sin(seg(p, 0.16f, 0.31f) * PI.toFloat()).coerceAtLeast(0f)
    val glitchEnv = seg(p, 0.11f, 0.17f) * (1f - seg(p, 0.37f, 0.47f))

    // Harder camera shake right after impact: jitter plus a slight roll.
    val shakeEnv = if (p >= 0.16f) (1f - seg(p, 0.16f, 0.43f)) else 0f
    val shakeX = sin(p * 310f) * shakeEnv
    val shakeY = cos(p * 357f) * shakeEnv
    val shakeRoll = sin(p * 271f) * shakeEnv
    val glitchX = sin(p * 220f) * glitchEnv

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(IntroNight)
            .clickable(interactionSource = blocker, indication = null) {
                scope.launch { clock.snapTo(1f) }
                finish()
            },
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = 1f + exit * 0.30f
                    scaleX = s
                    scaleY = s
                    rotationZ = exit * 3.5f + shakeRoll * 1.8f
                    translationX = (shakeX * widthPx * 0.024f) + glitchX * 8f
                    translationY = shakeY * widthPx * 0.020f
                    alpha = 1f - exit
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h * 0.44f
                val center = Offset(cx, cy)

                // Pulsing colour pools behind everything.
                drawCircle(
                    color = accent.copy(alpha = 0.14f + 0.05f * sin(p * 22f)),
                    radius = w * (0.58f + 0.06f * sin(p * 12f)),
                    center = Offset(w * (0.28f + 0.12f * sin(p * 5f)), h * 0.25f),
                )
                drawCircle(
                    color = IntroViolet.copy(alpha = 0.13f + 0.04f * sin(p * 18f)),
                    radius = w * 0.64f,
                    center = Offset(w * (0.75f - 0.10f * sin(p * 5f)), h * 0.67f),
                )
                drawCircle(
                    color = IntroRose.copy(alpha = 0.07f + 0.03f * cos(p * 16f)),
                    radius = w * 0.42f,
                    center = Offset(w * (0.50f + 0.20f * cos(p * 7f)), h * 0.44f),
                )

                // Rotating light rays from the core.
                val rays = 14
                for (i in 0 until rays) {
                    val a = (i / rays.toFloat()) * 6.2831f + p * 8.5f
                    val reach = w * (0.45f + 0.35f * (i % 3) / 2f)
                    val fade = (0.045f + 0.035f * sin(p * 26f + i * 1.7f)).coerceAtLeast(0f)
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(
                                if (i % 2 == 0) accent.copy(alpha = fade) else IntroViolet.copy(alpha = fade),
                                Color.Transparent,
                            ),
                            start = center,
                            end = Offset(cx + cos(a) * reach, cy + sin(a) * reach),
                        ),
                        start = center,
                        end = Offset(cx + cos(a) * reach, cy + sin(a) * reach),
                        strokeWidth = 2f + (i % 3),
                        cap = StrokeCap.Round,
                    )
                }

                // Warp-speed starfield: streaks accelerate outward from the core.
                val warp = easeOut(seg(p, 0f, 0.46f)) * 0.78f + seg(p, 0f, 1f) * 0.22f
                val maxR = w * 0.98f
                for (i in 0 until 92) {
                    val angle = i * 2.39996f
                    val seed = ((i * 37) % 100) / 100f
                    val speed = 0.50f + (i % 5) * 0.15f
                    val q = ((seed + warp * speed) % 1f)
                    val r0 = q * q * maxR
                    val r1 = r0 + (0.018f + q * 0.14f) * maxR
                    val dx = cos(angle)
                    val dy = sin(angle)
                    drawLine(
                        color = when {
                            i % 5 == 0 -> IntroViolet
                            i % 7 == 0 -> IntroRose
                            else -> accent
                        },
                        start = Offset(cx + dx * r0, cy + dy * r0),
                        end = Offset(cx + dx * r1, cy + dy * r1),
                        strokeWidth = 1.2f + q * 4.0f,
                        cap = StrokeCap.Round,
                        alpha = (q * 0.82f).coerceIn(0f, 1f),
                    )
                    // Bright comet head on every fourth streak.
                    if (i % 4 == 0 && q > 0.12f) {
                        val head = Offset(cx + dx * r0, cy + dy * r0)
                        drawCircle(color = accent.copy(alpha = (1f - q) * 0.55f), radius = 5.5f, center = head)
                        drawCircle(color = Color.White.copy(alpha = (1f - q) * 0.85f), radius = 1.8f, center = head)
                    }
                }

                // Core glow under the mark.
                val core = appear * (1f - logoGone)
                drawCircle(
                    color = accent.copy(alpha = 0.18f * core),
                    radius = w * (0.28f + 0.07f * sin(p * 26f)),
                    center = center,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.07f * core),
                    radius = w * (0.11f + 0.035f * sin(p * 34f)),
                    center = center,
                )

                // Three counter-rotating light arcs around the core.
                val arcAlpha = (core * 0.9f).coerceIn(0f, 1f)
                if (arcAlpha > 0.01f) {
                    val box = w * 0.48f
                    val topLeft = Offset(cx - box / 2f, cy - box / 2f)
                    val arcSize = Size(box, box)
                    drawArc(
                        color = accent.copy(alpha = arcAlpha),
                        startAngle = p * 1080f,
                        sweepAngle = 125f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 7f, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = IntroViolet.copy(alpha = arcAlpha * 0.92f),
                        startAngle = -p * 760f + 180f,
                        sweepAngle = 95f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round),
                    )
                    val innerBox = w * 0.34f
                    drawArc(
                        color = IntroRose.copy(alpha = arcAlpha * 0.8f),
                        startAngle = p * 520f + 40f,
                        sweepAngle = 210f,
                        useCenter = false,
                        topLeft = Offset(cx - innerBox / 2f, cy - innerBox / 2f),
                        size = Size(innerBox, innerBox),
                        style = Stroke(width = 2.5f, cap = StrokeCap.Round),
                    )
                }

                // Thin expanding rings while the mark arrives.
                for (i in 0 until 4) {
                    val rp = seg(p, 0.02f + i * 0.035f, 0.28f + i * 0.05f)
                    if (rp > 0f && rp < 1f) {
                        drawCircle(
                            color = if (i % 2 == 0) accent.copy(alpha = 0.36f * (1f - rp))
                            else IntroViolet.copy(alpha = 0.30f * (1f - rp)),
                            radius = w * (0.05f + easeOut(rp) * (0.24f + i * 0.075f)),
                            center = center,
                            style = Stroke(width = 3.5f + 4f * (1f - rp)),
                        )
                    }
                }

                // Lightning bolts firing outward during the impact window.
                if (shock > 0.04f && shock < 0.78f) {
                    val boltAlpha = sin(shock * PI.toFloat()).coerceAtLeast(0f)
                    for (b in 0 until 6) {
                        val baseAngle = b * 1.047f + p * 3.2f
                        val path = Path()
                        val steps = 7
                        for (step in 0..steps) {
                            val t = step / steps.toFloat()
                            val jag = if (step == 0 || step == steps) 0f else sin(step * 2.7f + p * 88f + b) * 0.11f
                            val a = baseAngle + jag
                            val r = w * (0.08f + easeOut(shock) * 0.58f) * t
                            val x = cx + cos(a) * r
                            val y = cy + sin(a) * r
                            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path,
                            color = if (b % 2 == 0) accent.copy(alpha = 0.85f * boltAlpha)
                            else Color.White.copy(alpha = 0.65f * boltAlpha),
                            style = Stroke(width = 2.4f + 2f * boltAlpha, cap = StrokeCap.Round),
                        )
                    }
                }

                // Triple shockwave on impact.
                fun ring(progress: Float, color: Color, base: Float, travel: Float, width: Float) {
                    if (progress > 0f && progress < 1f) {
                        drawCircle(
                            color = color.copy(alpha = 0.78f * (1f - progress)),
                            radius = w * base + easeOut(progress) * w * travel,
                            center = center,
                            style = Stroke(width = width + 12f * (1f - progress), cap = StrokeCap.Round),
                        )
                    }
                }
                ring(shock, accent, 0.09f, 0.86f, 7f)
                ring(shock2, Color.White, 0.06f, 0.58f, 4f)
                ring(shock2, IntroViolet, 0.12f, 0.72f, 5f)
                ring(shock3, IntroRose, 0.08f, 0.48f, 3f)

                // Spark particles thrown out with the shockwave.
                if (shock > 0f && shock < 1f) {
                    for (i in 0 until 34) {
                        val a = i * 0.923f + p * 1.2f
                        val reach = w * (0.10f + easeOut(shock) * (0.30f + (i % 7) * 0.075f))
                        val px = cx + cos(a) * reach
                        val py = cy + sin(a) * reach
                        val fade = (1f - shock).coerceIn(0f, 1f)
                        drawCircle(
                            color = if (i % 3 == 0) Color.White.copy(alpha = 0.65f * fade)
                            else accent.copy(alpha = 0.55f * fade),
                            radius = 1.6f + (i % 4) * 0.8f,
                            center = Offset(px, py),
                        )
                    }
                }

                // Light beam slicing across as the mark leaves.
                val beam = seg(p, 0.34f, 0.60f)
                if (beam > 0f && beam < 1f) {
                    val y = h * (0.28f + 0.30f * beam)
                    val x = -w * 0.35f + beam * w * 1.7f
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(Color.Transparent, accent.copy(alpha = 0.95f * (1f - beam)), Color.Transparent),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                        ),
                        start = Offset(x, y),
                        end = Offset(x + w * 0.70f, y),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round,
                    )
                }

                // Backdrop glow behind the credit.
                if (creditAny > 0.01f) {
                    drawCircle(
                        color = accent.copy(alpha = 0.12f * creditAny * (1f - exit)),
                        radius = w * 0.52f,
                        center = Offset(cx, h * 0.46f),
                    )
                    drawCircle(
                        color = IntroViolet.copy(alpha = 0.08f * creditAny * (1f - exit)),
                        radius = w * 0.34f,
                        center = Offset(cx, h * 0.46f),
                    )
                }

                // Orbiting sparks during the credit hold.
                if (orbit > 0f) {
                    val orbitAlpha = (1f - exit) * creditAny
                    drawCircle(
                        color = accent.copy(alpha = 0.24f * orbitAlpha),
                        radius = w * 0.40f,
                        center = center,
                        style = Stroke(width = 2f),
                    )
                    drawCircle(
                        color = IntroViolet.copy(alpha = 0.18f * orbitAlpha),
                        radius = w * 0.31f,
                        center = center,
                        style = Stroke(width = 1.4f),
                    )
                    val oa = orbit * 12f
                    drawCircle(
                        color = accent.copy(alpha = 0.95f * orbitAlpha),
                        radius = 5f,
                        center = Offset(cx + cos(oa) * w * 0.40f, cy + sin(oa) * w * 0.40f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f * orbitAlpha),
                        radius = 3.5f,
                        center = Offset(cx + cos(-oa * 0.7f + 2f) * w * 0.31f, cy + sin(-oa * 0.7f + 2f) * w * 0.31f),
                    )
                    drawCircle(
                        color = IntroRose.copy(alpha = 0.85f * orbitAlpha),
                        radius = 3f,
                        center = Offset(cx + cos(oa * 0.55f + 4f) * w * 0.36f, cy + sin(oa * 0.55f + 4f) * w * 0.36f),
                    )
                }

                // Diagonal shimmer sweeping across the credit as it lands.
                val shimmer = seg(p, 0.47f, 0.76f)
                if (shimmer > 0f && shimmer < 1f) {
                    val x = -w * 0.7f + shimmer * w * 2.4f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.24f), Color.Transparent),
                            start = Offset(x, 0f),
                            end = Offset(x + w * 0.38f, h * 0.9f),
                        ),
                    )
                }

                // Glitch bars flashing across the frame.
                if (glitchEnv > 0.01f) {
                    val barHeights = floatArrayOf(0.018f, 0.010f, 0.026f, 0.014f, 0.022f)
                    for (i in 0 until 5) {
                        val yFrac = (0.16f + i * 0.145f + 0.05f * sin(p * 31f + i * 2.1f)).coerceIn(0.05f, 0.92f)
                        val shift = sin(p * 170f + i * 1.7f) * w * 0.09f
                        val barW = w * (0.34f + 0.28f * ((i % 3) / 2f))
                        drawRect(
                            color = if (i % 2 == 0) accent.copy(alpha = 0.16f * glitchEnv)
                            else Color.White.copy(alpha = 0.10f * glitchEnv),
                            topLeft = Offset((cx - barW / 2f) + shift, h * yFrac),
                            size = Size(barW, h * barHeights[i]),
                        )
                    }
                }

                // Impact and exit flashes.
                if (impact > 0.01f) {
                    drawRect(color = Color.White.copy(alpha = 0.42f * impact))
                    drawRect(color = accent.copy(alpha = 0.28f * impact))
                }
                if (flash > 0f) {
                    drawRect(color = accent.copy(alpha = 0.48f * sin(flash * PI.toFloat()) * (1f - exit * 0.4f)))
                }
            }

            // GVAN mark: flips in, overshoots, shakes, then rolls away before
            // the credit arrives so the two never overlap on any screen width.
            Row(
                Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val s = markPop.coerceIn(0.15f, 1.18f) *
                            (1f - 0.62f * slide) *
                            (1f + 0.035f * sin(p * 38f))
                        scaleX = s
                        scaleY = s
                        alpha = (appear.coerceIn(0f, 1f) * (1f - logoGone)).coerceIn(0f, 1f)
                        translationX = -slide * widthPx * 0.36f + glitchX * 10f
                        translationY = -(24.dp.toPx() + slide * heightPx * 0.06f) + cos(p * 160f) * 6f * glitchEnv
                        rotationZ = -300f * (1f - easeOut(seg(p, 0f, 0.28f))) - 28f * slide + glitchX * 3f
                        rotationY = 80f * (1f - easeOut(seg(p, 0f, 0.25f))) + 240f * roll
                        rotationX = 50f * sin(p * 13f) * glitchEnv + 95f * roll
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GvanLogoBadge(
                    modifier = Modifier
                        .size(78.dp)
                        .graphicsLayer {
                            val tileIn = easeOutBack(seg(p, 0f, 0.23f)).coerceIn(0f, 1.16f)
                            rotationZ = -170f * (1f - tileIn)
                            rotationY = 85f * (1f - tileIn)
                            scaleX = 0.35f + 0.65f * tileIn
                            scaleY = 0.35f + 0.65f * tileIn
                        },
                    size = 78.dp,
                    corner = 24.dp,
                )
                Spacer(Modifier.width(14.dp))
                // Letters of GVAN pop in one by one with an overshoot.
                "GVAN".forEachIndexed { i, ch ->
                    val li = seg(p, 0.035f + i * 0.028f, 0.24f + i * 0.028f)
                    val lp = easeOutBack(li).coerceIn(-0.1f, 1.2f)
                    Text(
                        ch.toString(),
                        color = IntroText,
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.graphicsLayer {
                            alpha = (li * 1.7f).coerceIn(0f, 1f)
                            translationY = (1f - lp) * 42.dp.toPx() + sin(p * 160f + i) * 4f * glitchEnv
                            scaleX = 0.35f + 0.65f * lp
                            scaleY = 0.35f + 0.65f * lp
                            rotationZ = (1f - lp) * -18f + sin(p * 120f + i * 1.4f) * 4f * glitchEnv
                        },
                    )
                }
            }

            // Creators' credit: centred, lands letter by letter once the mark
            // has rolled away.
            Column(
                Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val s = 0.72f + 0.28f * creditAny + 0.015f * sin(p * 30f) * creditAny
                        scaleX = s
                        scaleY = s
                        translationY = -14.dp.toPx() + (1f - creditAny) * 34.dp.toPx() + glitchX * 4f
                        rotationZ = (1f - creditAny) * -5f
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row {
                    "sham & slanZN".forEachIndexed { i, ch ->
                        val ci = seg(p, 0.46f + i * 0.014f, 0.61f + i * 0.014f)
                        val cp = easeOutBack(ci).coerceIn(0f, 1.18f)
                        Text(
                            ch.toString(),
                            color = if (i % 5 == 4) IntroViolet else accent,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.graphicsLayer {
                                alpha = (ci * 1.8f).coerceIn(0f, 1f)
                                translationY = (1f - cp) * 30.dp.toPx()
                                scaleX = 0.35f + 0.65f * cp
                                scaleY = 0.35f + 0.65f * cp
                                rotationZ = (1f - cp) * -12f
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .width(30.dp + 204.dp * creditAny)
                        .height(3.dp)
                        .background(Brush.horizontalGradient(listOf(accent, IntroViolet, IntroRose, accent))),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "PRIVATE NETWORK  ·  PEER TO PEER",
                    color = IntroMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        alpha = sub
                        translationY = (1f - sub) * 14.dp.toPx()
                    },
                )
            }
        }

        Text(
            "Tap to skip",
            color = IntroMuted,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 34.dp)
                .graphicsLayer { alpha = 0.55f * (1f - exit) },
        )
    }
}

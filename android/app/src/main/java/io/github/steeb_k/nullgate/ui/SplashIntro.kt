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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
private val IntroMuted = Color(0xFF9FB0DA)

private fun seg(t: Float, start: Float, end: Float): Float =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

private fun easeOut(p: Float): Float {
    val q = 1f - p
    return 1f - q * q * q
}

private fun smooth(p: Float): Float = p * p * (3f - 2f * p)

/**
 * GVAN startup intro. One master clock (3.9 s) drives a tight, overlapping
 * sequence, tap anywhere to skip:
 *  1. warp-speed streaks rush outward from a glowing core with counter-rotating
 *     arcs;
 *  2. the GVAN tile whips in and the four letters pop in one by one;
 *  3. a double shockwave fires with a camera shake;
 *  4. the mark arcs left, shrinks and fades out completely *before* the
 *     creators' credit lands centered — so nothing ever overlaps on any width;
 *  5. "sham & slanZN" appears letter by letter over a growing glow bar with a
 *     shimmer sweep and an orbiting spark, then the scene zooms and flashes out.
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
        clock.animateTo(1f, tween(durationMillis = 3900, easing = LinearEasing))
        finish()
    }

    if (finished) return
    val p = clock.value

    val appear = easeOut(seg(p, 0f, 0.16f))
    val shock = seg(p, 0.22f, 0.44f)
    val slide = smooth(seg(p, 0.27f, 0.46f))
    val logoGone = smooth(seg(p, 0.42f, 0.53f))
    val creditAny = easeOut(seg(p, 0.45f, 0.62f))
    val sub = smooth(seg(p, 0.60f, 0.72f))
    val orbit = seg(p, 0.20f, 0.95f)
    val exit = smooth(seg(p, 0.86f, 1f))
    val flash = seg(p, 0.82f, 0.95f)

    // Camera shake right after the shockwave: decaying jitter.
    val shakeEnv = (1f - seg(p, 0.22f, 0.36f)) * if (p >= 0.22f) 1f else 0f
    val shakeX = sin(p * 260f) * shakeEnv
    val shakeY = cos(p * 310f) * shakeEnv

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
                    val s = 1f + exit * 0.22f
                    scaleX = s
                    scaleY = s
                    rotationZ = exit * 2.5f
                    translationX = shakeX * widthPx * 0.014f
                    translationY = shakeY * widthPx * 0.014f
                    alpha = 1f - exit
                },
        ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.44f
            val center = Offset(cx, cy)

            // Ambient colour pools drifting slowly.
            drawCircle(
                color = accent.copy(alpha = 0.12f),
                radius = size.width * (0.55f + 0.04f * sin(p * 8f)),
                center = Offset(size.width * (0.28f + 0.09f * sin(p * 4f)), size.height * 0.26f),
            )
            drawCircle(
                color = IntroViolet.copy(alpha = 0.11f),
                radius = size.width * 0.62f,
                center = Offset(size.width * (0.74f - 0.08f * sin(p * 4f)), size.height * 0.66f),
            )

            // Warp-speed starfield: streaks accelerate outward from the core.
            val warp = easeOut(seg(p, 0f, 0.42f)) * 0.75f + seg(p, 0f, 1f) * 0.25f
            val maxR = size.width * 0.95f
            for (i in 0 until 80) {
                val angle = i * 2.39996f // golden angle spreads streaks evenly
                val seed = ((i * 37) % 100) / 100f
                val speed = 0.55f + (i % 5) * 0.13f
                val q = ((seed + warp * speed) % 1f)
                val r0 = q * q * maxR
                val r1 = r0 + (0.015f + q * 0.10f) * maxR
                val dx = cos(angle)
                val dy = sin(angle)
                drawLine(
                    color = if (i % 4 == 0) IntroViolet else accent,
                    start = Offset(cx + dx * r0, cy + dy * r0),
                    end = Offset(cx + dx * r1, cy + dy * r1),
                    strokeWidth = 1.2f + q * 3.2f,
                    cap = StrokeCap.Round,
                    alpha = (q * 0.75f).coerceIn(0f, 1f),
                )
            }

            // Core glow under the mark.
            val core = appear * (1f - logoGone)
            drawCircle(
                color = accent.copy(alpha = 0.16f * core),
                radius = size.width * (0.26f + 0.05f * sin(p * 18f)),
                center = center,
            )

            // Counter-rotating arcs around the core.
            val arcAlpha = (core * 0.85f).coerceIn(0f, 1f)
            if (arcAlpha > 0.01f) {
                val box = size.width * 0.44f
                val topLeft = Offset(cx - box / 2f, cy - box / 2f)
                val arcSize = Size(box, box)
                drawArc(
                    color = accent.copy(alpha = arcAlpha),
                    startAngle = p * 900f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 6f, cap = StrokeCap.Round),
                )
                drawArc(
                    color = IntroViolet.copy(alpha = arcAlpha * 0.9f),
                    startAngle = -p * 640f + 180f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 4f, cap = StrokeCap.Round),
                )
            }

            // Thin rings while the mark appears.
            for (i in 0 until 3) {
                val rp = seg(p, 0.02f + i * 0.04f, 0.28f + i * 0.05f)
                if (rp > 0f && rp < 1f) {
                    drawCircle(
                        color = accent.copy(alpha = 0.32f * (1f - rp)),
                        radius = size.width * (0.06f + easeOut(rp) * (0.24f + i * 0.09f)),
                        center = center,
                        style = Stroke(width = 3f + 3f * (1f - rp)),
                    )
                }
            }

            // Double shockwave on impact.
            if (shock > 0f && shock < 1f) {
                drawCircle(
                    color = accent.copy(alpha = 0.70f * (1f - shock)),
                    radius = size.width * 0.10f + easeOut(shock) * size.width * 0.78f,
                    center = center,
                    style = Stroke(width = 6f + 10f * (1f - shock), cap = StrokeCap.Round),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f * (1f - shock)),
                    radius = size.width * 0.07f + easeOut(shock) * size.width * 0.50f,
                    center = center,
                    style = Stroke(width = 2f + 4f * (1f - shock)),
                )
            }

            // Light beam slicing across as the mark leaves.
            val beam = seg(p, 0.34f, 0.58f)
            if (beam > 0f && beam < 1f) {
                val y = size.height * (0.30f + 0.28f * beam)
                val x = -size.width * 0.3f + beam * size.width * 1.6f
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(Color.Transparent, accent.copy(alpha = 0.9f * (1f - beam)), Color.Transparent),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                    ),
                    start = Offset(x, y),
                    end = Offset(x + size.width * 0.65f, y),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round,
                )
            }

            // Backdrop glow behind the credit.
            if (creditAny > 0.01f) {
                drawCircle(
                    color = accent.copy(alpha = 0.10f * creditAny * (1f - exit)),
                    radius = size.width * 0.50f,
                    center = Offset(cx, size.height * 0.46f),
                )
            }

            // Orbiting sparks during the credit hold.
            if (orbit > 0f) {
                val orbitAlpha = (1f - exit) * creditAny
                drawCircle(
                    color = accent.copy(alpha = 0.22f * orbitAlpha),
                    radius = size.width * 0.40f,
                    center = center,
                    style = Stroke(width = 2f),
                )
                val oa = orbit * 11f
                drawCircle(
                    color = accent.copy(alpha = 0.95f * orbitAlpha),
                    radius = 5f,
                    center = Offset(cx + cos(oa) * size.width * 0.40f, cy + sin(oa) * size.width * 0.40f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f * orbitAlpha),
                    radius = 3.5f,
                    center = Offset(cx + cos(-oa * 0.7f + 2f) * size.width * 0.31f, cy + sin(-oa * 0.7f + 2f) * size.width * 0.31f),
                )
            }

            // Diagonal shimmer sweeping across the credit as it lands.
            val shimmer = seg(p, 0.46f, 0.74f)
            if (shimmer > 0f && shimmer < 1f) {
                val x = -size.width * 0.6f + shimmer * size.width * 2.1f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                        start = Offset(x, 0f),
                        end = Offset(x + size.width * 0.36f, size.height * 0.8f),
                    ),
                )
            }

            // Exit flash.
            if (flash > 0f) {
                drawRect(color = accent.copy(alpha = 0.42f * sin(flash * PI.toFloat()) * (1f - exit * 0.4f)))
            }
        }

        // GVAN mark: whips in at the centre, then arcs left, shrinks and fades
        // completely before the credit arrives so the two can never collide.
        Row(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val s = (0.42f + 0.58f * appear) * (1f - 0.55f * slide) * (1f + 0.02f * sin(p * 22f))
                    scaleX = s
                    scaleY = s
                    alpha = (appear * (1f - logoGone)).coerceIn(0f, 1f)
                    translationX = -slide * widthPx * 0.34f
                    translationY = -(24.dp.toPx() + slide * heightPx * 0.10f)
                    rotationZ = -10f * slide
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(74.dp)
                    .graphicsLayer {
                        val tileIn = easeOut(seg(p, 0f, 0.16f))
                        rotationZ = -140f * (1f - tileIn)
                        rotationY = 70f * (1f - tileIn)
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(accent, IntroViolet))),
                contentAlignment = Alignment.Center,
            ) {
                Text("G", color = IntroNight, fontSize = 46.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(14.dp))
            // Letters of GVAN pop in one by one.
            "GVAN".forEachIndexed { i, ch ->
                val li = easeOut(seg(p, 0.04f + i * 0.026f, 0.22f + i * 0.026f))
                Text(
                    ch.toString(),
                    color = IntroText,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.graphicsLayer {
                        alpha = li
                        translationY = (1f - li) * 34.dp.toPx()
                        scaleX = 0.5f + 0.5f * li
                        scaleY = 0.5f + 0.5f * li
                        rotationZ = (1f - li) * -14f
                    },
                )
            }
        }

        // Creators' credit: centered, appears letter by letter once the mark is gone.
        Column(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val s = 0.78f + 0.22f * creditAny
                    scaleX = s
                    scaleY = s
                    translationY = -14.dp.toPx() + (1f - creditAny) * 26.dp.toPx()
                    rotationZ = (1f - creditAny) * -3f
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalAlignment = Alignment.CenterHorizontally) {
                "sham & slanZN".forEachIndexed { i, ch ->
                    val ci = easeOut(seg(p, 0.44f + i * 0.014f, 0.60f + i * 0.014f))
                    Text(
                        ch.toString(),
                        color = accent,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer {
                            alpha = ci
                            translationY = (1f - ci) * 26.dp.toPx()
                            scaleX = 0.4f + 0.6f * ci
                            scaleY = 0.4f + 0.6f * ci
                        },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .width(30.dp + 190.dp * creditAny)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Brush.linearGradient(listOf(accent, IntroViolet, accent))),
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
    }
}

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

private val IntroNight = Color(0xFF05070F)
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
 * GVAN startup intro. A single master timeline drives everything so the
 * phases overlap tightly:
 *  - a glowing core spins in while particles burst outward,
 *  - the GVAN mark settles in with widening letter spacing,
 *  - a shockwave ring fires as the mark slides left and the creators' credit
 *    "sham & slanZN" sweeps in with a light shimmer and a growing glow bar,
 *  - the whole scene zooms and flashes into the app.
 * Tapping anywhere skips it.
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
        clock.animateTo(1f, tween(durationMillis = 3600, easing = LinearEasing))
        finish()
    }

    if (finished) return
    val p = clock.value

    // Derived timeline values (all in 0..1 unless noted).
    val appear = easeOut(seg(p, 0f, 0.20f))
    val letters = easeOut(seg(p, 0.06f, 0.30f))
    val shock = seg(p, 0.24f, 0.46f)
    val slide = smooth(seg(p, 0.30f, 0.50f))
    val credit = easeOut(seg(p, 0.34f, 0.54f))
    val sub = smooth(seg(p, 0.46f, 0.60f))
    val breathe = sin(p * PI.toFloat() * 4f) * 0.5f + 0.5f
    val exit = smooth(seg(p, 0.84f, 1f))
    val flash = seg(p, 0.80f, 0.92f)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val s = 1f + exit * 0.16f
                scaleX = s
                scaleY = s
                alpha = 1f - exit
            }
            .background(IntroNight)
            .clickable(interactionSource = blocker, indication = null) {
                scope.launch { clock.snapTo(1f) }
                finish()
            },
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }

        // Ambient glows, expanding rings, particle burst, shimmer band, flash.
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.44f
            val center = Offset(cx, cy)

            drawCircle(
                color = accent.copy(alpha = 0.11f),
                radius = size.width * (0.52f + 0.04f * sin(p * 9f)),
                center = Offset(size.width * (0.30f + 0.08f * sin(p * 5f)), size.height * 0.28f),
            )
            drawCircle(
                color = IntroViolet.copy(alpha = 0.10f),
                radius = size.width * 0.60f,
                center = Offset(size.width * (0.72f - 0.07f * sin(p * 5f)), size.height * 0.64f),
            )

            // Rings breathing out from the core while the mark appears.
            for (i in 0 until 3) {
                val rp = seg(p, 0.02f + i * 0.05f, 0.30f + i * 0.06f)
                if (rp > 0f && rp < 1f) {
                    drawCircle(
                        color = accent.copy(alpha = 0.35f * (1f - rp)),
                        radius = size.width * (0.06f + easeOut(rp) * (0.24f + i * 0.08f)),
                        center = center,
                        style = Stroke(width = 3f + 3f * (1f - rp)),
                    )
                }
            }

            // Particle burst: deterministic angles, distances and colours.
            val burst = easeOut(seg(p, 0.04f, 0.46f))
            val twinkle = seg(p, 0.50f, 0.90f)
            for (i in 0 until 40) {
                val angle = i * (2f * PI.toFloat() / 40f) + (i % 4) * 0.11f
                val reach = 0.30f + (i % 5) * 0.075f
                val dist = size.width * (0.06f + burst * reach + twinkle * 0.05f * sin(i.toFloat()))
                val alpha = if (burst < 1f) {
                    0.85f * (1f - burst * 0.75f)
                } else {
                    0.2f * (0.5f + 0.5f * sin(p * 30f + i.toFloat()))
                }
                drawCircle(
                    color = if (i % 3 == 0) IntroViolet else accent,
                    radius = (2.2f + (i % 4) * 1.3f) * (1.1f - burst * 0.45f),
                    center = Offset(center.x + cos(angle) * dist, center.y + sin(angle) * dist),
                    alpha = alpha.coerceIn(0f, 1f),
                )
            }

            // Shockwave ring when the mark starts sliding left.
            if (shock > 0f && shock < 1f) {
                drawCircle(
                    color = accent.copy(alpha = 0.65f * (1f - shock)),
                    radius = size.width * 0.10f + easeOut(shock) * size.width * 0.72f,
                    center = center,
                    style = Stroke(width = 5f + 8f * (1f - shock), cap = StrokeCap.Round),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f * (1f - shock)),
                    radius = size.width * 0.08f + easeOut(shock) * size.width * 0.46f,
                    center = center,
                    style = Stroke(width = 2f + 3f * (1f - shock)),
                )
            }

            // Orbiting arc around the centre during the hold phase.
            val orbit = seg(p, 0.25f, 0.95f)
            if (orbit > 0f) {
                drawCircle(
                    color = accent.copy(alpha = 0.22f * (1f - exit)),
                    radius = size.width * 0.36f,
                    center = center,
                    style = Stroke(width = 2.5f, cap = StrokeCap.Round),
                )
                val oa = orbit * 12f
                drawCircle(
                    color = accent.copy(alpha = 0.85f * (1f - exit)),
                    radius = 5f,
                    center = Offset(
                        center.x + cos(oa) * size.width * 0.36f,
                        center.y + sin(oa) * size.width * 0.36f,
                    ),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.75f * (1f - exit)),
                    radius = 3.5f,
                    center = Offset(
                        center.x + cos(-oa * 0.7f + 2f) * size.width * 0.29f,
                        center.y + sin(-oa * 0.7f + 2f) * size.width * 0.29f,
                    ),
                )
            }

            // Diagonal light shimmer sweeping across as the credit arrives.
            val shimmer = seg(p, 0.34f, 0.62f)
            if (shimmer > 0f && shimmer < 1f) {
                val x = -size.width * 0.5f + shimmer * size.width * 1.9f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent),
                        start = Offset(x, 0f),
                        end = Offset(x + size.width * 0.34f, size.height * 0.7f),
                    ),
                )
            }

            // Exit flash.
            if (flash > 0f) {
                drawRect(color = accent.copy(alpha = 0.34f * sin(flash * PI.toFloat()) * (1f - exit * 0.5f)))
            }
        }

        // GVAN mark: spins/settles in the centre, then slides left.
        Row(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val s = (0.5f + 0.5f * appear) * (1f - 0.04f * slide) + breathe * 0.012f * (1f - slide)
                    scaleX = s
                    scaleY = s
                    alpha = appear
                    translationX = -slide * widthPx * 0.26f
                    translationY = -28.dp.toPx()
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(76.dp)
                    .graphicsLayer {
                        rotationZ = -110f * (1f - easeOut(seg(p, 0f, 0.14f)))
                        rotationY = 55f * (1f - appear)
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(accent, IntroViolet))),
                contentAlignment = Alignment.Center,
            ) {
                Text("G", color = IntroNight, fontSize = 46.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(16.dp))
            Text(
                "GVAN",
                color = IntroText,
                fontSize = 42.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (28f - 22f * letters).sp,
            )
        }

        // Creators' credit: sweeps in from the right as the mark slides left.
        Box(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val s = 0.82f + 0.18f * credit
                    scaleX = s
                    scaleY = s
                    alpha = credit
                    translationX = (1f - credit) * 90.dp.toPx() + widthPx * 0.15f
                    translationY = -8.dp.toPx()
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "sham & slanZN",
                    color = accent,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (7f - 5f * credit).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .width(64.dp + 92.dp * credit)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Brush.linearGradient(listOf(accent, IntroViolet, accent))),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "PRIVATE NETWORK  ·  PEER TO PEER",
                    color = IntroMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        alpha = sub
                        translationY = (1f - sub) * 12.dp.toPx()
                    },
                )
            }
        }
    }
}

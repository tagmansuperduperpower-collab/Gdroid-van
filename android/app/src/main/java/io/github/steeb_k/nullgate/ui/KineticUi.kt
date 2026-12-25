package io.github.steeb_k.nullgate.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------
// FLUX Kinetic — living light, ribbons and beacons (1.9.3 development build)
//
// FluidNext.kt owns the surfaces and controls. This file adds the moving
// pieces that make the interface feel like a liquid, breathing instrument:
// mesh energy lines woven into hero cards and the chat header, and an orbital
// beacon used on empty states. All reads are deferred to the draw/layer phase
// so a running animation never recomposes the surrounding screen.
// ---------------------------------------------------------------------------

/**
 * A pair of woven energy lines with a travelling spark. Used as the "mesh
 * heartbeat" inside hero cards and under the chat header. When [online] is
 * false the lines go quiet and the spark disappears.
 */
@Composable
fun FluxEnergyLine(
    online: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 18.dp,
    alpha: Float = 1f,
) {
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "flux-energy-line")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5600, easing = LinearEasing)),
        label = "energy-phase",
    )
    val glow by transition.animateFloat(
        initialValue = .55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "energy-glow",
    )
    val core = if (online) accent else FluxMuted
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val amp = h * .24f
        fun wavePath(offset: Float, amplitude: Float, freq: Float): Path {
            val path = Path()
            val steps = 48
            var i = 0
            while (i <= steps) {
                val t = i / steps.toFloat()
                val envelope = sin(t * 3.14159f)
                val y = cy + sin((t * freq + offset + phase) * 6.2831f) * amplitude * envelope
                val x = w * t
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                i++
            }
            return path
        }
        val brushA = Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                core.copy(alpha = .70f * alpha * glow),
                FluxViolet.copy(alpha = .46f * alpha),
                Color.Transparent,
            )
        )
        drawPath(
            path = wavePath(0f, amp, 1.35f),
            brush = brushA,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
        )
        val brushB = Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                FluxViolet.copy(alpha = .40f * alpha),
                core.copy(alpha = .32f * alpha * glow),
                Color.Transparent,
            )
        )
        drawPath(
            path = wavePath(.38f, amp * .62f, 1.95f),
            brush = brushB,
            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round),
        )
        if (online) {
            val dotT = (phase * 1.0f) % 1f
            val x = w * dotT
            val envelope = sin(dotT * 3.14159f)
            val y = cy + sin((dotT * 1.35f + phase) * 6.2831f) * amp * envelope
            drawCircle(
                color = core.copy(alpha = .16f * alpha),
                radius = 9.dp.toPx(),
                center = Offset(x, y),
            )
            drawCircle(
                color = Color.White.copy(alpha = .92f * alpha),
                radius = 2.dp.toPx(),
                center = Offset(x, y),
            )
        }
    }
}

/**
 * Orbital beacon: a glass core inside rotating gradient arcs and breathing
 * rings. Used in chat's empty state and other "waiting" moments so even an
 * empty screen feels alive.
 */
@Composable
fun FluxBeacon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    online: Boolean = true,
) {
    val accent = MaterialTheme.colorScheme.primary
    val tint = if (online) accent else FluxMuted
    val transition = rememberInfiniteTransition(label = "flux-beacon")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "beacon-spin",
    )
    val counter by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing)),
        label = "beacon-counter",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "beacon-pulse",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val c = center
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tint.copy(alpha = .26f), tint.copy(alpha = .07f), Color.Transparent),
                    center = c,
                    radius = r,
                ),
                radius = r,
                center = c,
            )
            drawCircle(
                color = tint.copy(alpha = .12f + .12f * pulse),
                radius = r * (.74f + .05f * pulse),
                center = c,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            rotate(spin, c) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            tint.copy(alpha = .90f),
                            FluxViolet.copy(alpha = .72f),
                            Color.Transparent,
                        ),
                        center = c,
                    ),
                    startAngle = 0f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * .86f, c.y - r * .86f),
                    size = Size(r * 1.72f, r * 1.72f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            rotate(counter, c) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, FluxViolet.copy(alpha = .65f), Color.Transparent),
                        center = c,
                    ),
                    startAngle = 50f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * .66f, c.y - r * .66f),
                    size = Size(r * 1.32f, r * 1.32f),
                    style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            val orbit = Math.toRadians(spin.toDouble())
            drawCircle(
                color = tint.copy(alpha = .20f),
                radius = 5.dp.toPx(),
                center = Offset(
                    c.x + cos(orbit).toFloat() * r * .86f,
                    c.y + sin(orbit).toFloat() * r * .86f,
                ),
            )
            drawCircle(
                color = Color.White.copy(alpha = .92f),
                radius = 2.dp.toPx(),
                center = Offset(
                    c.x + cos(orbit).toFloat() * r * .86f,
                    c.y + sin(orbit).toFloat() * r * .86f,
                ),
            )
        }
        Box(
            Modifier
                .size(size * .56f)
                .graphicsLayer {
                    scaleX = 1f + .05f * pulse
                    scaleY = 1f + .05f * pulse
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(FluxPanelHi, FluxPanel, FluxInk.copy(alpha = .96f)),
                    )
                )
                .border(1.dp, Color.White.copy(alpha = .16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * .25f),
            )
        }
    }
}

package io.github.steeb_k.nullgate.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The GVAN mark: a hexagon (the network) with a V inside (van / GVAN).
 * Drawn on a 108-unit grid so it matches the launcher icon vector.
 */
@Composable
fun GvanMark(
    modifier: Modifier = Modifier,
    tint: Color = FluxInk,
) {
    Canvas(modifier) {
        val side = size.minDimension
        val scale = side / 74f
        val ox = (size.width - side) / 2f + (side - 108f * scale) / 2f
        val oy = (size.height - side) / 2f + (side - 108f * scale) / 2f
        fun point(x: Float, y: Float) = Offset(ox + x * scale, oy + y * scale)

        val hexagon = Path().apply {
            moveTo(point(54f, 26f).x, point(54f, 26f).y)
            lineTo(point(78.2f, 40f).x, point(78.2f, 40f).y)
            lineTo(point(78.2f, 68f).x, point(78.2f, 68f).y)
            lineTo(point(54f, 82f).x, point(54f, 82f).y)
            lineTo(point(29.8f, 68f).x, point(29.8f, 68f).y)
            lineTo(point(29.8f, 40f).x, point(29.8f, 40f).y)
            close()
        }
        drawPath(
            path = hexagon,
            color = tint,
            style = Stroke(
                width = 6.5f * scale,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        val v = Path().apply {
            moveTo(point(42.5f, 42.5f).x, point(42.5f, 42.5f).y)
            lineTo(point(54f, 68.5f).x, point(54f, 68.5f).y)
            lineTo(point(65.5f, 42.5f).x, point(65.5f, 42.5f).y)
        }
        drawPath(
            path = v,
            color = tint,
            style = Stroke(
                width = 7.8f * scale,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

/** Gradient tile with the GVAN mark, used in the header and on the splash. */
@Composable
fun GvanLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    corner: Dp = 14.dp,
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent, FluxViolet)))
            .border(1.dp, Color.White.copy(alpha = .30f), shape),
        contentAlignment = Alignment.Center,
    ) {
        GvanMark(Modifier.size(size), tint = FluxInk)
    }
}

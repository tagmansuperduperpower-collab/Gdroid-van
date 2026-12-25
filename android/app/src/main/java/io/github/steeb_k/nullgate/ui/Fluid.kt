package io.github.steeb_k.nullgate.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

/**
 * Shared motion helpers. Cards enter with a springy rise, tilt and settle, and
 * pressable surfaces dip, tilt and bounce back under the finger.
 */

/** Spring rise + tilt + fade used by cards, list rows and dialog content. */
@Composable
fun FluidAppear(
    modifier: Modifier = Modifier,
    index: Int = 0,
    content: @Composable () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val delayMs = index.coerceIn(0, 9) * 28L
        if (delayMs > 0) delay(delayMs)
        shown = true
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = .52f, stiffness = 340f),
        label = "fluid-appear",
    )
    Box(
        modifier.graphicsLayer {
            alpha = progress.coerceIn(0f, 1f)
            scaleX = .80f + .20f * progress
            scaleY = .80f + .20f * progress
            translationY = (1f - progress) * 52f
            rotationZ = (1f - progress) * -3.2f
        }
    ) { content() }
}

/** Spring press feedback: dip, tilt a little, then bounce back. */
fun Modifier.fluidPress(
    source: MutableInteractionSource,
    pressedScale: Float = .93f,
): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = .42f, stiffness = 680f),
        label = "fluid-press",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
        translationY = (1f - scale) * 30f
        rotationZ = (1f - scale) * -13f
    }
}

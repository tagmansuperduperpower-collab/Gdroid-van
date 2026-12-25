package io.github.steeb_k.nullgate.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

/**
 * Shared motion helpers. Every surface enters with the same soft rise/fade and
 * every pressable surface dips slightly under the finger, so transitions feel
 * continuous instead of snapping.
 */

/** Fade + rise + settle used by cards, list rows and dialog content. */
@Composable
fun FluidAppear(
    modifier: Modifier = Modifier,
    index: Int = 0,
    content: @Composable () -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) {
        delay((index.coerceIn(0, 9) * 30).toLong())
        state.targetState = true
    }
    AnimatedVisibility(
        visibleState = state,
        modifier = modifier,
        enter = fadeIn(tween(240)) +
            slideInVertically(
                animationSpec = spring(dampingRatio = .74f, stiffness = 330f),
                initialOffsetY = { it / 5 },
            ) +
            scaleIn(
                initialScale = .86f,
                animationSpec = spring(dampingRatio = .64f, stiffness = 360f),
            ),
    ) { content() }
}

/** Spring press feedback for any clickable surface. */
fun Modifier.fluidPress(
    source: MutableInteractionSource,
    pressedScale: Float = .94f,
): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = .48f, stiffness = 720f),
        label = "fluid-press",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
        translationY = (1f - scale) * 26f
    }
}

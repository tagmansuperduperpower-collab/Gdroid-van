package io.github.steeb_k.nullgate.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val IntroNight = Color(0xFF070A18)
private val IntroText = Color(0xFFF5F5FF)
private val IntroCyan = Color(0xFF72E7FF)
private val IntroViolet = Color(0xFFB99AFF)

/**
 * GVAN startup intro: the GVAN logo appears at the center, then slides to the
 * left while the creators' credit "sham & slanZN" emerges on the right, and
 * the whole intro fades into the app.
 */
@Composable
fun GvanIntro(onFinished: () -> Unit) {
    val appear = remember { Animatable(0f) }
    val slide = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    val blocker = remember { MutableInteractionSource() }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        appear.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        delay(260)
        slide.animateTo(1f, tween(durationMillis = 1050, easing = FastOutSlowInEasing))
        delay(820)
        exit.animateTo(1f, tween(durationMillis = 340, easing = FastOutSlowInEasing))
        finished = true
        onFinished()
    }
    if (finished) return

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - exit.value }
            .background(IntroNight)
            .clickable(
                interactionSource = blocker,
                indication = null,
                onClick = {},
            ),
    ) {
        // Credit: appears as the logo slides left.
        Text(
            "sham & slanZN",
            color = IntroCyan,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val p = ((slide.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
                    alpha = p
                    translationX = (1f - p) * 70.dp.toPx() + 92.dp.toPx()
                    translationY = 54.dp.toPx()
                },
        )
        // GVAN logo: appears in the center, then slides left.
        Row(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val s = 0.82f + 0.18f * appear.value
                    scaleX = s
                    scaleY = s
                    alpha = appear.value
                    translationX = -slide.value * 118.dp.toPx()
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(IntroCyan, IntroViolet))),
                contentAlignment = Alignment.Center,
            ) {
                Text("G", color = IntroNight, fontSize = 40.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(14.dp))
            Text("GVAN", color = IntroText, fontSize = 38.sp, fontWeight = FontWeight.Black)
        }
    }
}

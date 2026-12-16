package io.github.steeb_k.nullgate.ui

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App accent colour preference: a few presets, a custom hue, or an animated
 * rainbow that cycles through the hue wheel. Stored in SharedPreferences so it
 * survives restarts.
 */
object AccentStore {
    data class Preset(val id: String, val label: String, val color: Color)

    val presets = listOf(
        Preset("cyan", "Cyan", Color(0xFF72E7FF)),
        Preset("violet", "Violet", Color(0xFFB99AFF)),
        Preset("emerald", "Emerald", Color(0xFF5CF2A6)),
        Preset("rose", "Rose", Color(0xFFFF7FB8)),
        Preset("amber", "Amber", Color(0xFFFFC24D)),
    )
    const val RAINBOW = "rainbow"
    const val CUSTOM = "custom"
    private const val PREFS = "gvan_accent"
    private const val DEFAULT_COLOR = 0xFF72E7FF.toInt()

    private var prefs: android.content.SharedPreferences? = null
    private val _mode = MutableStateFlow("cyan")
    val mode: StateFlow<String> = _mode
    private val _custom = MutableStateFlow(DEFAULT_COLOR)
    val custom: StateFlow<Int> = _custom

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _mode.value = p.getString("mode", "cyan") ?: "cyan"
        _custom.value = p.getInt("custom", DEFAULT_COLOR)
    }

    fun setMode(id: String) {
        _mode.value = id
        prefs?.edit()?.putString("mode", id)?.apply()
    }

    fun setCustom(argb: Int) {
        _custom.value = argb
        _mode.value = CUSTOM
        prefs?.edit()?.putInt("custom", argb)?.putString("mode", CUSTOM)?.apply()
    }

    fun colorFor(mode: String, custom: Int): Color = when (mode) {
        RAINBOW -> Color(0xFF72E7FF)
        CUSTOM -> Color(custom)
        else -> presets.firstOrNull { it.id == mode }?.color ?: Color(0xFF72E7FF)
    }
}

/** The live accent colour; cycles the hue wheel while rainbow mode is selected. */
@Composable
fun rememberAccentColor(): Color {
    val mode by AccentStore.mode.collectAsState()
    val custom by AccentStore.custom.collectAsState()
    if (mode == AccentStore.RAINBOW) {
        val transition = rememberInfiniteTransition(label = "rainbow-accent")
        val hue by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "rainbow-hue",
        )
        return Color.hsv(hue % 360f, 0.62f, 1f)
    }
    return AccentStore.colorFor(mode, custom)
}

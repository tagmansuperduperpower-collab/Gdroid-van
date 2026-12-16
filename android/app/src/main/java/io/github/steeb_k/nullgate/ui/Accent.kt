package io.github.steeb_k.nullgate.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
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
        // Deliberately stepped ~10x a second instead of a per-frame animation:
        // this colour feeds the whole MaterialTheme, so a 60fps tween re-composed
        // every screen on every vsync and was the main cause of UI stutter. Ten
        // small steps look just as smooth and cost a sixth of the work.
        var hue by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(100)
                hue = (hue + 4f) % 360f
            }
        }
        return Color.hsv(hue, 0.62f, 1f)
    }
    return AccentStore.colorFor(mode, custom)
}

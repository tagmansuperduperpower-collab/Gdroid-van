package io.github.steeb_k.nullgate.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext

private val NeuralDarkColors = darkColorScheme(
    primary = Color(0xFF72E7FF),
    onPrimary = Color(0xFF003640),
    primaryContainer = Color(0xFF164D5A),
    onPrimaryContainer = Color(0xFFB8F2FF),
    secondary = Color(0xFFB99AFF),
    onSecondary = Color(0xFF27124F),
    secondaryContainer = Color(0xFF493375),
    onSecondaryContainer = Color(0xFFE9DDFF),
    tertiary = Color(0xFFFF8EC8),
    onTertiary = Color(0xFF4A0029),
    tertiaryContainer = Color(0xFF71104A),
    onTertiaryContainer = Color(0xFFFFD9E9),
    background = Color(0xFF070A18),
    onBackground = Color(0xFFF5F5FF),
    surface = Color(0xFF111832),
    onSurface = Color(0xFFF5F5FF),
    surfaceVariant = Color(0xFF28304D),
    onSurfaceVariant = Color(0xFFABB8DD),
    outline = Color(0xFF69759D),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NullgateTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { AccentStore.init(context); true }
    val accent = rememberAccentColor()
    val scheme = NeuralDarkColors.copy(
        primary = accent,
        onPrimary = Color(0xFF04121A),
        primaryContainer = accent.copy(alpha = 0.28f).compositeOver(NeuralDarkColors.surface),
        onPrimaryContainer = Color(0xFFF5F5FF),
        secondary = accent,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(),
    ) {
        // Every tap used to flash a near-white press highlight (the ripple is
        // tinted from `onSurface`, which is almost white here) over the dark
        // glass cards — read as a "white hitbox" on any button. The highlight is
        // now fully transparent for both plain `clickable` composables (the
        // foundation local) and the Material components (the M3 local).
        CompositionLocalProvider(
            LocalIndication provides ripple(color = Color.Transparent),
            LocalRippleConfiguration provides RippleConfiguration(color = Color.Transparent),
            content = content,
        )
    }
}

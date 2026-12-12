package io.github.steeb_k.nullgate.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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

@Composable
fun NullgateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NeuralDarkColors,
        typography = Typography(),
        content = content,
    )
}

package io.github.steeb_k.nullgate.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// GVAN "Aurora" — next-generation fluid UI palette.
// A deep space backdrop washed with aurora gradients; accents stay in the
// cyan / violet / mint family so existing color semantics (online, muted,
// warning) remain recognizable to 1.9.x users.
// ---------------------------------------------------------------------------

private val AuroraColors = darkColorScheme(
    primary = Color(0xFF6DF2D8),            // aurora mint-cyan
    onPrimary = Color(0xFF002B24),
    primaryContainer = Color(0xFF0F4F47),
    onPrimaryContainer = Color(0xFFB8FFF2),
    secondary = Color(0xFF9DB4FF),          // soft periwinkle
    onSecondary = Color(0xFF102454),
    secondaryContainer = Color(0xFF2A3F74),
    onSecondaryContainer = Color(0xFFDCE4FF),
    tertiary = Color(0xFFFFB86B),           // warm dusk orange
    onTertiary = Color(0xFF4A2400),
    tertiaryContainer = Color(0xFF6B3A10),
    onTertiaryContainer = Color(0xFFFFDCC2),
    error = Color(0xFFFF8EC8),
    onError = Color(0xFF4A0029),
    background = Color(0xFF060913),
    onBackground = Color(0xFFF4F6FF),
    surface = Color(0xFF0D1426),
    onSurface = Color(0xFFF4F6FF),
    surfaceVariant = Color(0xFF1B2540),
    onSurfaceVariant = Color(0xFFA9B6D6),
    outline = Color(0xFF5C6890),
)

@Composable
fun NullgateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AuroraColors,
        typography = Typography(),
        content = content,
    )
}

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val FluxDarkColors = darkColorScheme(
    primary = Color(0xFF72E7FF),
    onPrimary = Color(0xFF04121A),
    primaryContainer = Color(0xFF12384A),
    onPrimaryContainer = Color(0xFFD6F8FF),
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF1B1030),
    secondaryContainer = Color(0xFF33245A),
    onSecondaryContainer = Color(0xFFEADFFF),
    tertiary = Color(0xFFFF7AA8),
    onTertiary = Color(0xFF3A0018),
    tertiaryContainer = Color(0xFF5C1336),
    onTertiaryContainer = Color(0xFFFFD9E7),
    background = FluxInk,
    onBackground = FluxText,
    surface = FluxPanel,
    onSurface = FluxText,
    surfaceVariant = FluxPanelHi,
    onSurfaceVariant = FluxMuted,
    outline = FluxLine,
    outlineVariant = Color(0xFF1B2540),
    error = Color(0xFFFF8A9B),
    onError = Color(0xFF2A0008),
    errorContainer = Color(0xFF4A1520),
    onErrorContainer = Color(0xFFFFD9DE),
)

/** FLUX type scale: tighter headings, roomier body text. */
private val FluxTypography = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NullgateTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { AccentStore.init(context); true }
    val accent = rememberAccentColor()
    val scheme = FluxDarkColors.copy(
        primary = accent,
        onPrimary = Color(0xFF04121A),
        primaryContainer = accent.copy(alpha = 0.26f).compositeOver(FluxDarkColors.surface),
        onPrimaryContainer = Color(0xFFF5F5FF),
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = FluxTypography,
    ) {
        // The old ripple flashed near-white over the dark glass and read as a
        // "white hitbox". Press feedback is now scale-only, so both the
        // foundation and Material ripples stay transparent.
        CompositionLocalProvider(
            LocalIndication provides ripple(color = Color.Transparent),
            LocalRippleConfiguration provides RippleConfiguration(color = Color.Transparent),
            content = content,
        )
    }
}

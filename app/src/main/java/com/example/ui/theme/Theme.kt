package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ElectricLimeDarkColorScheme = darkColorScheme(
    primary = PrimaryLime,
    onPrimary = TextOnLime,
    primaryContainer = SurfaceElevated,
    onPrimaryContainer = PrimaryLimeBright,
    inversePrimary = PrimaryLimeDark,
    secondary = SecondaryCyan,
    onSecondary = BgPrimary,
    secondaryContainer = InfoContainer,
    onSecondaryContainer = SecondaryCyan,
    tertiary = SemanticWarning,
    onTertiary = BgPrimary,
    tertiaryContainer = WarningContainer,
    onTertiaryContainer = SemanticWarning,
    error = SemanticDanger,
    onError = BgPrimary,
    errorContainer = DangerContainer,
    onErrorContainer = SemanticDanger,
    background = BgPrimary,
    onBackground = TextPrimary,
    surface = SurfacePrimary,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceSecondary,
    onSurfaceVariant = TextSecondary,
    surfaceTint = PrimaryLime,
    inverseSurface = TextPrimary,
    inverseOnSurface = TextOnLime,
    surfaceDim = BgPrimary,
    surfaceBright = SurfaceElevated,
    surfaceContainerLowest = SurfaceLowest,
    surfaceContainerLow = BgSecondary,
    surfaceContainer = SurfacePrimary,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceElevated,
    outline = BorderPrimary,
    outlineVariant = BorderSecondary,
    scrim = Color(0xCC000000)
)

val MessShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MessManagerTheme(
    darkTheme: Boolean = true, // Force Premium Dark theme by default as per design system
    isBangla: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = ElectricLimeDarkColorScheme
    val typography = if (isBangla) MessTypographyBangla else MessTypography

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = MessShapes
    ) {
        CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
            content()
        }
    }
}

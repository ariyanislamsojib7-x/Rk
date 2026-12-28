package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidBlack,
    primaryContainer = CyanDim,
    onPrimaryContainer = CyanSoft,
    secondary = CobaltBlue,
    onSecondary = InkPrimary,
    secondaryContainer = ColorTokens.BlueContainer,
    onSecondaryContainer = BlueSoft,
    tertiary = NeonViolet,
    onTertiary = InkPrimary,
    tertiaryContainer = ColorTokens.VioletContainer,
    onTertiaryContainer = VioletSoft,
    background = VoidBlack,
    onBackground = InkPrimary,
    surface = DeepObsidian,
    onSurface = InkPrimary,
    surfaceVariant = HudSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = DeepObsidian,
    surfaceContainer = HudSurface,
    surfaceContainerHigh = HudSurfaceElevated,
    surfaceContainerHighest = HudSurfaceHighest,
    outline = HudBorder,
    outlineVariant = ColorTokens.SubtleBorder,
    error = StatusCoral,
    onError = VoidBlack,
    errorContainer = ColorTokens.ErrorContainer,
    onErrorContainer = StatusCoral
)

private object ColorTokens {
    val BlueContainer = androidx.compose.ui.graphics.Color(0xFF102A5C)
    val VioletContainer = androidx.compose.ui.graphics.Color(0xFF281B54)
    val SubtleBorder = androidx.compose.ui.graphics.Color(0xFF132645)
    val ErrorContainer = androidx.compose.ui.graphics.Color(0xFF3E1220)
}

val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisUltimateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}

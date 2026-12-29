package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemeId(
    val title: String,
    val subtitle: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long,
    val bgHex: Long,
    val surfaceHex: Long,
    val elevatedHex: Long,
    val borderHex: Long
) {
    MIDNIGHT_BLUE(
        title = "Midnight Blue",
        subtitle = "The original deep navy with neon blue",
        primaryHex = 0xFF38BDF8,
        secondaryHex = 0xFF6366F1,
        tertiaryHex = 0xFF8B5CF6,
        bgHex = 0xFF060B18,
        surfaceHex = 0xFF0D1730,
        elevatedHex = 0xFF142347,
        borderHex = 0xFF213A6E
    ),
    ROSE_BLOSSOM(
        title = "Rose Blossom",
        subtitle = "Deep plum with soft pink and violet glow",
        primaryHex = 0xFFF472B6,
        secondaryHex = 0xFFEC4899,
        tertiaryHex = 0xFFC084FC,
        bgHex = 0xFF140712,
        surfaceHex = 0xFF241022,
        elevatedHex = 0xFF321730,
        borderHex = 0xFF532850
    ),
    EMERALD_NIGHT(
        title = "Emerald Night",
        subtitle = "Dark forest green with fresh mint accents",
        primaryHex = 0xFF34D399,
        secondaryHex = 0xFF10B981,
        tertiaryHex = 0xFFA7F3D0,
        bgHex = 0xFF05120E,
        surfaceHex = 0xFF0C221B,
        elevatedHex = 0xFF133329,
        borderHex = 0xFF205242
    ),
    AURORA_GALAXY(
        title = "Aurora Galaxy",
        subtitle = "Deep violet night with electric blue glow",
        primaryHex = 0xFFA78BFA,
        secondaryHex = 0xFF38BDF8,
        tertiaryHex = 0xFFF472B6,
        bgHex = 0xFF0A061A,
        surfaceHex = 0xFF171033,
        elevatedHex = 0xFF22184A,
        borderHex = 0xFF3B2B78
    );

    val primaryColor: Color get() = Color(primaryHex)
    val secondaryColor: Color get() = Color(secondaryHex)
    val tertiaryColor: Color get() = Color(tertiaryHex)
    val bgColor: Color get() = Color(bgHex)
    val surfaceColor: Color get() = Color(surfaceHex)
    val elevatedColor: Color get() = Color(elevatedHex)
    val borderColor: Color get() = Color(borderHex)
}

private fun schemeForTheme(themeId: AppThemeId): ColorScheme {
    val bg = themeId.bgColor
    val surf = themeId.surfaceColor
    val elev = themeId.elevatedColor
    val border = themeId.borderColor
    val primary = themeId.primaryColor
    val secondary = themeId.secondaryColor
    val tertiary = themeId.tertiaryColor
    return darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF050811),
        primaryContainer = secondary.copy(alpha = 0.28f),
        onPrimaryContainer = Color(0xFFF3F8FF),
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = elev,
        onSecondaryContainer = Color(0xFFEAF6FF),
        tertiary = tertiary,
        onTertiary = Color(0xFF090612),
        tertiaryContainer = tertiary.copy(alpha = 0.22f),
        onTertiaryContainer = Color(0xFFF6EEFF),
        background = bg,
        onBackground = Color(0xFFF0F4FF),
        surface = surf,
        onSurface = Color(0xFFF0F4FF),
        surfaceVariant = elev,
        onSurfaceVariant = Color(0xFF9FB0D1),
        surfaceContainerLowest = bg,
        surfaceContainerLow = surf,
        surfaceContainer = surf,
        surfaceContainerHigh = elev,
        surfaceContainerHighest = border,
        outline = border,
        outlineVariant = border.copy(alpha = 0.55f),
        error = StatusCoral,
        onError = Color(0xFF040812),
        errorContainer = Color(0xFF3E1220),
        onErrorContainer = StatusCoral
    )
}

enum class AppAppearanceMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

private fun lightSchemeForTheme(themeId: AppThemeId): ColorScheme {
    val primary = when (themeId) {
        AppThemeId.MIDNIGHT_BLUE -> Color(0xFF0284C7)
        AppThemeId.ROSE_BLOSSOM -> Color(0xFFDB2777)
        AppThemeId.EMERALD_NIGHT -> Color(0xFF059669)
        AppThemeId.AURORA_GALAXY -> Color(0xFF6D28D9)
    }
    val secondary = when (themeId) {
        AppThemeId.MIDNIGHT_BLUE -> Color(0xFF4F46E5)
        AppThemeId.ROSE_BLOSSOM -> Color(0xFF9333EA)
        AppThemeId.EMERALD_NIGHT -> Color(0xFF0D9488)
        AppThemeId.AURORA_GALAXY -> Color(0xFF0284C7)
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primary.copy(alpha = 0.14f),
        onPrimaryContainer = Color(0xFF1A1038),
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE8EDFF),
        onSecondaryContainer = Color(0xFF121833),
        tertiary = Color(0xFFC026D3),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFCE7F3),
        onTertiaryContainer = Color(0xFF3A0D32),
        background = Color(0xFFF5F6FF),
        onBackground = Color(0xFF12142B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF12142B),
        surfaceVariant = Color(0xFFEBEEFA),
        onSurfaceVariant = Color(0xFF4B5578),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F8FF),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFECEFFA),
        surfaceContainerHighest = Color(0xFFDEE3F6),
        outline = Color(0xFFCDD4EB),
        outlineVariant = Color(0xFFE0E4F3),
        error = Color(0xFFDC2626),
        onError = Color.White,
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D)
    )
}

val JarvisShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisUltimateTheme(
    themeId: AppThemeId = AppThemeId.AURORA_GALAXY,
    appearanceMode: AppAppearanceMode = AppAppearanceMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (appearanceMode) {
        AppAppearanceMode.DARK -> true
        AppAppearanceMode.LIGHT -> false
        AppAppearanceMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = if (useDark) schemeForTheme(themeId) else lightSchemeForTheme(themeId)
    MaterialTheme(
        colorScheme = scheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}

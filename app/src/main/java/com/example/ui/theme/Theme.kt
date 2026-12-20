package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.models.ThemeMode

private val KazisDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = DeepRoyalPurple,
    onPrimaryContainer = SoftLilac,
    secondary = LuminousAmethyst,
    onSecondary = ObsidianBlack,
    secondaryContainer = ObsidianCardHigh,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = CyberCyan,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = Color(0xFF2B2247),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF221B3A),
    error = RoseError,
    onError = Color(0xFF2D0A12)
)

private val KazisLightColorScheme = lightColorScheme(
    primary = LightPrimaryPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF3B0764),
    secondary = LightAccentViolet,
    onSecondary = Color.White,
    secondaryContainer = AlabasterCardHigh,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = TextPrimaryLight,
    surface = AlabasterSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = AlabasterCard,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = AlabasterBg,
    surfaceContainer = AlabasterCard,
    surfaceContainerHigh = AlabasterCardHigh,
    surfaceContainerHighest = Color(0xFFDDD2F5),
    outline = AlabasterOutline,
    outlineVariant = Color(0xFFE5DCF7),
    error = Color(0xFFE11D48),
    onError = Color.White
)

private val KazisShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KazisTubeTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (useDark) KazisDarkColorScheme else KazisLightColorScheme,
        typography = KazisTypography,
        shapes = KazisShapes,
        content = content
    )
}

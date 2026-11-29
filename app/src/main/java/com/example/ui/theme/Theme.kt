package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = CyberTealSecondary,
    onSecondary = CyberTealOnSecondary,
    secondaryContainer = CyberTealContainer,
    onSecondaryContainer = CyberTealOnContainer,
    tertiary = AmberTertiary,
    onTertiary = AmberOnTertiary,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    background = ObsidianBg,
    onBackground = DarkOnSurface,
    surface = ObsidianSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = DarkOutline,
    error = ErrorCrimson,
    errorContainer = ErrorContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = JadePrimary,
    onPrimary = JadeOnPrimary,
    primaryContainer = JadeContainer,
    onPrimaryContainer = JadeOnContainer,
    secondary = SlateTealSecondary,
    onSecondary = SlateTealOnSecondary,
    secondaryContainer = SlateTealContainer,
    onSecondaryContainer = SlateTealOnContainer,
    tertiary = OchreTertiary,
    onTertiary = OchreOnTertiary,
    tertiaryContainer = OchreContainer,
    onTertiaryContainer = OchreOnContainer,
    background = AlabasterBg,
    onBackground = LightOnSurface,
    surface = AlabasterSurface,
    onSurface = LightOnSurface,
    surfaceVariant = AlabasterSurfaceHigh,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = AlabasterSurface,
    surfaceContainer = AlabasterSurfaceHigh,
    surfaceContainerHigh = AlabasterSurfaceHighest,
    outline = LightOutline,
    error = ErrorCrimson,
    errorContainer = ErrorContainerLight
)

val NqShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NqAgentTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = NqShapes,
        content = content
    )
}

package com.example.communitycare.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = PaletteInkLight,
    onPrimary = Color.White,
    primaryContainer = PaletteHairlineLight,
    onPrimaryContainer = PaletteInkLight,
    secondary = PaletteSecondaryTextLight,
    onSecondary = Color.White,
    secondaryContainer = PaletteHairlineLight,
    onSecondaryContainer = PaletteInkLight,
    tertiary = PaletteInkLight,
    onTertiary = Color.White,
    tertiaryContainer = PaletteHairlineLight,
    onTertiaryContainer = PaletteInkLight,
    background = PaletteBackgroundLight,
    onBackground = PaletteInkLight,
    surface = PaletteSurfaceLight,
    onSurface = PaletteInkLight,
    surfaceVariant = PaletteSurfaceLight,
    onSurfaceVariant = PaletteSecondaryTextLight,
    outline = PaletteInputBorderLight,
    outlineVariant = PaletteHairlineLight,
    error = PaletteErrorLight,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = PaletteInkDark,
    onPrimary = Color(0xFF111111),
    primaryContainer = PaletteHairlineDark,
    onPrimaryContainer = PaletteInkDark,
    secondary = PaletteSecondaryTextDark,
    onSecondary = Color.Black,
    secondaryContainer = PaletteHairlineDark,
    onSecondaryContainer = PaletteInkDark,
    tertiary = PaletteInkDark,
    onTertiary = Color.Black,
    tertiaryContainer = PaletteHairlineDark,
    onTertiaryContainer = PaletteInkDark,
    background = PaletteBackgroundDark,
    onBackground = PaletteInkDark,
    surface = PaletteSurfaceDark,
    onSurface = PaletteInkDark,
    surfaceVariant = PaletteSurfaceDark,
    onSurfaceVariant = PaletteSecondaryTextDark,
    outline = PaletteInputBorderDark,
    outlineVariant = PaletteHairlineDark,
    error = PaletteErrorDark,
    onError = Color.Black
)

@Composable
fun CommunityCareTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}

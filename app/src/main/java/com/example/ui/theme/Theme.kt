package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = ChakraBlueLight,
    onPrimary = Color(0xFF0A1E47),
    primaryContainer = Color(0xFF1B3366),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = SaffronBright,
    onSecondary = Color(0xFF331100),
    secondaryContainer = Color(0xFF3B1F0E),
    onSecondaryContainer = Color(0xFFFFD8C2),
    tertiary = IndiaGreenBright,
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF103820),
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1E293D),
    error = ErrorRedDark,
    onError = Color(0xFF450A0A)
)

private val LightColorScheme = lightColorScheme(
    primary = ChakraNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1EAFC),
    onPrimaryContainer = Color(0xFF0B2252),
    secondary = SaffronPrimary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEDE3),
    onSecondaryContainer = Color(0xFF6B2400),
    tertiary = IndiaGreen,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE2F6E5),
    onTertiaryContainer = Color(0xFF084203),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceHigh,
    outline = LightOutline,
    outlineVariant = Color(0xFFE5EAF3),
    error = ErrorRed,
    onError = Color.White
)

@Composable
fun ShivamIaioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

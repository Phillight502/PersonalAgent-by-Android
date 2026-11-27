package org.example.personalagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    primaryContainer = CoralLight,
    onPrimaryContainer = Color(0xFF5A2A18),
    secondary = WarmBrown,
    onSecondary = Color.White,
    secondaryContainer = WarmBrownLight,
    onSecondaryContainer = Ink,
    tertiary = WarmBrown,
    onTertiary = Color.White,
    tertiaryContainer = WarmBrownLight,
    onTertiaryContainer = Ink,
    background = Cream,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = CreamVariant,
    onSurfaceVariant = Muted,
    surfaceTint = Coral,
    outline = OutlineWarm,
    outlineVariant = OutlineSoft,
    error = DeleteRed,
    onError = Color.White,
    errorContainer = DeleteLight,
    onErrorContainer = Color(0xFF410E0B)
)

@Composable
fun PersonalAgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
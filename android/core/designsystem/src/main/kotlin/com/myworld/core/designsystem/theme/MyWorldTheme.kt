package com.myworld.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RosePrimary = Color(0xFFC85A78)
private val RoseOnPrimary = Color(0xFFFFFFFF)
private val RosePrimaryContainer = Color(0xFFFFD9E2)
private val RoseOnPrimaryContainer = Color(0xFF3E001A)
private val WarmCreamBackground = Color(0xFFFFF8F7)
private val WarmSurface = Color(0xFFFFFBFA)
private val WarmText = Color(0xFF22191C)

private val DarkRosePrimary = Color(0xFFFFB1C4)
private val DarkRoseOnPrimary = Color(0xFF5D112C)
private val DarkRoseContainer = Color(0xFF7B2945)
private val DarkBackground = Color(0xFF191114)
private val DarkSurface = Color(0xFF22181B)
private val DarkText = Color(0xFFF0DEE2)

private val LightColors = lightColorScheme(
    primary = RosePrimary,
    onPrimary = RoseOnPrimary,
    primaryContainer = RosePrimaryContainer,
    onPrimaryContainer = RoseOnPrimaryContainer,
    background = WarmCreamBackground,
    onBackground = WarmText,
    surface = WarmSurface,
    onSurface = WarmText,
)

private val DarkColors = darkColorScheme(
    primary = DarkRosePrimary,
    onPrimary = DarkRoseOnPrimary,
    primaryContainer = DarkRoseContainer,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
)

@Composable
fun MyWorldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

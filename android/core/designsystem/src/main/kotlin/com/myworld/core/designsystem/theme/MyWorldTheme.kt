package com.myworld.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val RosePrimary = Color(0xFFC85A78)
private val RoseOnPrimary = Color(0xFFFFFFFF)
private val RosePrimaryContainer = Color(0xFFFFD9E2)
private val RoseOnPrimaryContainer = Color(0xFF3E001A)
private val CoralSecondary = Color(0xFF8C4E5D)
private val CoralSecondaryContainer = Color(0xFFFFECEF)
private val GoldTertiary = Color(0xFF8E633A)
private val GoldTertiaryContainer = Color(0xFFFFE6CE)
private val WarmCreamBackground = Color(0xFFFFF8F7)
private val WarmSurface = Color(0xFFFFFBFA)
private val WarmSurfaceVariant = Color(0xFFF6E7EB)
private val WarmText = Color(0xFF22191C)
private val WarmMutedText = Color(0xFF6B535A)
private val WarmOutlineVariant = Color(0xFFE7CED5)

private val DarkRosePrimary = Color(0xFFFFB1C4)
private val DarkRoseOnPrimary = Color(0xFF5D112C)
private val DarkRoseContainer = Color(0xFF7B2945)
private val DarkCoralSecondary = Color(0xFFE8B7C2)
private val DarkCoralSecondaryContainer = Color(0xFF472730)
private val DarkGoldTertiary = Color(0xFFF0C398)
private val DarkGoldTertiaryContainer = Color(0xFF563B22)
private val DarkBackground = Color(0xFF191114)
private val DarkSurface = Color(0xFF22181B)
private val DarkSurfaceVariant = Color(0xFF312328)
private val DarkText = Color(0xFFF0DEE2)
private val DarkMutedText = Color(0xFFC7AEB5)
private val DarkOutlineVariant = Color(0xFF4B373E)

private val LightColors = lightColorScheme(
    primary = RosePrimary,
    onPrimary = RoseOnPrimary,
    primaryContainer = RosePrimaryContainer,
    onPrimaryContainer = RoseOnPrimaryContainer,
    secondary = CoralSecondary,
    secondaryContainer = CoralSecondaryContainer,
    tertiary = GoldTertiary,
    tertiaryContainer = GoldTertiaryContainer,
    background = WarmCreamBackground,
    onBackground = WarmText,
    surface = WarmSurface,
    onSurface = WarmText,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = WarmMutedText,
    outlineVariant = WarmOutlineVariant,
)

private val DarkColors = darkColorScheme(
    primary = DarkRosePrimary,
    onPrimary = DarkRoseOnPrimary,
    primaryContainer = DarkRoseContainer,
    secondary = DarkCoralSecondary,
    secondaryContainer = DarkCoralSecondaryContainer,
    tertiary = DarkGoldTertiary,
    tertiaryContainer = DarkGoldTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMutedText,
    outlineVariant = DarkOutlineVariant,
)

val MyWorldTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

val MyWorldShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MyWorldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MyWorldTypography,
        shapes = MyWorldShapes,
        content = content,
    )
}

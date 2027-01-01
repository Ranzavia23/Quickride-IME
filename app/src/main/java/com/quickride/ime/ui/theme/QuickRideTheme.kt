package com.quickride.ime.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class QuickRideSemanticColors(
    val statusActiveContainer: Color,
    val statusActiveContent: Color,
    val statusWarningContainer: Color,
    val statusWarningContent: Color,
    val statusInactiveContainer: Color,
    val statusInactiveContent: Color,
    val strongRule: Color,
    val subtleRule: Color,
    val controlBorder: Color,
    val mutedSurface: Color,
)

private val LightSemanticColors = QuickRideSemanticColors(
    statusActiveContainer = Color(0xFFE2F2E9),
    statusActiveContent = Color(0xFF09472B),
    statusWarningContainer = Color(0xFFFEF3DC),
    statusWarningContent = Color(0xFF7A4100),
    statusInactiveContainer = Color(0xFFFDECEB),
    statusInactiveContent = Color(0xFF8A150D),
    strongRule = Color(0xFF111111),
    subtleRule = Color(0xFFD0CEC6),
    controlBorder = Color(0xFF6E6C66),
    mutedSurface = Color(0xFFECEAE3),
)

private val DarkSemanticColors = QuickRideSemanticColors(
    statusActiveContainer = Color(0xFF103324),
    statusActiveContent = Color(0xFFA7F3D0),
    statusWarningContainer = Color(0xFF36260B),
    statusWarningContent = Color(0xFFFDE68A),
    statusInactiveContainer = Color(0xFF3B1518),
    statusInactiveContent = Color(0xFFFECACA),
    strongRule = Color(0xFFF5F5F0),
    subtleRule = Color(0xFF3A404C),
    controlBorder = Color(0xFF7A8291),
    mutedSurface = Color(0xFF22262E),
)

val LocalQuickRideColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0B5D38),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2F2E9),
    onPrimaryContainer = Color(0xFF09472B),
    secondary = Color(0xFF262623),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F6F2),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFECEAE3),
    onSurfaceVariant = Color(0xFF474742),
    outline = Color(0xFF6E6C66),
    outlineVariant = Color(0xFFD0CEC6),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDECEB),
    onErrorContainer = Color(0xFF8A150D),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF071F14),
    primaryContainer = Color(0xFF103324),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFFD5D8DF),
    onSecondary = Color(0xFF111317),
    background = Color(0xFF0E1013),
    onBackground = Color(0xFFF5F5F0),
    surface = Color(0xFF171A1F),
    onSurface = Color(0xFFF5F5F0),
    surfaceVariant = Color(0xFF22262E),
    onSurfaceVariant = Color(0xFFB8BCC6),
    outline = Color(0xFF7A8291),
    outlineVariant = Color(0xFF3A404C),
    error = Color(0xFFF87171),
    onError = Color(0xFF2D0A0A),
    errorContainer = Color(0xFF3B1518),
    onErrorContainer = Color(0xFFFECACA),
)

private val QuickRideTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

private val QuickRideShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
)

@Composable
fun QuickRideTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalQuickRideColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = QuickRideTypography,
            shapes = QuickRideShapes,
            content = content,
        )
    }
}

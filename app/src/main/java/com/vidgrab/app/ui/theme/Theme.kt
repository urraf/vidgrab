package com.vidgrab.app.ui.theme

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Single accent. Everything else is neutral ink / paper. */
val Signal = Color(0xFFE8590C)
val SignalDark = Color(0xFFFF7A2F)
val Success = Color(0xFF2F9E44)
val Ink = Color(0xFF111111)

private val LightColors = lightColorScheme(
    primary = Signal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFBE4D6),
    onPrimaryContainer = Color(0xFF3D1500),
    secondary = Ink,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E4DE),
    onSecondaryContainer = Ink,
    tertiary = Ink,
    background = Color(0xFFF4F3EF),
    onBackground = Ink,
    surface = Color(0xFFF4F3EF),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE6E4DE),
    onSurfaceVariant = Color(0xFF6B6A66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDEBE6),
    surfaceContainerHigh = Color(0xFFE6E4DE),
    surfaceContainerHighest = Color(0xFFDDDBD5),
    outline = Color(0xFFC9C7C0),
    outlineVariant = Color(0xFFE2E0DA),
    error = Color(0xFFC92A2A),
)

private val DarkColors = darkColorScheme(
    primary = SignalDark,
    onPrimary = Color(0xFF1A0A00),
    primaryContainer = Color(0xFF3A1E0D),
    onPrimaryContainer = Color(0xFFFFDCC8),
    secondary = Color(0xFFEDEDED),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color(0xFFEDEDED),
    tertiary = Color(0xFFEDEDED),
    background = Color(0xFF0E0E0E),
    onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF0E0E0E),
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF242424),
    onSurfaceVariant = Color(0xFF9A9A9A),
    surfaceContainerLowest = Color(0xFF0A0A0A),
    surfaceContainerLow = Color(0xFF171717),
    surfaceContainer = Color(0xFF1C1C1C),
    surfaceContainerHigh = Color(0xFF232323),
    surfaceContainerHighest = Color(0xFF2B2B2B),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF262626),
    error = Color(0xFFFF6B6B),
)

private val AppTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Numbers, sizes, speeds: monospace reads like a tool, and doesn't jitter while updating. */
val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, letterSpacing = 0.sp)
val BadgeText = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)

@Composable
fun VidGrabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(6.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(14.dp),
        ),
        content = content,
    )
}

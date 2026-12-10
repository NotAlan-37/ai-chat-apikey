package com.damar.aichat

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Palet terang
val AiBg = Color(0xFFF6F6F4)
val AiSurface = Color(0xFFFFFFFF)
val AiSurface2 = Color(0xFFEDEDEA)
val AiSurface3 = Color(0xFFE3E3DF)
val AiInk = Color(0xFF15161A)
val AiInk2 = Color(0xFF3C3F46)
val AiMuted = Color(0xFF6B7280)
val AiAccent = Color(0xFF4263EB)
val AiAccentInk = Color(0xFF2E48C0)
val AiAccentSoft = Color(0xFFE9EDFF)
val AiHair = Color(0xFFE4E4DF)
val AiCodeBg = Color(0xFF1B1C21)
val AiCodeInk = Color(0xFFE9EAEE)
val AiCodeMuted = Color(0xFF9BA0AB)
val AiErrorBg = Color(0xFFFDECEA)
val AiErrorInk = Color(0xFFB3261E)
val AiOkBg = Color(0xFFE8F5E9)
val AiOkInk = Color(0xFF1B6B2E)
val AiWarnBg = Color(0xFFFFF6E5)
val AiWarnInk = Color(0xFF8A5A00)

// Palet gelap
val AiBgD = Color(0xFF121316)
val AiSurfaceD = Color(0xFF1B1D22)
val AiSurface2D = Color(0xFF26282F)
val AiSurface3D = Color(0xFF32353D)
val AiInkD = Color(0xFFF2F3F5)
val AiInk2D = Color(0xFFC9CCD3)
val AiMutedD = Color(0xFF9BA1AC)
val AiAccentD = Color(0xFF8BA0FF)
val AiAccentInkD = Color(0xFFB9C6FF)
val AiAccentSoftD = Color(0xFF232838)
val AiHairD = Color(0xFF2C2F36)
val AiErrorBgD = Color(0xFF3A1E1B)
val AiErrorInkD = Color(0xFFFFB4AB)
val AiOkBgD = Color(0xFF17301C)
val AiOkInkD = Color(0xFF9BE2A8)

private val LightScheme = lightColorScheme(
    primary = AiAccent,
    onPrimary = Color.White,
    primaryContainer = AiAccentSoft,
    onPrimaryContainer = AiAccentInk,
    background = AiBg,
    onBackground = AiInk,
    surface = AiSurface,
    onSurface = AiInk,
    surfaceVariant = AiSurface2,
    onSurfaceVariant = AiInk2,
    outline = AiHair,
    error = AiErrorInk,
    errorContainer = AiErrorBg,
    onErrorContainer = AiErrorInk
)

private val DarkScheme = darkColorScheme(
    primary = AiAccentD,
    onPrimary = Color(0xFF0B1020),
    primaryContainer = AiAccentSoftD,
    onPrimaryContainer = AiAccentInkD,
    background = AiBgD,
    onBackground = AiInkD,
    surface = AiSurfaceD,
    onSurface = AiInkD,
    surfaceVariant = AiSurface2D,
    onSurfaceVariant = AiInk2D,
    outline = AiHairD,
    error = AiErrorInkD,
    errorContainer = AiErrorBgD,
    onErrorContainer = AiErrorInkD
)

val AiTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 31.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 21.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp
    )
)

@Composable
fun AiTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = AiTypography,
        content = content
    )
}
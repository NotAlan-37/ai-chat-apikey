package project.alan.aichat

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class AiPalette(
    val dark: Boolean,
    val bg: Color,
    val bg2: Color,
    val surface: Color,
    val fill: Color,
    val fill2: Color,
    val ink: Color,
    val ink2: Color,
    val muted: Color,
    val hair: Color,
    val accent: Color,
    val accentInk: Color,
    val accentSoft: Color,
    val ok: Color,
    val okBg: Color,
    val err: Color,
    val errBg: Color,
    val codeBg: Color,
    val codeInk: Color,
    val codeMuted: Color,
    val bubble: Color,
    val brand: Color,
    val glow: Color
)

val AiCodeBg = Color(0xFF0F172A)

val AiLight = AiPalette(
    dark = false,
    bg = Color(0xFFFFFFFF),
    bg2 = Color(0xFFF8F9FA),
    surface = Color(0xFFFFFFFF),
    fill = Color(0xFFF3F4F6),
    fill2 = Color(0xFFE5E7EB),
    ink = Color(0xFF111827),
    ink2 = Color(0xFF374151),
    muted = Color(0xFF6B7280),
    hair = Color(0xFFE5E7EB),
    accent = Color(0xFF2563EB),
    accentInk = Color(0xFF1D4ED8),
    accentSoft = Color(0xFFEFF6FF),
    ok = Color(0xFF16A34A),
    okBg = Color(0xFFECFDF3),
    err = Color(0xFFB91C1C),
    errBg = Color(0xFFFEF2F2),
    codeBg = Color(0xFF0F172A),
    codeInk = Color(0xFFE5E7EB),
    codeMuted = Color(0xFF94A3B8),
    bubble = Color(0xFFF1F3F5),
    brand = Color(0xFF0077FF),
    glow = Color(0x382563EB)
)

val AiDark = AiPalette(
    dark = true,
    bg = Color(0xFF0B0F17),
    bg2 = Color(0xFF0F1520),
    surface = Color(0xFF111827),
    fill = Color(0xFF1F2937),
    fill2 = Color(0xFF374151),
    ink = Color(0xFFF9FAFB),
    ink2 = Color(0xFFD1D5DB),
    muted = Color(0xFF9CA3AF),
    hair = Color(0xFF263244),
    accent = Color(0xFF3B82F6),
    accentInk = Color(0xFF93C5FD),
    accentSoft = Color(0xFF172554),
    ok = Color(0xFF4ADE80),
    okBg = Color(0xFF052E16),
    err = Color(0xFFFCA5A5),
    errBg = Color(0xFF450A0A),
    codeBg = Color(0xFF0B1020),
    codeInk = Color(0xFFE5E7EB),
    codeMuted = Color(0xFF94A3B8),
    bubble = Color(0xFF1F2937),
    brand = Color(0xFF0077FF),
    glow = Color(0x553B82F6)
)

val LocalAiPalette = staticCompositionLocalOf { AiLight }

@Composable
fun ai(): AiPalette = LocalAiPalette.current

private fun schemeOf(p: AiPalette) = if (p.dark) {
    darkColorScheme(
        primary = p.accent,
        onPrimary = Color.White,
        primaryContainer = p.accentSoft,
        onPrimaryContainer = p.accentInk,
        background = p.bg,
        onBackground = p.ink,
        surface = p.surface,
        onSurface = p.ink,
        surfaceVariant = p.fill,
        onSurfaceVariant = p.muted,
        outline = p.hair,
        outlineVariant = p.hair,
        error = p.err,
        errorContainer = p.errBg,
        onErrorContainer = p.err
    )
} else {
    lightColorScheme(
        primary = p.accent,
        onPrimary = Color.White,
        primaryContainer = p.accentSoft,
        onPrimaryContainer = p.accentInk,
        background = p.bg,
        onBackground = p.ink,
        surface = p.surface,
        onSurface = p.ink,
        surfaceVariant = p.fill,
        onSurfaceVariant = p.muted,
        outline = p.hair,
        outlineVariant = p.hair,
        error = p.err,
        errorContainer = p.errBg,
        onErrorContainer = p.err
    )
}

val AiTypography = Typography(
    headlineSmall = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.2.sp, lineHeight = 24.6.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
)

@Composable
fun AiTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) AiDark else AiLight
    CompositionLocalProvider(LocalAiPalette provides p) {
        MaterialTheme(colorScheme = schemeOf(p), typography = AiTypography, content = content)
    }
}

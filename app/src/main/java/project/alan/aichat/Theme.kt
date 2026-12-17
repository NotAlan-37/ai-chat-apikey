package project.alan.aichat

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Ketiga font di bawah adalah variable font dengan sumbu wght bawaan 400.
 * Parameter weight pada Font() hanya dipakai untuk mencocokkan slot, bukan mengubah
 * sumbu variable font — tanpa variationSettings semua teks jatuh ke Regular.
 */
@OptIn(ExperimentalTextApi::class)
private fun vf(resId: Int, weight: FontWeight) = Font(
    resId = resId,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private fun variableFamily(resId: Int) = FontFamily(
    vf(resId, FontWeight.Normal),
    vf(resId, FontWeight.Medium),
    vf(resId, FontWeight.SemiBold),
    vf(resId, FontWeight.Bold)
)

/** Font stack dari guide: Plus Jakarta Sans untuk display, Inter untuk UI, JetBrains Mono untuk kode. */
object AiFonts {
    val display = variableFamily(R.font.plus_jakarta_sans)
    val body = variableFamily(R.font.inter)
    val mono = variableFamily(R.font.jetbrains_mono)
}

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
    val glow: Color,
    val plasma: Color,
    val plasmaBlue: Color,
    val plasmaPurple: Color,
    val blush: Color,
    val plasmaPink: Color
)

val AiCodeBg = Color(0xFF0F172A)

val AiLight = AiPalette(
    dark = false,
    bg = Color(0xFFF9F9FB),
    bg2 = Color(0xFFF9F9FB),
    surface = Color(0xFFFFFFFF),
    fill = Color(0xFFF3F4F6),
    fill2 = Color(0xFFE5E7EB),
    ink = Color(0xFF0F172A),
    ink2 = Color(0xFF334155),
    muted = Color(0xFF64748B),
    hair = Color(0xFFE2E8F0),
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
    bubble = Color(0xFFF4F4F6),
    brand = Color(0xFF2563EB),
    glow = Color(0x382563EB),
    plasma = Color(0xFF7C3AED),
    plasmaBlue = Color(0xFF3B82F6),
    plasmaPurple = Color(0xFF9333EA),
    blush = Color(0xFFFCE7F3),
    plasmaPink = Color(0xFFF5D0FE)
)

val AiDark = AiPalette(
    dark = true,
    bg = Color(0xFF0B0F17),
    bg2 = Color(0xFF0B0F17),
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
    brand = Color(0xFF2563EB),
    glow = Color(0x553B82F6),
    plasma = Color(0xFF7C3AED),
    plasmaBlue = Color(0xFF3B82F6),
    plasmaPurple = Color(0xFF9333EA),
    blush = Color(0xFF3B1029),
    plasmaPink = Color(0xFF5B2168)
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
    headlineSmall = TextStyle(
        fontFamily = AiFonts.display, fontSize = 30.sp, lineHeight = 36.sp,
        fontWeight = FontWeight.Bold, letterSpacing = (-0.75).sp
    ),
    titleLarge = TextStyle(
        fontFamily = AiFonts.display, fontSize = 20.sp, lineHeight = 26.sp,
        fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = AiFonts.body, fontSize = 16.sp, lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontFamily = AiFonts.body, fontSize = 15.sp, lineHeight = 24.3.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontFamily = AiFonts.body, fontSize = 14.sp, lineHeight = 22.sp
    ),
    labelLarge = TextStyle(
        fontFamily = AiFonts.body, fontSize = 15.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelSmall = TextStyle(
        fontFamily = AiFonts.mono, fontSize = 11.sp, lineHeight = 15.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp
    )
)

@Composable
fun AiTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) AiDark else AiLight
    CompositionLocalProvider(LocalAiPalette provides p, LocalTextStyle provides AiTypography.bodyLarge) {
        MaterialTheme(colorScheme = schemeOf(p), typography = AiTypography, content = content)
    }
}

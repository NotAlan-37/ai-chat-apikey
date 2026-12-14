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
    val bubble: Color
)

val AiCodeBg = Color(0xFF131519)

val AiLight = AiPalette(
    dark = false,
    bg = Color(0xFFFFFFFF),
    bg2 = Color(0xFFF5F6F8),
    surface = Color(0xFFFFFFFF),
    fill = Color(0xFFF1F2F5),
    fill2 = Color(0xFFE7E8EC),
    ink = Color(0xFF0B0C10),
    ink2 = Color(0xFF33373E),
    muted = Color(0xFF787E88),
    hair = Color(0xFFECEDEF),
    accent = Color(0xFF2F6BF6),
    accentInk = Color(0xFF1C4ED8),
    accentSoft = Color(0xFFEDF2FF),
    ok = Color(0xFF11703D),
    okBg = Color(0xFFE6F5EC),
    err = Color(0xFFC1392C),
    errBg = Color(0xFFFBEEEC),
    codeBg = Color(0xFF131519),
    codeInk = Color(0xFFE7E9EE),
    codeMuted = Color(0xFF8B92A0),
    bubble = Color(0xFFF1F2F5)
)

val AiDark = AiPalette(
    dark = true,
    bg = Color(0xFF0B0C0F),
    bg2 = Color(0xFF101114),
    surface = Color(0xFF16181D),
    fill = Color(0xFF1E2026),
    fill2 = Color(0xFF282B33),
    ink = Color(0xFFF2F3F6),
    ink2 = Color(0xFFC6CAD2),
    muted = Color(0xFF8C929D),
    hair = Color(0xFF24262C),
    accent = Color(0xFF6E96FF),
    accentInk = Color(0xFFA8BEFF),
    accentSoft = Color(0xFF1B2437),
    ok = Color(0xFF6FD39B),
    okBg = Color(0xFF142A1D),
    err = Color(0xFFFF9A8F),
    errBg = Color(0xFF2E1714),
    codeBg = Color(0xFF12141A),
    codeInk = Color(0xFFE7E9EE),
    codeMuted = Color(0xFF8B92A0),
    bubble = Color(0xFF1E2026)
)

val LocalAiPalette = staticCompositionLocalOf { AiLight }

@Composable
fun ai(): AiPalette = LocalAiPalette.current

private fun schemeOf(p: AiPalette) = if (p.dark) {
    darkColorScheme(
        primary = p.accent,
        onPrimary = Color(0xFF0B1020),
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
    headlineSmall = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.5.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun AiTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) AiDark else AiLight
    CompositionLocalProvider(LocalAiPalette provides p) {
        MaterialTheme(colorScheme = schemeOf(p), typography = AiTypography, content = content)
    }
}

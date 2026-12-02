package com.utkarsh.querii.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.R

val LibronFontFamily = FontFamily(
    Font(R.font.libron_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.libron_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.libron_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.libron_bold_italic, FontWeight.Bold, FontStyle.Italic)
)

@Immutable
data class QueriiColors(
    val id: String,
    val label: String,
    val desc: String,
    val isDark: Boolean,
    val bgBase: Color,
    val bgSurface: Color,
    val bgMuted: Color,
    val bgSidebar: Color,
    val border: Color,
    val borderLight: Color,
    val textHead: Color,
    val textBody: Color,
    val textMid: Color,
    val textDim: Color,
    val textInv: Color,
    val accent: Color,
    val accentHover: Color,
    val accentBg: Color,
    val ok: Color,
    val okBg: Color,
    val warn: Color,
    val warnBg: Color,
    val danger: Color,
    val dangerBg: Color,
    val navbarBg: Color,
    val navbarText: Color,
    val navbarTextDim: Color,
    val tableRowAlt: Color,
    val purple: Color = Color(0xFF8B5CF6)
)

object QueriiThemes {
    val mono = QueriiColors(
        id = "mono",
        label = "Mono",
        desc = "Clean light grey — default, professional",
        isDark = false,
        bgBase = Color(0xFFF7F7F8),
        bgSurface = Color(0xFFFFFFFF),
        bgMuted = Color(0xFFF0F0F1),
        bgSidebar = Color(0xFFF5F5F6),
        border = Color(0xFFE2E2E4),
        borderLight = Color(0xFFEBEBEC),
        textHead = Color(0xFF0F0F12),
        textBody = Color(0xFF2A2A2F),
        textMid = Color(0xFF6B6B72),
        textDim = Color(0xFFA0A0A6),
        textInv = Color(0xFFFFFFFF),
        accent = Color(0xFF2563EB),
        accentHover = Color(0xFF1D4ED8),
        accentBg = Color(0xFFEFF6FF),
        ok = Color(0xFF16A34A),
        okBg = Color(0xFFF0FDF4),
        warn = Color(0xFFD97706),
        warnBg = Color(0xFFFFFBEB),
        danger = Color(0xFFDC2626),
        dangerBg = Color(0xFFFEF2F2),
        navbarBg = Color(0xFFFFFFFF),
        navbarText = Color(0xFF0F0F12),
        navbarTextDim = Color(0xFFA0A0A6),
        tableRowAlt = Color(0xFFF2F2F4)
    )

    val professional = QueriiColors(
        id = "professional",
        label = "Professional",
        desc = "Deep executive navy with blue accents",
        isDark = true,
        bgBase = Color(0xFF0B0F19),
        bgSurface = Color(0xFF111827),
        bgMuted = Color(0xFF172033),
        bgSidebar = Color(0xFF0E1422),
        border = Color(0xFF1E293B),
        borderLight = Color(0xFF172033),
        textHead = Color(0xFFF8FAFC),
        textBody = Color(0xFFE2E8F0),
        textMid = Color(0xFF94A3B8),
        textDim = Color(0xFF64748B),
        textInv = Color(0xFFFFFFFF),
        accent = Color(0xFF3B82F6),
        accentHover = Color(0xFF2563EB),
        accentBg = Color(0x263B82F6),
        ok = Color(0xFF4ADE80),
        okBg = Color(0x1F4ADE80),
        warn = Color(0xFFFBBF24),
        warnBg = Color(0x1FFBBF24),
        danger = Color(0xFFF87171),
        dangerBg = Color(0x1FF87171),
        navbarBg = Color(0xFF0E1526),
        navbarText = Color(0xFFF8FAFC),
        navbarTextDim = Color(0xFF94A3B8),
        tableRowAlt = Color(0xFF0E1526)
    )

    val dark = QueriiColors(
        id = "dark",
        label = "Dark Obsidian",
        desc = "Modern slate dark mode with indigo accents",
        isDark = true,
        bgBase = Color(0xFF0A0E17),
        bgSurface = Color(0xFF131926),
        bgMuted = Color(0xFF1A2233),
        bgSidebar = Color(0xFF0F1420),
        border = Color(0xFF243046),
        borderLight = Color(0xFF1C2637),
        textHead = Color(0xFFF1F5F9),
        textBody = Color(0xFFCBD5E1),
        textMid = Color(0xFF94A3B8),
        textDim = Color(0xFF64748B),
        textInv = Color(0xFFFFFFFF),
        accent = Color(0xFF6366F1),
        accentHover = Color(0xFF4F46E5),
        accentBg = Color(0x296366F1),
        ok = Color(0xFF3FB950),
        okBg = Color(0x1F3FB950),
        warn = Color(0xFFE3B341),
        warnBg = Color(0x1FE3B341),
        danger = Color(0xFFF85149),
        dangerBg = Color(0x1FF85149),
        navbarBg = Color(0xFF0D121C),
        navbarText = Color(0xFFF1F5F9),
        navbarTextDim = Color(0xFF94A3B8),
        tableRowAlt = Color(0xFF101622)
    )

    val light = QueriiColors(
        id = "light",
        label = "Light Blue",
        desc = "Crisp clean daylight with sky blue accents",
        isDark = false,
        bgBase = Color(0xFFF1F5F9),
        bgSurface = Color(0xFFFFFFFF),
        bgMuted = Color(0xFFE2E8F0),
        bgSidebar = Color(0xFFF8FAFC),
        border = Color(0xFFCBD5E1),
        borderLight = Color(0xFFE2E8F0),
        textHead = Color(0xFF0F172A),
        textBody = Color(0xFF1E293B),
        textMid = Color(0xFF475569),
        textDim = Color(0xFF64748B),
        textInv = Color(0xFFFFFFFF),
        accent = Color(0xFF0284C7),
        accentHover = Color(0xFF0369A1),
        accentBg = Color(0xFFE0F2FE),
        ok = Color(0xFF16A34A),
        okBg = Color(0xFFF0FDF4),
        warn = Color(0xFFD97706),
        warnBg = Color(0xFFFFFBEB),
        danger = Color(0xFFDC2626),
        dangerBg = Color(0xFFFEF2F2),
        navbarBg = Color(0xFFFFFFFF),
        navbarText = Color(0xFF0F172A),
        navbarTextDim = Color(0xFF64748B),
        tableRowAlt = Color(0xFFF8FAFC)
    )

    val minimal = QueriiColors(
        id = "minimal",
        label = "Minimalist",
        desc = "Pure monochrome modern light",
        isDark = false,
        bgBase = Color(0xFFFAFAFA),
        bgSurface = Color(0xFFFFFFFF),
        bgMuted = Color(0xFFF4F4F5),
        bgSidebar = Color(0xFFFAFAFA),
        border = Color(0xFFE4E4E7),
        borderLight = Color(0xFFF4F4F5),
        textHead = Color(0xFF09090B),
        textBody = Color(0xFF27272A),
        textMid = Color(0xFF52525B),
        textDim = Color(0xFF71717A),
        textInv = Color(0xFFFFFFFF),
        accent = Color(0xFF18181B),
        accentHover = Color(0xFF27272A),
        accentBg = Color(0xFFF4F4F5),
        ok = Color(0xFF16A34A),
        okBg = Color(0xFFF0FDF4),
        warn = Color(0xFFD97706),
        warnBg = Color(0xFFFFFBEB),
        danger = Color(0xFFDC2626),
        dangerBg = Color(0xFFFEF2F2),
        navbarBg = Color(0xFFFFFFFF),
        navbarText = Color(0xFF09090B),
        navbarTextDim = Color(0xFF71717A),
        tableRowAlt = Color(0xFFFBFBFB)
    )

    val apple = QueriiColors(
        id = "apple",
        label = "Apple Minimal",
        desc = "Glassmorphism, rounded corners, blur",
        isDark = false,
        bgBase = Color(0xFFF5F5F7),
        bgSurface = Color(0xFFFFFFFF),
        bgMuted = Color(0xFFE8E8ED),
        bgSidebar = Color(0xFFF5F5F7),
        border = Color(0xFFD2D2D7),
        borderLight = Color(0xFFE5E5EA),
        textHead = Color(0xFF1D1D1F),
        textBody = Color(0xFF333336),
        textMid = Color(0xFF86868B),
        textDim = Color(0xFF98989D),
        textInv = Color(0xFFFFFFFF),
        accent = Color(0xFF0066CC),
        accentHover = Color(0xFF004C99),
        accentBg = Color(0xFFE5F0FA),
        ok = Color(0xFF34C759),
        okBg = Color(0xFFEAF9ED),
        warn = Color(0xFFFF9F0A),
        warnBg = Color(0xFFFFF5E6),
        danger = Color(0xFFFF3B30),
        dangerBg = Color(0xFFFFEBE9),
        navbarBg = Color(0xEBFFFFFF),
        navbarText = Color(0xFF1D1D1F),
        navbarTextDim = Color(0xFF86868B),
        tableRowAlt = Color(0xFFF0F0F3)
    )

    val accessible = QueriiColors(
        id = "accessible",
        label = "High Contrast",
        desc = "High-contrast dark with vivid yellow accents — WCAG AAA",
        isDark = true,
        bgBase = Color(0xFF000000),
        bgSurface = Color(0xFF0D0D0D),
        bgMuted = Color(0xFF1C1C1C),
        bgSidebar = Color(0xFF050505),
        border = Color(0xFF404040),
        borderLight = Color(0xFF262626),
        textHead = Color(0xFFFFFFFF),
        textBody = Color(0xFFF5F5F5),
        textMid = Color(0xFFE5E5E5),
        textDim = Color(0xFFA3A3A3),
        textInv = Color(0xFF000000), // Zero White-on-Yellow WCAG AAA!
        accent = Color(0xFFFACC15),
        accentHover = Color(0xFFEAB308),
        accentBg = Color(0x33FACC15),
        ok = Color(0xFF22C55E),
        okBg = Color(0x3322C55E),
        warn = Color(0xFFF59E0B),
        warnBg = Color(0x33F59E0B),
        danger = Color(0xFFEF4444),
        dangerBg = Color(0x33EF4444),
        navbarBg = Color(0xFF000000),
        navbarText = Color(0xFFFFFFFF),
        navbarTextDim = Color(0xFFE5E5E5),
        tableRowAlt = Color(0xFF141414)
    )

    val ALL = listOf(mono, professional, dark, light, minimal, apple, accessible)

    fun byId(id: String): QueriiColors = ALL.firstOrNull { it.id == id } ?: mono
}

val LocalQueriiColors = staticCompositionLocalOf { QueriiThemes.mono }
val LocalUiScale = staticCompositionLocalOf { 1.0f }

@Composable
fun QueriiTheme(
    themeId: String,
    uiScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val target = QueriiThemes.byId(themeId)
    val spec = tween<Color>(durationMillis = 260)

    val animColors = target.copy(
        bgBase = animateColorAsState(target.bgBase, spec, label = "bgBase").value,
        bgSurface = animateColorAsState(target.bgSurface, spec, label = "bgSurface").value,
        bgMuted = animateColorAsState(target.bgMuted, spec, label = "bgMuted").value,
        bgSidebar = animateColorAsState(target.bgSidebar, spec, label = "bgSidebar").value,
        border = animateColorAsState(target.border, spec, label = "border").value,
        borderLight = animateColorAsState(target.borderLight, spec, label = "borderLight").value,
        textHead = animateColorAsState(target.textHead, spec, label = "textHead").value,
        textBody = animateColorAsState(target.textBody, spec, label = "textBody").value,
        textMid = animateColorAsState(target.textMid, spec, label = "textMid").value,
        textDim = animateColorAsState(target.textDim, spec, label = "textDim").value,
        textInv = animateColorAsState(target.textInv, spec, label = "textInv").value,
        accent = animateColorAsState(target.accent, spec, label = "accent").value,
        accentBg = animateColorAsState(target.accentBg, spec, label = "accentBg").value,
        navbarBg = animateColorAsState(target.navbarBg, spec, label = "navbarBg").value,
        navbarText = animateColorAsState(target.navbarText, spec, label = "navbarText").value,
        tableRowAlt = animateColorAsState(target.tableRowAlt, spec, label = "tableRowAlt").value
    )

    val m3Scheme = if (animColors.isDark) {
        darkColorScheme(
            primary = animColors.accent,
            onPrimary = animColors.textInv,
            background = animColors.bgBase,
            onBackground = animColors.textBody,
            surface = animColors.bgSurface,
            onSurface = animColors.textBody,
            surfaceVariant = animColors.bgMuted,
            onSurfaceVariant = animColors.textMid,
            outline = animColors.border,
            error = animColors.danger
        )
    } else {
        lightColorScheme(
            primary = animColors.accent,
            onPrimary = animColors.textInv,
            background = animColors.bgBase,
            onBackground = animColors.textBody,
            surface = animColors.bgSurface,
            onSurface = animColors.textBody,
            surfaceVariant = animColors.bgMuted,
            onSurfaceVariant = animColors.textMid,
            outline = animColors.border,
            error = animColors.danger
        )
    }

    val scaledTypo = Typography(
        titleLarge = TextStyle(fontSize = (20 * uiScale).sp, fontWeight = FontWeight.Bold),
        titleMedium = TextStyle(fontSize = (15 * uiScale).sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontSize = (13 * uiScale).sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = (14 * uiScale).sp),
        bodyMedium = TextStyle(fontSize = (12.5f * uiScale).sp),
        bodySmall = TextStyle(fontSize = (11 * uiScale).sp),
        labelLarge = TextStyle(fontSize = (12 * uiScale).sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = (11 * uiScale).sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = (10 * uiScale).sp, fontWeight = FontWeight.Medium)
    )

    CompositionLocalProvider(
        LocalQueriiColors provides animColors,
        LocalUiScale provides uiScale
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = scaledTypo,
            content = content
        )
    }
}

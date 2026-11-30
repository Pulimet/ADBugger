package ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import pref.preference

class Palette(
    val isLight: Boolean,
    val bgDeep: Color,
    val bg: Color,
    val bg2: Color,
    val surfaceRaised: Color,
    val border: Color,
    val borderStrong: Color,
    val tabBg: Color,
    val tabBgHover: Color,
    val tabBgSelected: Color,
    val bgHover: Color,
    val bgSelected: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accent2: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val ok: Color,
    val fail: Color,
    val warn: Color,
)

val DarkPalette = Palette(
    isLight = false,
    bgDeep = Color(0xFF0B0D12),
    bg = Color(0xFF12151C),
    bg2 = Color(0xFF181C25),
    surfaceRaised = Color(0xFF1F2430),
    border = Color(0xFF2A3040),
    borderStrong = Color(0xFF3A4256),
    tabBg = Color(0xFF1F2430),
    tabBgHover = Color(0xFF283041),
    tabBgSelected = Color(0xFF323B50),
    bgHover = Color(0xFF232937),
    bgSelected = Color(0xFF26304A),
    textPrimary = Color(0xFFE8EBF2),
    textSecondary = Color(0xFFA3ACBD),
    textMuted = Color(0xFF6B7489),
    accent = Color(0xFF3DDC84),
    accent2 = Color(0xFF22D3EE),
    accentSoft = Color(0x263DDC84),
    onAccent = Color(0xFF07130C),
    ok = Color(0xFF34D399),
    fail = Color(0xFFF87171),
    warn = Color(0xFFFBBF24),
)

val LightPalette = Palette(
    isLight = true,
    bgDeep = Color(0xFFE6E9F0),
    bg = Color(0xFFF4F6FA),
    bg2 = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFEDF0F6),
    border = Color(0xFFD3D9E4),
    borderStrong = Color(0xFFB4BDCE),
    tabBg = Color(0xFFEDF0F6),
    tabBgHover = Color(0xFFE0E5EF),
    tabBgSelected = Color(0xFFD2D9E8),
    bgHover = Color(0xFFE8ECF4),
    bgSelected = Color(0xFFD9E3F7),
    textPrimary = Color(0xFF1B2030),
    textSecondary = Color(0xFF4A5368),
    textMuted = Color(0xFF7A8499),
    accent = Color(0xFF0E9F5A),
    accent2 = Color(0xFF0891B2),
    accentSoft = Color(0x260E9F5A),
    onAccent = Color(0xFFFFFFFF),
    ok = Color(0xFF059669),
    fail = Color(0xFFDC2626),
    warn = Color(0xFFD97706),
)

object MyColors {
    private var lightPref: Boolean by preference("lightTheme", false)
    private var palette by mutableStateOf(if (lightPref) LightPalette else DarkPalette)

    var isLight: Boolean
        get() = palette.isLight
        set(value) {
            lightPref = value
            palette = if (value) LightPalette else DarkPalette
        }

    // Surfaces, from deepest to most elevated
    val bgDeep get() = palette.bgDeep
    val bg get() = palette.bg
    val bg2 get() = palette.bg2
    val surfaceRaised get() = palette.surfaceRaised
    val border get() = palette.border
    val borderStrong get() = palette.borderStrong

    // Interactive states
    val tabBg get() = palette.tabBg
    val tabBgHover get() = palette.tabBgHover
    val tabBgSelected get() = palette.tabBgSelected
    val bgHover get() = palette.bgHover
    val bgSelected get() = palette.bgSelected

    // Text
    val textPrimary get() = palette.textPrimary
    val textSecondary get() = palette.textSecondary
    val textMuted get() = palette.textMuted

    // Brand
    val accent get() = palette.accent
    val accent2 get() = palette.accent2
    val accentSoft get() = palette.accentSoft
    val onAccent get() = palette.onAccent
    val accentGradient get() = Brush.linearGradient(listOf(accent, accent2))
    val accentGradientH get() = Brush.horizontalGradient(listOf(accent, accent2))

    // Status
    val ok get() = palette.ok
    val fail get() = palette.fail
    val warn get() = palette.warn

    val radioButtonSelected get() = accent
    val radioButtonUnselected get() = textMuted
}

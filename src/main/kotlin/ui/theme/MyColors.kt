package ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object MyColors {
    // Surfaces, from deepest to most elevated
    val bgDeep = Color(0xFF0B0D12)
    val bg = Color(0xFF12151C)
    val bg2 = Color(0xFF181C25)
    val surfaceRaised = Color(0xFF1F2430)
    val border = Color(0xFF2A3040)
    val borderStrong = Color(0xFF3A4256)

    // Interactive states
    val tabBg = Color(0xFF1F2430)
    val tabBgHover = Color(0xFF283041)
    val tabBgSelected = Color(0xFF323B50)
    val bgHover = Color(0xFF232937)
    val bgSelected = Color(0xFF26304A)

    // Text
    val textPrimary = Color(0xFFE8EBF2)
    val textSecondary = Color(0xFFA3ACBD)
    val textMuted = Color(0xFF6B7489)

    // Brand
    val accent = Color(0xFF3DDC84)
    val accent2 = Color(0xFF22D3EE)
    val accentSoft = Color(0x263DDC84)
    val onAccent = Color(0xFF07130C)
    val accentGradient = Brush.linearGradient(listOf(accent, accent2))
    val accentGradientH = Brush.horizontalGradient(listOf(accent, accent2))

    // Status
    val ok = Color(0xFF34D399)
    val fail = Color(0xFFF87171)
    val warn = Color(0xFFFBBF24)

    val radioButtonSelected = accent
    val radioButtonUnselected = textMuted
}

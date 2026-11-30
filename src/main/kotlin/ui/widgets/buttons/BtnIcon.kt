package ui.widgets.buttons

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState
import ui.widgets.TooltipX

/**
 * Tonal button represented by an icon.
 * [toggle] = false renders the icon in a dimmed (inactive) state.
 */
@Composable
fun BtnIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    toggle: Boolean = true,
    onClick: () -> Unit = {},
    description: String = "",
    visible: Boolean = true,
    buttonSize: Dp = Dimensions.btnSizeBig,
    iconSize: Dp = Dimensions.btnIconSizeBig,
    showTooltip: Boolean = true,
    clickEffect: Boolean = true,
    hoverEnabled: Boolean = true,
    tonal: Boolean = true,
) {
    if (!visible) return

    TooltipX(description, enabled = showTooltip) {
        val hover = rememberHoverState()
        val hovered = hoverEnabled && enabled && hover.isHovered
        val bg by animateColorAsState(
            when {
                hovered -> MyColors.accentSoft
                tonal -> MyColors.surfaceRaised
                else -> Color.Transparent
            },
            Motion.fast()
        )
        val tint by animateColorAsState(
            when {
                hovered -> MyColors.accent
                toggle -> MyColors.textPrimary
                else -> MyColors.textMuted
            },
            Motion.fast()
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(buttonSize)
                .padding(2.dp)
                .alpha(if (enabled) 1f else 0.38f)
                .clip(RoundedCornerShape(buttonSize * 0.32f))
                .background(bg)
                .hover(hover, enabled && hoverEnabled)
                .bounceClick(onClick, enabled && clickEffect, 0.85f)
        ) {
            Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

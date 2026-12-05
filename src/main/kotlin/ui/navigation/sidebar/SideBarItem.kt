package ui.navigation.sidebar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState
import ui.widgets.TooltipX

@Composable
fun SideBarItem(
    icon: ImageVector,
    enabled: Boolean = true,
    toggle: Boolean = true,
    onClick: () -> Unit = {},
    title: String = "",
    visible: Boolean = true,
    collapsed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val hover = rememberHoverState()
    val hovered = enabled && hover.isHovered && !toggle
    val bg by animateColorAsState(if (hovered) MyColors.bgHover else MyColors.bgHover.copy(alpha = 0f), Motion.fast())
    val tint by animateColorAsState(
        when {
            toggle -> MyColors.accent
            hovered -> MyColors.textPrimary
            else -> MyColors.textSecondary
        },
        Motion.fast()
    )

    // The caller's modifier sits outside the tooltip so layout callbacks (e.g. onPlaced)
    // report the same position whether or not the tooltip wrapper is present.
    Box(modifier = modifier.fillMaxWidth()) {
        // Tooltip sits beside the item, never under the cursor, so the popup cannot steal hover.
        TooltipX(title, enabled = collapsed, besideAnchor = true) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .height(Dimensions.sideBarItemHeight)
                    .clip(RoundedCornerShape(Dimensions.controlCornerRadius))
                    .background(bg)
                    .hover(hover, enabled)
                    .bounceClick(onClick, enabled, 0.9f)
                    .padding(start = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(17.dp))
                AnimatedVisibility(
                    visible = !collapsed,
                    enter = fadeIn(Motion.medium()) + expandHorizontally(Motion.medium()),
                    exit = fadeOut(Motion.fast()) + shrinkHorizontally(Motion.medium()),
                ) {
                    SideBarTitle(title = title, isSelected = toggle)
                }
            }
        }
    }
}

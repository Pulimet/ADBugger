package ui.widgets.buttons

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState

/**
 * Button represented by an icon with a caption below it.
 * When [highlightWhenToggled] is set, [toggle] = true renders an accent "on" state.
 */
@Composable
fun BtnWithText(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    width: Dp = 60.dp,
    height: Dp = 48.dp,
    enabled: Boolean = true,
    toggle: Boolean = true,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    buttonSize: Dp = Dimensions.btnSizeSmall,
    iconSize: Dp = Dimensions.btnIconSizeSmall,
    textTopPadding: Dp = 22.dp,
    highlightWhenToggled: Boolean = false,
) {
    if (!visible) return

    val hover = rememberHoverState()
    val hovered = enabled && hover.isHovered
    val on = highlightWhenToggled && toggle

    val bg by animateColorAsState(
        when {
            on && hovered -> MyColors.accent.copy(alpha = 0.24f)
            on -> MyColors.accentSoft
            hovered -> MyColors.bgHover
            else -> Color.Transparent
        },
        Motion.fast()
    )
    val tint by animateColorAsState(
        when {
            on || hovered -> MyColors.accent
            toggle -> MyColors.textPrimary
            else -> MyColors.textMuted
        },
        Motion.fast()
    )
    val labelColor by animateColorAsState(
        if (on || hovered) MyColors.textPrimary else MyColors.textSecondary, Motion.fast()
    )
    val compact = textTopPadding < 20.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .width(width)
            .height(height)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(RoundedCornerShape(Dimensions.controlCornerRadius))
            .background(bg)
            .hover(hover, enabled)
            .bounceClick(onClick, enabled, 0.85f),
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(if (compact) iconSize else iconSize + 2.dp)
        )
        Spacer(Modifier.height(if (compact) 2.dp else 4.dp))
        Text(
            text = description,
            fontSize = Dimensions.btnWithTextFontSize,
            lineHeight = Dimensions.btnWithTextFontSize,
            textAlign = TextAlign.Center,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

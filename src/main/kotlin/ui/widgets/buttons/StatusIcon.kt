package ui.widgets.buttons

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.Fall
import compose.icons.tablericons.QuestionMark
import store.Status
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState

@Composable
fun StatusIcon(
    status: Status = Status.UNKNOWN,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    description: String = "",
    buttonSize: Dp = Dimensions.btnSizeSmall,
    iconSize: Dp = Dimensions.btnIconSizeSmall,
) {
    val hover = rememberHoverState()
    val (fg, bgTarget) = when (status) {
        Status.UNKNOWN -> (if (hover.isHovered) MyColors.accent else MyColors.textSecondary) to
                (if (hover.isHovered) MyColors.accentSoft else MyColors.surfaceRaised)
        Status.OK -> MyColors.ok to MyColors.ok.copy(alpha = 0.18f)
        Status.FAIL -> MyColors.fail to MyColors.fail.copy(alpha = 0.18f)
    }
    val bg by animateColorAsState(bgTarget, Motion.medium())
    val tint by animateColorAsState(fg, Motion.medium())

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(buttonSize)
            .padding(2.dp)
            .clip(CircleShape)
            .background(bg)
            .hover(hover)
            .bounceClick(onClick, true, 0.85f)
    ) {
        Crossfade(status, animationSpec = Motion.medium()) {
            val icon = when (it) {
                Status.UNKNOWN -> TablerIcons.QuestionMark
                Status.OK -> TablerIcons.Check
                Status.FAIL -> TablerIcons.Fall
            }
            Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

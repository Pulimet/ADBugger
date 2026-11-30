package ui.widgets.tabs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState

@Composable
fun TabLabel(
    name: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    enabled: Boolean = true
) {
    val hover = rememberHoverState()
    val color by animateColorAsState(
        when {
            isSelected -> MyColors.textPrimary
            enabled && hover.isHovered -> MyColors.textSecondary
            else -> MyColors.textMuted
        },
        Motion.fast()
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxHeight()
            .hover(hover, enabled)
            .bounceClick(onClick, enabled, 0.9f),
    ) {
        Text(
            text = name,
            fontSize = 13.sp,
            lineHeight = 13.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

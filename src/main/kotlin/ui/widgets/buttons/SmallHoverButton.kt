package ui.widgets.buttons

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState

/**
 * Compact chip-style button that highlights on hover.
 */
@Composable
fun SmallHoverButton(enabled: Boolean, onClick: () -> Unit, text: String, modifier: Modifier = Modifier) {
    val hover = rememberHoverState()
    val hovered = enabled && hover.isHovered
    val color by animateColorAsState(if (hovered) MyColors.accent else MyColors.textSecondary, Motion.fast())
    val bg by animateColorAsState(if (hovered) MyColors.accentSoft else MyColors.surfaceRaised, Motion.fast())
    val borderColor by animateColorAsState(if (hovered) MyColors.accent.copy(alpha = 0.5f) else MyColors.border, Motion.fast())
    val shape = RoundedCornerShape(Dimensions.pillCornerRadius)

    Text(
        text = text,
        color = color,
        fontSize = Dimensions.subtitleFontSize,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .padding(4.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .hover(hover, enabled)
            .bounceClick(onClick, enabled, 0.85f)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

package ui.widgets.buttons

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState

/**
 * Primary gradient button that glows on hover.
 */
@Composable
fun HoverButton(enabled: Boolean, onClick: () -> Unit, text: String, modifier: Modifier = Modifier) {
    val hover = rememberHoverState()
    val glow by animateFloatAsState(if (enabled && hover.isHovered) 1f else 0f, Motion.medium())
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(vertical = 4.dp)
            .width(Dimensions.buttonWidthMedium)
            .height(38.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .shadow(
                elevation = (2 + 10 * glow).dp,
                shape = shape,
                ambientColor = MyColors.accent,
                spotColor = MyColors.accent
            )
            .clip(shape)
            .background(if (enabled) MyColors.accentGradientH else SolidColor(MyColors.surfaceRaised))
            .hover(hover, enabled)
            .bounceClick(onClick, enabled, 0.85f)
    ) {
        Text(
            text = text.uppercase(),
            color = if (enabled) MyColors.onAccent else MyColors.textMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 0.6.sp,
        )
    }
}

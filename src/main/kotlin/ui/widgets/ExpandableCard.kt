package ui.widgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronDown
import pref.preference
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.hover
import ui.theme.rememberHoverState

@Composable
fun ExpandableCard(
    modifier: Modifier = Modifier,
    title: String = "Title",
    content: @Composable () -> Unit
) {
    var state: Boolean by preference("Card_$title", false)
    val measurePolicy = customMeasurePolicy()
    var expanded by remember { mutableStateOf(state) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, Motion.medium())
    val hover = rememberHoverState()
    val headerBg by animateColorAsState(if (hover.isHovered) MyColors.bgHover else MyColors.bgHover.copy(alpha = 0f), Motion.fast())

    fun toggleState() {
        expanded = !expanded
        state = expanded
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(Dimensions.controlCornerRadius))
                .background(headerBg)
                .hover(hover)
                .clickable { toggleState() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MyColors.textPrimary
            )
            Icon(
                FeatherIcons.ChevronDown,
                contentDescription = "Expand",
                tint = MyColors.textSecondary,
                modifier = Modifier.size(16.dp).rotate(rotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(Motion.medium()) + fadeIn(Motion.medium()),
            exit = shrinkVertically(Motion.medium()) + fadeOut(Motion.fast()),
        ) {
            Layout(
                content = content,
                measurePolicy = measurePolicy
            )
        }
    }
}


fun customMeasurePolicy() = MeasurePolicy { measurables, constraints ->
    val looseConstraints = constraints.copy(
        minWidth = 0,
        minHeight = 0,
    )
    val placaebles = measurables.map { measurable ->
        measurable.measure(constraints = looseConstraints)
    }

    var height = 0
    placaebles.forEach { placeable ->
        height += placeable.height
    }

    layout(constraints.maxWidth, height) {
        var y = 0
        placaebles.forEach { placeable ->
            placeable.place(0, y)
            y += placeable.height
        }
    }
}

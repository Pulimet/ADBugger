package ui.widgets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ui.theme.MyColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TooltipX(
    text: String,
    enabled: Boolean = true,
    besideAnchor: Boolean = false,
    content: @Composable () -> Unit) {
    if (!enabled || text.isEmpty()) {
        content()
        return
    }
    val shape = RoundedCornerShape(8.dp)
    TooltipArea(
        tooltip = {
            Text(
                text = text,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = MyColors.textPrimary,
                modifier = Modifier
                    .shadow(12.dp, shape)
                    .background(MyColors.surfaceRaised, shape)
                    .border(1.dp, MyColors.borderStrong, shape)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        },
        delayMillis = 450,
        tooltipPlacement = if (besideAnchor) {
            TooltipPlacement.ComponentRect(
                anchor = Alignment.CenterEnd,
                alignment = Alignment.CenterEnd,
                offset = DpOffset(8.dp, 0.dp)
            )
        } else {
            TooltipPlacement.CursorPoint(
                alignment = Alignment.BottomEnd,
                offset = DpOffset((-12).dp, 24.dp)
            )
        },
        content = content,
    )
}

/** Tiny "explain" link that shows [content] in a popup while hovered. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExplainLink(
    modifier: Modifier = Modifier,
    label: String = "explain",
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    TooltipArea(
        tooltip = {
            Column(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .shadow(12.dp, shape)
                    .background(MyColors.surfaceRaised, shape)
                    .border(1.dp, MyColors.borderStrong, shape)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) { content() }
        },
        delayMillis = 150,
        tooltipPlacement = TooltipPlacement.ComponentRect(
            anchor = Alignment.BottomStart,
            alignment = Alignment.BottomEnd,
            offset = DpOffset(0.dp, 6.dp),
        ),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MyColors.accent,
            textDecoration = TextDecoration.Underline,
            modifier = modifier,
        )
    }
}

package ui.widgets.list

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.hover
import ui.theme.rememberHoverState
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.StringSelection

@Composable
fun ItemX(title: String, clipboard: Clipboard?) {
    val hover = rememberHoverState()
    val bg by animateColorAsState(if (hover.isHovered) MyColors.bgHover else Color.Transparent, Motion.fast())
    SelectionContainer {
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(bg)
                .hover(hover)
                .clickable { clipboard?.setContents(StringSelection(title), null) }
                .padding(horizontal = 8.dp, vertical = 3.dp),
            color = MyColors.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }
}

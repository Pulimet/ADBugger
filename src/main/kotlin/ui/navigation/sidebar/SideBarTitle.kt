package ui.navigation.sidebar

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors

@Composable
fun SideBarTitle(title: String = "Specify title", isSelected: Boolean = false) {
    val color by animateColorAsState(if (isSelected) MyColors.textPrimary else MyColors.textSecondary, Motion.fast())
    Text(
        title,
        modifier = Modifier.padding(start = 12.dp),
        fontSize = Dimensions.sideMenuFontSize,
        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
        textAlign = TextAlign.Start,
        maxLines = 1,
        softWrap = false,
        color = color
    )
}

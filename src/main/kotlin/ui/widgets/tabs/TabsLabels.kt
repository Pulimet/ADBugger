package ui.widgets.tabs

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors

@Composable
fun TabsLabels(
    tabLabels: List<String>,
    selectedIndex: Int,
    showTabs: Boolean,
    onClick: (Int) -> Unit = {}
) {
    if (!showTabs || tabLabels.isEmpty()) return
    val outerShape = RoundedCornerShape(Dimensions.controlCornerRadius + 2.dp)
    val innerShape = RoundedCornerShape(Dimensions.controlCornerRadius - 2.dp)

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth()
            .height(40.dp)
            .clip(outerShape)
            .background(MyColors.bg)
            .border(1.dp, MyColors.border, outerShape)
            .padding(4.dp)
    ) {
        val tabWidth = maxWidth / tabLabels.size
        val indicatorOffset by animateDpAsState(tabWidth * selectedIndex, Motion.bouncy())

        // Sliding selection indicator
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .shadow(4.dp, innerShape)
                .clip(innerShape)
                .background(MyColors.tabBgSelected)
                .border(1.dp, MyColors.borderStrong, innerShape)
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            tabLabels.forEachIndexed { index, label ->
                TabLabel(
                    label,
                    selectedIndex == index,
                    Modifier.weight(1f),
                    onClick = { onClick(index) }
                )
            }
        }
    }
}

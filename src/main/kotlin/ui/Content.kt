package ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import store.AppStore
import ui.navigation.SelectedPage
import ui.navigation.StatusBar
import ui.sections.AdbLogsPage
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors

@Composable
fun Content(model: AppStore = koinInject()) {
    val shape = RoundedCornerShape(topStart = Dimensions.pageCornerRadius + 4.dp)
    Column(
        modifier = Modifier.fillMaxSize()
            .clip(shape)
            .background(MyColors.bg)
            .border(1.dp, MyColors.border, shape)
            .padding(start = 6.dp, end = 6.dp, top = 6.dp)
    ) {
        SelectedPage(modifier = Modifier.weight(1f))

        AnimatedVisibility(
            visible = model.isBottomLogsShown(),
            enter = expandVertically(Motion.medium()) + fadeIn(Motion.medium()),
            exit = shrinkVertically(Motion.medium()) + fadeOut(Motion.fast()),
        ) {
            AdbLogsPage(Modifier.fillMaxHeight(0.3f))
        }

        StatusBar()
    }
}

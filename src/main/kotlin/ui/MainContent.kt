package ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import org.koin.compose.koinInject
import store.AppStore
import ui.navigation.sidebar.SideBar
import ui.navigation.topbar.TopBar
import ui.theme.AppTheme
import ui.theme.MyColors

@Composable
fun MainContent(model: AppStore = koinInject()) {
    LaunchedEffect(Unit) {
        model.onLaunchedEffect()
    }

    AppTheme {
        Box(Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().background(MyColors.bgDeep)) {
                TopBar()
                Row {
                    SideBar()
                    Content()
                }
            }
            if (model.state.paletteOpen) CommandPalette()
        }
    }
}

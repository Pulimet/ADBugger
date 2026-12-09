package ui.navigation.topbar

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import ui.theme.Dimensions

@Composable
fun TopBar() {
    Row(
        modifier = Modifier.fillMaxWidth().height(Dimensions.topBarHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Logo()
        PlatformToggle()
        TopBarIcons()
    }
}

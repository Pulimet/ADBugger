package ui.navigation.topbar

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.BrandAndroid
import compose.icons.tablericons.BrandApple
import model.Platform
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.platform_android
import net.alexandroid.adbugger.adbugger.generated.resources.platform_ios
import net.alexandroid.adbugger.adbugger.generated.resources.platform_switch_hint
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Motion
import ui.theme.MyColors
import ui.widgets.TooltipX

private val CELL_WIDTH = 34.dp
private val PILL_HEIGHT = 30.dp
private val PILL_PADDING = 3.dp

/** Android | iOS segmented pill. Hidden when iOS mode is not available on this computer. */
@Composable
fun PlatformToggle(model: AppStore = koinInject()) {
    if (!model.isPlatformSwitchAvailable) return
    val selected = model.state.platform
    PlatformPill(selected, model::setPlatform)
}

@Composable
private fun PlatformPill(selected: Platform, onSelect: (Platform) -> Unit) {
    val shape = RoundedCornerShape(PILL_HEIGHT / 2)
    val innerShape = RoundedCornerShape((PILL_HEIGHT - PILL_PADDING * 2) / 2)
    val indicatorX by animateDpAsState(if (selected == Platform.IOS) CELL_WIDTH else 0.dp, Motion.bouncy())

    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .background(MyColors.bg2, shape)
            .border(1.dp, MyColors.border, shape)
            .padding(PILL_PADDING)
    ) {
        Box(
            modifier = Modifier
                .offset(x = indicatorX)
                .size(CELL_WIDTH, PILL_HEIGHT - PILL_PADDING * 2)
                .background(MyColors.accentGradient, innerShape)
        )
        Row {
            PlatformCell(TablerIcons.BrandAndroid, stringResource(Res.string.platform_android), selected == Platform.ANDROID) {
                onSelect(Platform.ANDROID)
            }
            PlatformCell(TablerIcons.BrandApple, stringResource(Res.string.platform_ios), selected == Platform.IOS) {
                onSelect(Platform.IOS)
            }
        }
    }
}

@Composable
private fun PlatformCell(icon: ImageVector, name: String, selected: Boolean, onClick: () -> Unit) {
    TooltipX(stringResource(Res.string.platform_switch_hint, name), enabled = !selected) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(CELL_WIDTH, PILL_HEIGHT - PILL_PADDING * 2)
                .clickable(onClick = onClick)
        ) {
            Icon(
                icon,
                contentDescription = name,
                tint = if (selected) MyColors.onAccent else MyColors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

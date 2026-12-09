package ui.sections.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Refresh
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.device_feature
import net.alexandroid.adbugger.adbugger.generated.resources.device_get_props
import net.alexandroid.adbugger.adbugger.generated.resources.device_property
import net.alexandroid.adbugger.adbugger.generated.resources.device_search
import net.alexandroid.adbugger.adbugger.generated.resources.device_search_features
import net.alexandroid.adbugger.adbugger.generated.resources.device_tab_features
import net.alexandroid.adbugger.adbugger.generated.resources.device_tab_props
import net.alexandroid.adbugger.adbugger.generated.resources.device_value
import net.alexandroid.adbugger.adbugger.generated.resources.ios_features_real_only
import net.alexandroid.adbugger.adbugger.generated.resources.ios_no_targets
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.CardX
import ui.widgets.SearchView
import ui.widgets.Table
import ui.widgets.buttons.BtnIcon
import ui.widgets.tabs.Tabs

@Composable
fun IosPropsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val target = model.infoIosTarget
    val info = target?.let { model.state.ios.info[it.udid] }
    LaunchedEffect(target?.udid) { if (target != null && info == null) model.loadIosInfo(target) }
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding).fillMaxSize()) {
            Tabs(
                listOf(stringResource(Res.string.device_tab_props), stringResource(Res.string.device_tab_features)),
                saveSelectedTabKey = "iosDeviceTab",
            ) { tab ->
                var filter by remember { mutableStateOf("") }
                val isFeatures = tab == 1
                val rows = if (isFeatures) info?.features.orEmpty().map { listOf(it) } else info?.properties.orEmpty().map { listOf(it.first, it.second) }
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        when {
                            target == null -> Message(stringResource(Res.string.ios_no_targets))
                            rows.isEmpty() && isFeatures && target.isSimulator ->
                                Message(stringResource(Res.string.ios_features_real_only))
                            rows.isEmpty() -> Unit
                            else -> {
                                SearchView(
                                    isButtonVisible = false,
                                    label = stringResource(if (isFeatures) Res.string.device_search_features else Res.string.device_search),
                                ) { filter = it }
                                if (isFeatures) {
                                    Table(1, listOf(stringResource(Res.string.device_feature)), rows, listOf(1f), listOf(0), filter)
                                } else {
                                    Table(
                                        2,
                                        listOf(stringResource(Res.string.device_property), stringResource(Res.string.device_value)),
                                        rows, listOf(0.4f, 0.6f), listOf(1), filter,
                                    )
                                }
                            }
                        }
                    }
                    if (target != null) {
                        BtnIcon(
                            icon = TablerIcons.Refresh,
                            description = stringResource(Res.string.device_get_props),
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            modifier = Modifier.align(Alignment.TopEnd),
                            onClick = { model.loadIosInfo(target) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, color = MyColors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(Dimensions.cardPadding))
}

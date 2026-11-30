package ui.sections

import ui.theme.MyColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Refresh
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.device_feature
import net.alexandroid.adbugger.adbugger.generated.resources.device_get_features
import net.alexandroid.adbugger.adbugger.generated.resources.device_get_props
import net.alexandroid.adbugger.adbugger.generated.resources.device_search_features
import net.alexandroid.adbugger.adbugger.generated.resources.device_tab_features
import net.alexandroid.adbugger.adbugger.generated.resources.device_tab_props
import net.alexandroid.adbugger.adbugger.generated.resources.device_property
import net.alexandroid.adbugger.adbugger.generated.resources.device_props
import net.alexandroid.adbugger.adbugger.generated.resources.device_search
import net.alexandroid.adbugger.adbugger.generated.resources.device_value
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.widgets.CardX
import ui.widgets.SearchView
import ui.widgets.Table
import ui.widgets.buttons.BtnIcon
import ui.widgets.tabs.Tabs

@Composable
fun DevicePropsPage(modifier: Modifier = Modifier) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding).fillMaxSize()) {
            Tabs(
                listOf(
                    stringResource(Res.string.device_tab_props),
                    stringResource(Res.string.device_tab_features)
                ),
                saveSelectedTabKey = "deviceTab"
            ) {
                when (it) {
                    0 -> DevicePropsTab()
                    1 -> DeviceFeaturesTab()
                }
            }
        }
    }
}

@Composable
private fun DeviceFeaturesTab(model: AppStore = koinInject()) {
    var textState by remember { mutableStateOf("") }
    val list by remember(model.state.deviceFeatures) {
        derivedStateOf { model.state.deviceFeatures.map { listOf(it) } }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DeviceTabHeader(
            title = stringResource(Res.string.device_tab_features),
            refreshDescription = stringResource(Res.string.device_get_features),
            showRefresh = model.state.deviceFeatures.isNotEmpty(),
            onRefresh = { model.onGetDeviceFeatures() }
        )
        if (model.state.deviceFeatures.isNotEmpty()) {
            SearchView(
                isButtonVisible = false,
                label = stringResource(Res.string.device_search_features)
            ) {
                textState = it
            }
            Table(
                columns = 1,
                headerTitlesList = listOf(stringResource(Res.string.device_feature)),
                tableList = list,
                weightList = listOf(1f),
                copyColumnsList = listOf(0),
                filter = textState
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BtnIcon(
                    icon = TablerIcons.Refresh,
                    description = stringResource(Res.string.device_get_features),
                    onClick = { model.onGetDeviceFeatures() }
                )
            }
        }
    }
}

// Title with a small refresh button at the end, shared by the Properties and Features tabs
@Composable
private fun DeviceTabHeader(title: String, refreshDescription: String, showRefresh: Boolean, onRefresh: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
        Text(
            text = title,
            fontSize = Dimensions.titleFontSize,
            textAlign = TextAlign.Center,
            color = MyColors.textSecondary,
            modifier = Modifier.fillMaxWidth()
        )
        if (showRefresh) {
            BtnIcon(
                icon = TablerIcons.Refresh,
                description = refreshDescription,
                buttonSize = Dimensions.btnSizeSmall,
                iconSize = Dimensions.btnIconSizeSmall,
                modifier = Modifier.align(Alignment.CenterEnd),
                onClick = onRefresh
            )
        }
    }
}

@Composable
private fun DevicePropsTab(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var textState by remember { mutableStateOf("") }

    val list by remember(model.state.deviceProps) {
        derivedStateOf {
            model.state.deviceProps.map {
                var splitList = it.split(":")
                if (splitList.size > 2) {
                    splitList = listOf(splitList[0], splitList.joinToString(" : "))
                }

                splitList.map { cell ->
                    val trimmed = cell.trim()

                    if (trimmed.length > 2) {
                        try {
                            trimmed.substring(1, trimmed.length - 1)
                        } catch (_: Exception) {
                            "Exception on $trimmed"
                        }
                    } else {
                        trimmed
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        DeviceTabHeader(
            title = stringResource(Res.string.device_props),
            refreshDescription = stringResource(Res.string.device_get_props),
            showRefresh = model.state.deviceProps.isNotEmpty(),
            onRefresh = { model.onGetDeviceProps() }
        )
        if (model.state.deviceProps.isNotEmpty()) {
            SearchView(
                isButtonVisible = false,
                label = stringResource(Res.string.device_search)
            ) {
                textState = it
            }
            Table(
                columns = 2,
                headerTitlesList = listOf(
                    stringResource(Res.string.device_property),
                    stringResource(Res.string.device_value)
                ),
                tableList = list,
                weightList = listOf(0.5f, 0.5f),
                filter = textState
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BtnIcon(
                    icon = TablerIcons.Refresh,
                    description = stringResource(Res.string.device_get_props),
                    onClick = { model.onGetDeviceProps() }
                )
            }
        }
    }
}

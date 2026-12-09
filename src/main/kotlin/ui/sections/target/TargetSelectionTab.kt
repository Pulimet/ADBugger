package ui.sections.target

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.widgets.LoadingSpinner

@Composable
fun TargetSelectionTab(model: AppStore = koinInject()) {
    val state = model.state
    if (state.isDevicesLoading) {
        LoadingSpinner(Modifier.padding(Dimensions.spinnerPadding).fillMaxSize())
    } else {
        Column {
            AllTargetsAndRefreshButton()
            Box(Modifier.weight(1f)) { TargetList() }
            ProfilesCard(
                profiles = state.profiles,
                active = model.activeProfile,
                hasSelection = state.selectedTargetsList.isNotEmpty(),
                onSave = model::saveProfile,
                onApply = model::applyProfile,
                onDelete = model::deleteProfile,
                modifier = Modifier.padding(top = Dimensions.cardPadding),
            )
            val serial = state.selectedTargetsList.firstOrNull() ?: state.targetsList.firstOrNull()?.serial
            if (serial != null) {
                DeviceInfoCard(
                    serial = serial,
                    rows = state.deviceInfo[serial]?.rows(),
                    onRefresh = { model.loadDeviceInfo(serial) },
                    modifier = Modifier.padding(top = Dimensions.cardPadding),
                )
            }
        }
    }
}

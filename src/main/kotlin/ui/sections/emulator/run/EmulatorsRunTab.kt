package ui.sections.emulator.run

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Devices
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Trash
import model.RunEmulatorParams
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.emulators_btn_cancel
import net.alexandroid.adbugger.adbugger.generated.resources.emulators_btn_delete
import net.alexandroid.adbugger.adbugger.generated.resources.emulators_btn_kill_all
import net.alexandroid.adbugger.adbugger.generated.resources.emulators_btn_refresh_list
import net.alexandroid.adbugger.adbugger.generated.resources.emulators_delete_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.LoadingSpinner
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard

@Composable
fun EmulatorsRunTab(model: AppStore = koinInject()) {
    var params by remember { mutableStateOf(RunEmulatorParams()) }
    val emulators = model.state.emulatorsList.filter { it != AppStore.EMULATOR_NONE }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())
    ) {
        SectionCard(
            title = "Virtual devices",
            icon = TablerIcons.Devices,
            description = "Android Virtual Devices (AVDs) installed on this computer. Launch uses the options below.",
            trailing = {
                Pill("${emulators.size}")
                ActionButton(
                    text = stringResource(Res.string.emulators_btn_refresh_list),
                    icon = TablerIcons.Refresh,
                    onClick = { model.getEmulatorsListClick() },
                    modifier = Modifier.padding(start = 8.dp),
                )
                ActionButton(
                    text = stringResource(Res.string.emulators_btn_kill_all),
                    icon = TablerIcons.PlayerStop,
                    danger = true,
                    onClick = { model.onKillAllEmulatorClick() },
                    modifier = Modifier.padding(start = 8.dp),
                )
            },
        ) {
            when {
                model.state.isEmulatorsLoading -> LoadingSpinner(Modifier.padding(Dimensions.spinnerPadding).fillMaxWidth())
                emulators.isEmpty() -> HelpText(
                    "No virtual devices found. Create one in the Create Device tab, then press Refresh.",
                    Modifier.padding(top = 10.dp)
                )

                else -> Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    emulators.forEach { name ->
                        EmulatorRow(name, onLaunch = { model.onLaunchEmulatorClick(emulatorName = name, params) })
                    }
                }
            }
        }

        EmulatorLaunchOptions(params) { params = it }
    }
}

@Composable
private fun EmulatorRow(name: String, onLaunch: () -> Unit, model: AppStore = koinInject()) {
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(Res.string.emulators_delete_title)) },
            text = { Text(name) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    model.onDeleteEmulator(name)
                }) { Text(stringResource(Res.string.emulators_btn_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(Res.string.emulators_btn_cancel)) }
            },
        )
    }
    ListRowCard(title = name.replace('_', ' '), subtitle = name, icon = TablerIcons.DeviceMobile) {
        ActionButton(
            text = "Wipe & launch",
            icon = TablerIcons.Eraser,
            onClick = { model.onWipeAndLaunch(name) },
            modifier = Modifier.padding(end = 6.dp),
        )
        ActionButton(
            text = "Launch",
            icon = TablerIcons.PlayerPlay,
            primary = true,
            onClick = onLaunch,
            modifier = Modifier.padding(end = 2.dp),
        )
        RowIconButton(TablerIcons.Trash, stringResource(Res.string.emulators_btn_delete), onClick = { confirmDelete = true })
    }
}

package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Download
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Trash
import model.ios.IosTarget
import model.ios.IosTargetParser
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_button
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_description
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_device_type
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_name
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_name_invalid
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_no_catalog
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_reload
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_runtime
import net.alexandroid.adbugger.adbugger.generated.resources.ios_create_title
import net.alexandroid.adbugger.adbugger.generated.resources.ios_manage_description
import net.alexandroid.adbugger.adbugger.generated.resources.ios_manage_title
import net.alexandroid.adbugger.adbugger.generated.resources.ios_runtime_description
import net.alexandroid.adbugger.adbugger.generated.resources.ios_runtime_download
import net.alexandroid.adbugger.adbugger.generated.resources.ios_runtime_title
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_boot
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_cancel
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_clone
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_delete
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_delete_title
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_description
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_erase
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_erase_title
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_none
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_open
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_refresh
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_shutdown
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_shutdown_all
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_state_booted
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_state_shutdown
import net.alexandroid.adbugger.adbugger.generated.resources.ios_sim_title
import net.alexandroid.adbugger.adbugger.generated.resources.ios_simulator_tabs
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import terminal.ios.SimctlCommands
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.LoadingSpinner
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX
import ui.widgets.tabs.Tabs

@Composable
fun IosSimulatorsPage(modifier: Modifier = Modifier) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Tabs(stringArrayResource(Res.array.ios_simulator_tabs), saveSelectedTabKey = "iosSimulatorTabs") {
                when (it) {
                    0 -> SimulatorsTab()
                    1 -> CreateTab()
                }
            }
        }
    }
}

@Composable
private fun SimulatorsTab(model: AppStore = koinInject()) {
    val ios = model.state.ios
    LaunchedEffect(Unit) { model.refreshIosSimulators() }
    val groups = ios.simulators.groupBy { it.runtime }.toSortedMap(compareByDescending { IosTargetParser.runtimeLabel(it) })
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState()),
    ) {
        SectionCard(
            title = stringResource(Res.string.ios_sim_title),
            icon = TablerIcons.DeviceMobile,
            description = stringResource(Res.string.ios_sim_description),
            trailing = {
                Pill("${ios.simulators.size}")
                ActionButton(
                    text = stringResource(Res.string.ios_sim_refresh),
                    icon = TablerIcons.Refresh,
                    onClick = { model.refreshIosSimulators() },
                    modifier = Modifier.padding(start = 8.dp),
                )
                ActionButton(
                    text = stringResource(Res.string.ios_sim_shutdown_all),
                    icon = TablerIcons.PlayerStop,
                    danger = true,
                    enabled = !ios.isSimulatorBusy,
                    onClick = { model.shutdownAllIosSimulators() },
                    modifier = Modifier.padding(start = 8.dp),
                )
            },
        ) {
            when {
                ios.isLoadingSimulators || ios.isSimulatorBusy ->
                    LoadingSpinner(Modifier.padding(Dimensions.spinnerPadding).fillMaxWidth())
                ios.simulators.isEmpty() -> HelpText(stringResource(Res.string.ios_sim_none), Modifier.padding(top = 10.dp))
                else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
                    groups.forEach { (runtime, sims) ->
                        Text(
                            IosTargetParser.runtimeLabel(runtime),
                            color = MyColors.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        sims.forEach { SimulatorRow(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimulatorRow(sim: IosTarget, model: AppStore = koinInject()) {
    var confirmErase by remember { mutableStateOf(false) }
    if (confirmErase) {
        ConfirmDialog(stringResource(Res.string.ios_sim_erase_title), sim.name, stringResource(Res.string.ios_sim_erase), {
            confirmErase = false
            model.eraseIosSimulator(sim.udid)
        }) { confirmErase = false }
    }
    ListRowCard(title = sim.name, subtitle = sim.udid, icon = TablerIcons.DeviceMobile) {
        Pill(
            stringResource(if (sim.isBooted) Res.string.ios_sim_state_booted else Res.string.ios_sim_state_shutdown),
            if (sim.isBooted) MyColors.ok else MyColors.textMuted,
        )
        if (sim.isBooted) {
            ActionButton(
                stringResource(Res.string.ios_sim_open), TablerIcons.ExternalLink, { model.openIosSimulator(sim.udid) },
                Modifier.padding(start = 8.dp),
            )
            ActionButton(
                stringResource(Res.string.ios_sim_shutdown), TablerIcons.PlayerStop, { model.shutdownIosSimulator(sim.udid) },
                Modifier.padding(horizontal = 6.dp),
            )
        } else {
            ActionButton(
                stringResource(Res.string.ios_sim_boot), TablerIcons.PlayerPlay, { model.bootIosSimulator(sim.udid) },
                Modifier.padding(horizontal = 6.dp), primary = true,
            )
        }
        RowIconButton(TablerIcons.Eraser, stringResource(Res.string.ios_sim_erase), onClick = { confirmErase = true })
    }
}

@Composable
private fun CreateTab(model: AppStore = koinInject()) {
    val ios = model.state.ios
    val catalog = ios.catalog
    LaunchedEffect(Unit) {
        model.loadIosCatalog()
        model.refreshIosSimulators()
    }
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var deviceType by remember(catalog) { mutableStateOf(catalog.deviceTypes.firstOrNull()?.identifier.orEmpty()) }
    var runtime by remember(catalog) { mutableStateOf(catalog.runtimes.firstOrNull()?.identifier.orEmpty()) }
    val nameText = name.text.trim()
    val isNameValid = nameText.isEmpty() || SimctlCommands.isValidName(nameText)

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState()),
    ) {
        SectionCard(
            title = stringResource(Res.string.ios_create_title),
            icon = TablerIcons.Plus,
            description = stringResource(Res.string.ios_create_description),
            trailing = {
                RowIconButton(TablerIcons.Refresh, stringResource(Res.string.ios_create_reload), onClick = { model.loadIosCatalog() })
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Column {
                    TextFieldX(
                        modifier = Modifier.fillMaxWidth(),
                        value = name,
                        label = stringResource(Res.string.ios_create_name),
                        isError = !isNameValid,
                        onValueChange = { name = it },
                    )
                    if (!isNameValid) {
                        HelpText(stringResource(Res.string.ios_create_name_invalid), Modifier.padding(start = 4.dp, top = 2.dp), MyColors.fail)
                    }
                }
                if (catalog.deviceTypes.isEmpty() || catalog.runtimes.isEmpty()) {
                    HelpText(stringResource(Res.string.ios_create_no_catalog), color = MyColors.warn)
                } else {
                    key(catalog) {
                        Dropdown(
                            options = catalog.deviceTypes.map { it.identifier },
                            optionsDetails = catalog.deviceTypes.map { it.name },
                            title = stringResource(Res.string.ios_create_device_type),
                            showDetailsInSelection = true,
                            minWidth = 300.dp,
                            modifier = Modifier.fillMaxWidth(),
                            contentModifier = Modifier.fillMaxWidth(),
                            onOptionSelected = { deviceType = it },
                        )
                        Dropdown(
                            options = catalog.runtimes.map { it.identifier },
                            optionsDetails = catalog.runtimes.map { it.name },
                            title = stringResource(Res.string.ios_create_runtime),
                            showDetailsInSelection = true,
                            minWidth = 300.dp,
                            modifier = Modifier.fillMaxWidth(),
                            contentModifier = Modifier.fillMaxWidth(),
                            onOptionSelected = { runtime = it },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActionButton(
                        text = stringResource(Res.string.ios_create_button),
                        icon = TablerIcons.Plus,
                        primary = true,
                        enabled = nameText.isNotEmpty() && isNameValid && deviceType.isNotEmpty() && runtime.isNotEmpty() && !ios.isSimulatorBusy,
                        onClick = { model.createIosSimulator(nameText, deviceType, runtime) },
                    )
                    if (ios.isSimulatorBusy) LoadingSpinner(Modifier.padding(start = 12.dp).size(24.dp))
                }
            }
        }

        SectionCard(
            title = stringResource(Res.string.ios_manage_title),
            icon = TablerIcons.Copy,
            description = stringResource(Res.string.ios_manage_description),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
                ios.simulators.forEach { sim -> ManageRow(sim, nameText, isNameValid, ios.isSimulatorBusy) }
            }
        }

        SectionCard(
            title = stringResource(Res.string.ios_runtime_title),
            icon = TablerIcons.Download,
            description = stringResource(Res.string.ios_runtime_description),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                ActionButton(
                    text = stringResource(Res.string.ios_runtime_download),
                    icon = TablerIcons.Download,
                    enabled = !ios.isDownloadingRuntime,
                    onClick = { model.downloadIosRuntime() },
                )
                if (ios.isDownloadingRuntime) LoadingSpinner(Modifier.padding(start = 12.dp).size(24.dp))
            }
            if (ios.runtimeStatus.isNotEmpty()) HelpText(ios.runtimeStatus, Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun ManageRow(sim: IosTarget, cloneName: String, isCloneNameValid: Boolean, busy: Boolean, model: AppStore = koinInject()) {
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        ConfirmDialog(stringResource(Res.string.ios_sim_delete_title), sim.name, stringResource(Res.string.ios_sim_delete), {
            confirmDelete = false
            model.deleteIosSimulator(sim.udid)
        }) { confirmDelete = false }
    }
    ListRowCard(title = sim.name, subtitle = sim.osVersion, icon = TablerIcons.DeviceMobile) {
        ActionButton(
            text = stringResource(Res.string.ios_sim_clone),
            icon = TablerIcons.Copy,
            enabled = !busy && cloneName.isNotEmpty() && isCloneNameValid,
            onClick = { model.cloneIosSimulator(sim.udid, cloneName) },
            modifier = Modifier.padding(end = 6.dp),
        )
        RowIconButton(TablerIcons.Trash, stringResource(Res.string.ios_sim_delete), onClick = { confirmDelete = true })
    }
}

@Composable
internal fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.ios_sim_cancel)) } },
    )
}

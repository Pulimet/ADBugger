package ui.sections.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Braces
import compose.icons.tablericons.List
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Rocket
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.packages_btn_add
import net.alexandroid.adbugger.adbugger.generated.resources.packages_btn_get_activities
import net.alexandroid.adbugger.adbugger.generated.resources.packages_btn_launch
import net.alexandroid.adbugger.adbugger.generated.resources.packages_label_key
import net.alexandroid.adbugger.adbugger.generated.resources.packages_label_selected_activity
import net.alexandroid.adbugger.adbugger.generated.resources.packages_label_value
import net.alexandroid.adbugger.adbugger.generated.resources.packages_table_columns
import net.alexandroid.adbugger.adbugger.generated.resources.packages_title_type
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import terminal.commands.AmCommands
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.StepRow
import ui.widgets.Table
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LauncherPackagesTab(model: AppStore = koinInject()) {

    var selectedActivity by remember { mutableStateOf(TextFieldValue("")) }
    var key by remember { mutableStateOf(TextFieldValue("")) }
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var selectedType by remember { mutableStateOf("String") }
    val isPackageSelected = model.state.selectedPackage != AppStore.PACKAGE_NONE

    val extrasListOfList by remember(model.state.launchExtras) {
        derivedStateOf {
            model.state.launchExtras.map { it.toList() }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        SectionCard(
            title = "Launch a specific activity",
            icon = TablerIcons.Rocket,
            description = "Starts any exported activity of the selected package with \"am start -n\". " +
                    "Useful to open a screen directly, skipping the normal app flow.",
        ) {
            Column(Modifier.padding(top = 10.dp)) {
                StepRow(1, "Select a package, then press \"${stringResource(Res.string.packages_btn_get_activities)}\". The activity list is printed to Logs > Command history.")
                StepRow(2, "Enter the component as package/activity, for example com.example.app/.MainActivity.")
                StepRow(3, "Optionally add intent extras below, then press ${stringResource(Res.string.packages_btn_launch)}.")
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                ActionButton(
                    text = stringResource(Res.string.packages_btn_get_activities),
                    icon = TablerIcons.List,
                    enabled = isPackageSelected,
                    onClick = { model.onGetPackageActivities() },
                )
                TextFieldX(
                    value = selectedActivity,
                    onValueChange = { selectedActivity = it },
                    label = stringResource(Res.string.packages_label_selected_activity),
                    saveValueKey = "launchComponent_${model.state.selectedPackage}".take(80),
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = stringResource(Res.string.packages_btn_launch),
                    icon = TablerIcons.PlayerPlay,
                    primary = true,
                    enabled = selectedActivity.text.isNotBlank(),
                    onClick = { model.testLaunch(selectedActivity.text) },
                )
            }
        }

        SectionCard(
            title = "Intent extras",
            icon = TablerIcons.Braces,
            modifier = Modifier.weight(1f),
            description = "Key/value pairs passed to the launched activity (read with intent.getStringExtra and similar). " +
                    "The type picks the am flag: String --es, Int --ei, Long --el, Float --ef, Boolean --ez, URI --eu.",
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                TextFieldX(
                    value = key,
                    onValueChange = { key = it },
                    label = stringResource(Res.string.packages_label_key),
                    modifier = Modifier.weight(0.4f),
                )
                TextFieldX(
                    value = value,
                    onValueChange = { value = it },
                    label = stringResource(Res.string.packages_label_value),
                    modifier = Modifier.weight(0.4f),
                )
                Dropdown(
                    options = AmCommands.typesLists,
                    optionsDetails = AmCommands.typesListsDetails,
                    title = stringResource(Res.string.packages_title_type),
                    minWidth = 110.dp,
                    onOptionSelected = { selectedType = it },
                )
                ActionButton(
                    text = stringResource(Res.string.packages_btn_add),
                    icon = TablerIcons.Plus,
                    enabled = key.text.isNotBlank() && value.text.isNotBlank(),
                    onClick = {
                        model.addExtra(key.text, value.text, selectedType)
                        key = TextFieldValue("")
                        value = TextFieldValue("")
                    },
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            if (extrasListOfList.isEmpty()) {
                HelpText("No extras added. The activity is launched without extras.", Modifier.padding(top = 10.dp))
            } else {
                Box(Modifier.padding(top = 8.dp)) {
                    Table(
                        3,
                        stringArrayResource(Res.array.packages_table_columns),
                        extrasListOfList,
                        listOf(0.4f, 0.4f, 0.2f),
                        listOf(0, 1),
                        deleteAction = { model.onExtraDeleteClick(it[0]) }
                    )
                }
            }
        }
    }
}

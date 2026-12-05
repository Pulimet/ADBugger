package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ui.theme.MyColors
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Search
import compose.icons.tablericons.Trash
import model.SettingsEntry
import org.koin.compose.koinInject
import store.AppStore
import terminal.commands.ContentCommands
import terminal.commands.SettingsCommands
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.SearchView
import ui.widgets.SectionCard
import ui.widgets.Table
import ui.widgets.TextFieldX

private class PendingChange(val title: String, val message: String, val run: () -> Unit)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsBrowserTab(model: AppStore = koinInject()) {
    var namespace by remember { mutableStateOf(SettingsCommands.namespaces.first()) }
    var entries by remember { mutableStateOf<List<SettingsEntry>>(emptyList()) }
    var filter by remember { mutableStateOf("") }
    var key by remember { mutableStateOf(TextFieldValue("")) }
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var uri by remember { mutableStateOf(TextFieldValue("")) }
    var queryResult by remember { mutableStateOf<List<String>>(emptyList()) }
    var pending by remember { mutableStateOf<PendingChange?>(null) }

    fun reload() = model.loadSettings(namespace) { entries = it }
    fun guarded(title: String, message: String, run: () -> Unit) {
        if (SettingsCommands.needsConfirmation(namespace)) pending = PendingChange(title, message, run) else run()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Dropdown(
                SettingsCommands.namespaces,
                onOptionSelected = { namespace = it; entries = emptyList() },
                title = "Namespace",
            )
            ActionButton("Load", TablerIcons.Refresh, { reload() }, primary = true)
            SearchView(isButtonVisible = false, label = "Search settings", modifier = Modifier.weight(1f)) { filter = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextFieldX(value = key, onValueChange = { key = it }, label = "Key", modifier = Modifier.weight(1f))
            TextFieldX(value = value, onValueChange = { value = it }, label = "Value", modifier = Modifier.weight(1f))
            ActionButton("Get", TablerIcons.Search, {
                model.getSetting(namespace, key.text) { value = TextFieldValue(it) }
            })
            ActionButton("Put", TablerIcons.Check, {
                guarded("Change $namespace setting?", "settings put $namespace ${key.text} ${value.text}") {
                    model.putSetting(namespace, key.text, value.text) { reload() }
                }
            }, enabled = key.text.isNotBlank(), primary = true)
            ActionButton("Delete", TablerIcons.Trash, {
                guarded("Delete $namespace setting?", "settings delete $namespace ${key.text}") {
                    model.deleteSetting(namespace, key.text) { reload() }
                }
            }, enabled = key.text.isNotBlank(), danger = true)
        }
        HelpText("Click a row to copy its key and fill the fields. Secure and global changes ask for confirmation, a wrong value can break the device.")
        val rows = remember(entries) { entries.map { listOf(it.key, it.value.replace("\n", " ")) } }
        Table(
            columns = 2,
            headerTitlesList = listOf("Key", "Value"),
            tableList = rows,
            weightList = listOf(0.4f, 0.6f),
            copyColumnsList = listOf(0),
            filter = filter,
            onRowClick = { key = TextFieldValue(it[0]); value = TextFieldValue(it[1]) },
            modifier = Modifier.weight(1f),
        )
        SectionCard(title = "Content query", icon = TablerIcons.Search, description = "Read-only content provider query on the first selected target.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextFieldX(value = uri, onValueChange = { uri = it }, label = "content:// URI", modifier = Modifier.weight(1f))
                ActionButton("Query", TablerIcons.Search, { model.contentQuery(uri.text) { queryResult = it } }, primary = true)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                ContentCommands.queryPresets.forEach { (name, preset) ->
                    ActionButton(name, null, { uri = TextFieldValue(preset) })
                }
            }
            if (queryResult.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().height(120.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    queryResult.forEach { Text(it, fontSize = 11.sp, color = MyColors.textPrimary) }
                }
            }
        }
    }

    pending?.let { change ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(change.title) },
            text = { Text(change.message) },
            confirmButton = { TextButton(onClick = { change.run(); pending = null }) { Text("Confirm") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
}

package ui.sections.packages

import ui.navigation.sidebar.MenuItemId
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Code
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Download
import compose.icons.tablericons.Folder
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Upload
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import java.awt.FileDialog as AwtFileDialog

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDataTab(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val data = model.state.appData
    var restoring by remember { mutableStateOf(false) }
    val hasPackage = model.state.selectedPackage != AppStore.PACKAGE_NONE
    val loaded = data.serial.isNotEmpty()

    SectionCard(
        title = "App data",
        icon = TablerIcons.DeviceFloppy,
        description = "Inspect and copy the private data of the selected package. Uses run-as, so only debuggable apps work. " +
                "Backups are tar archives saved under ~/.adbugger/files.",
        modifier = modifier.fillMaxSize().padding(12.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            ActionButton("Load ${model.state.selectedPackage.takeIf { hasPackage } ?: "package"}", TablerIcons.Refresh, { model.loadAppData() }, enabled = hasPackage, primary = true)
            ActionButton("Back up", TablerIcons.Download, { model.backupAppData() }, enabled = loaded)
            ActionButton("Restore", TablerIcons.Upload, { restoring = true }, enabled = loaded)
            ActionButton("Open folder", TablerIcons.Folder, { model.openAppDataFolder() }, enabled = loaded)
        }
        if (!hasPackage) HelpText("Select a package on the Device Packages tab.", Modifier.padding(top = 8.dp), links = mapOf("Device Packages tab" to MenuItemId.PACKAGES))
        data.error?.let { HelpText(it, Modifier.padding(top = 8.dp), color = MyColors.fail) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
            items(data.prefsFiles, key = { "p$it" }) { name ->
                ListRowCard(title = name, icon = TablerIcons.Code, subtitle = "SharedPreferences", selected = name == data.openFile) {
                    RowIconButton(TablerIcons.Code, "View values", onClick = { model.openPrefsFile(name) })
                }
            }
            items(data.databases, key = { "d$it" }) { name ->
                ListRowCard(title = name, icon = TablerIcons.DeviceFloppy, subtitle = "Database") {
                    RowIconButton(TablerIcons.Download, "Pull with its -wal and -shm files", onClick = { model.pullDatabase(name) })
                }
            }
            if (data.openFile.isNotEmpty()) {
                items(data.prefs, key = { "v${it.key}" }) { pref ->
                    ListRowCard(title = pref.key, subtitle = "${pref.type}: ${pref.value}")
                }
            }
        }
    }

    if (restoring) {
        FileDialog(mode = AwtFileDialog.LOAD, title = "Restore a backup (.tar)") { dir, file ->
            restoring = false
            if (!dir.isNullOrEmpty() && !file.isNullOrEmpty()) model.restoreAppData(java.io.File(dir, file))
        }
    }
}

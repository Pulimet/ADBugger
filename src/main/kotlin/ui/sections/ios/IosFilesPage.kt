package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.Download
import compose.icons.tablericons.File
import compose.icons.tablericons.Folder
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Upload
import model.ios.IosFileMode
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import java.awt.FileDialog as AwtFileDialog

@Composable
fun IosFilesPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val ios = model.state.ios
    val controls = model.iosControls
    val files = ios.files
    val targets = model.resolveIosTargets()
    val single = targets.singleOrNull()
    var pushing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val modes = when {
        single == null -> emptyList()
        single.isSimulator -> listOf(IosFileMode.SIM_DATA, IosFileMode.SIM_APP)
        else -> listOf(IosFileMode.DEVICE_APP, IosFileMode.DEVICE_MEDIA)
    }

    if (pushing) {
        FileDialog(mode = AwtFileDialog.LOAD, title = "Choose a file to copy") { dir, file ->
            pushing = false
            if (dir != null && file != null) controls?.pushFile(java.io.File(dir, file))
        }
    }
    pendingDelete?.let { name ->
        ConfirmDialog("Delete $name?", "This removes it from the target.", "Delete", {
            pendingDelete = null
            controls?.deleteFile(name)
        }) { pendingDelete = null }
    }

    CardX(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(Dimensions.cardPadding).fillMaxSize()) {
            SectionCard(
                title = "Files",
                icon = TablerIcons.Folder,
                description = when {
                    single == null -> "Select one iOS target to browse its files."
                    single.isSimulator -> "Browse the simulator data folder or the container of the selected app. Pull copies to Downloads."
                    else -> "Real devices expose the container of development-signed apps through devicectl. Media browsing needs pymobiledevice3."
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    modes.forEach { mode ->
                        ActionButton(mode.label, TablerIcons.Folder, { controls?.openFiles(mode) }, primary = files.mode == mode)
                    }
                }
            }
            if (files.mode != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionButton("Up", TablerIcons.ArrowUp, { controls?.upFolder() }, enabled = files.path.isNotEmpty())
                    ActionButton("Refresh", TablerIcons.Refresh, { controls?.refreshFiles() })
                    ActionButton("Copy file here", TablerIcons.Upload, { pushing = true })
                    HelpText("/" + files.path)
                }
                files.error?.let { HelpText(it) }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(files.entries, key = { it.name }) { entry ->
                        ListRowCard(
                            title = entry.name,
                            icon = if (entry.isDirectory) TablerIcons.Folder else TablerIcons.File,
                            subtitle = if (entry.isDirectory) "" else "${entry.size} bytes",
                            modifier = Modifier,
                        ) {
                            if (entry.isDirectory) ActionButton("Open", TablerIcons.Folder, { controls?.openFolder(entry.name) })
                            RowIconButton(TablerIcons.Download, "Pull to Downloads", { controls?.pullFile(entry.name) })
                            RowIconButton(
                                TablerIcons.Trash,
                                if (controls?.canDeleteFiles == true) "Delete" else "Not supported on this source",
                                { pendingDelete = entry.name },
                                enabled = controls?.canDeleteFiles == true,
                            )
                        }
                    }
                }
            }
        }
    }
}

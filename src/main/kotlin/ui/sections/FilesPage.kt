package ui.sections

import ui.navigation.sidebar.MenuItemId
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.Download
import compose.icons.tablericons.File
import compose.icons.tablericons.Folder
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Upload
import model.FileEntry
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX
import java.awt.FileDialog as AwtFileDialog

@Composable
fun FilesPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val files = model.state.files
    var pathField by remember(files.path) { mutableStateOf(TextFieldValue(files.path)) }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (files.serial.isEmpty()) model.listFiles() }

    SectionCard(
        title = "Files",
        icon = TablerIcons.Folder,
        description = "Browse the first selected device with ls -la. Pull copies a file or a whole folder (only changed files) to ~/.adbugger/files, push uploads into the open folder. " +
                "The app sandbox switch uses run-as, which works for debuggable apps of the selected package.",
        trailing = { Pill(if (files.runAs) "sandbox" else "storage") },
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            ActionButton("Up", TablerIcons.ArrowBackUp, { model.filesUp() }, enabled = files.path != "/")
            TextFieldX(pathField, { pathField = it }, Modifier.weight(1f), label = "Path")
            ActionButton("Go", TablerIcons.Refresh, { model.listFiles(pathField.text.trim()) }, primary = true)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
            ActionButton(
                if (files.runAs) "Browse storage" else "Browse app sandbox",
                TablerIcons.Folder,
                { model.setFilesSandbox(!files.runAs) },
                enabled = files.runAs || model.state.selectedPackage != AppStore.PACKAGE_NONE,
            )
            ActionButton("Push file", TablerIcons.Upload, { picking = true }, enabled = files.serial.isNotEmpty())
            ActionButton("Open pulled files", TablerIcons.Folder, { model.openPulledFilesFolder() })
        }
        val pull = model.state.folderPull
        if (pull.running || pull.summary.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                HelpText(if (pull.running) "Pulling ${pull.remoteRoot}: ${pull.done} of ${pull.total} (${pull.skipped} skipped, ${pull.failed} failed)" else pull.summary, Modifier.weight(1f))
                if (pull.running) ActionButton("Cancel", TablerIcons.Trash, { model.cancelFolderPull() }, danger = true)
            }
        }
        files.error?.let { HelpText(it, Modifier.padding(top = 8.dp), color = MyColors.fail) }
        if (!files.runAs && model.state.selectedPackage == AppStore.PACKAGE_NONE) {
            HelpText("Select a package to browse its private storage.", Modifier.padding(top = 8.dp), links = mapOf("package" to MenuItemId.PACKAGES))
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)
        ) {
            items(files.entries, key = { it.name }) { entry ->
                ListRowCard(
                    modifier = Modifier.clickable(enabled = entry.canOpen) { model.openFileEntry(entry) },
                    title = entry.name + if (entry.isLink) "  ->  ${entry.linkTarget.orEmpty()}" else "",
                    subtitle = "${entry.permissions}  ${if (entry.isDirectory) "" else FileEntry.readableSize(entry.size) + "  "}${entry.modified}",
                    icon = if (entry.canOpen) TablerIcons.Folder else TablerIcons.File,
                ) {
                    RowIconButton(
                        TablerIcons.Download,
                        if (entry.isDirectory) "Pull folder (skips up to date files)" else "Pull to the computer",
                        enabled = !entry.isLink && !pull.running,
                        onClick = { if (entry.isDirectory) model.pullFolderEntry(entry) else model.pullFileEntry(entry) },
                    )
                    RowIconButton(TablerIcons.Trash, "Delete", onClick = { model.deleteFileEntry(entry) })
                }
            }
        }
    }

    if (picking) {
        FileDialog(mode = AwtFileDialog.LOAD, title = "Push a file") { dir, file ->
            picking = false
            if (!dir.isNullOrEmpty() && !file.isNullOrEmpty()) model.pushFileToCurrentFolder(java.io.File(dir, file))
        }
    }
}

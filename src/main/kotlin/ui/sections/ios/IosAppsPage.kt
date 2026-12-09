package ui.sections.ios

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Bookmark
import compose.icons.tablericons.Bookmarks
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Download
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Link
import compose.icons.tablericons.Package
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Star
import compose.icons.tablericons.Trash
import model.DeepLink
import model.ios.IosApp
import model.ios.IosAppFiles
import model.ios.IosAppFilter
import model.ios.filtered
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.LoadingSpinner
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX
import ui.widgets.tabs.Tabs
import java.awt.FileDialog as AwtFileDialog

@Composable
fun IosAppsPage(modifier: Modifier = Modifier) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Tabs(listOf("Apps", "Launcher", "Deep links", "App data"), saveSelectedTabKey = "iosAppsTabs") {
                when (it) {
                    0 -> AppsTab()
                    1 -> LauncherTab()
                    2 -> DeepLinksTab()
                    3 -> AppDataTab()
                }
            }
        }
    }
}

@Composable
private fun AppsTab(model: AppStore = koinInject()) {
    val ios = model.state.ios
    var filter by remember { mutableStateOf(IosAppFilter.USER) }
    var query by remember { mutableStateOf(TextFieldValue("")) }
    var installing by remember { mutableStateOf(false) }
    var confirmUninstall by remember { mutableStateOf(false) }
    val target = model.infoIosTarget
    LaunchedEffect(target?.udid) { if (target != null) model.refreshIosApps() }
    val shown = ios.apps.filtered(filter, query.text)
        .sortedWith(compareByDescending<IosApp> { it.bundleId in ios.favoriteApps }.thenBy { it.name.lowercase() })
    val selected = ios.apps.firstOrNull { it.bundleId == ios.selectedApp }

    if (installing) {
        FileDialog(mode = AwtFileDialog.LOAD, title = "Choose an .app or .ipa") { dir, file ->
            installing = false
            if (dir != null && file != null) model.installIosApp(java.io.File(dir, file).absolutePath)
        }
    }
    if (confirmUninstall && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmUninstall = false },
            title = { Text("Uninstall app?") },
            text = { Text(selected.name) },
            confirmButton = { TextButton(onClick = { confirmUninstall = false; model.uninstallIosApp() }) { Text("Uninstall") } },
            dismissButton = { TextButton(onClick = { confirmUninstall = false }) { Text("Cancel") } },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        SectionCard(
            title = "Apps",
            icon = TablerIcons.Package,
            description = if (target == null) "Connect a device or boot a simulator to see its apps." else "Apps on ${target.name}",
            trailing = {
                Pill("${shown.size}")
                ActionButton("Refresh", TablerIcons.Refresh, { model.refreshIosApps() }, Modifier.padding(start = 8.dp), enabled = target != null)
                ActionButton("Install", TablerIcons.Download, { installing = true }, Modifier.padding(start = 8.dp), enabled = !ios.isAppBusy && target != null)
            },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                TextFieldX(value = query, onValueChange = { query = it }, label = "Search by name or bundle id", modifier = Modifier.weight(1f))
                IosAppFilter.entries.forEach {
                    ActionButton(it.name.lowercase().replaceFirstChar(Char::uppercase), null, { filter = it }, primary = filter == it)
                }
            }
        }

        if (selected != null) {
            SectionCard(
                title = selected.name,
                icon = TablerIcons.Package,
                description = listOf(selected.bundleId, selected.version, selected.build.takeIf { it.isNotEmpty() }?.let { "build $it" })
                    .filterNotNull().filter { it.isNotEmpty() }.joinToString("  "),
                trailing = { if (ios.isAppBusy) LoadingSpinner(Modifier.padding(end = 8.dp).padding(2.dp)) },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    ActionButton("Launch", TablerIcons.PlayerPlay, { model.launchIosApp() }, enabled = !ios.isAppBusy, primary = true)
                    ActionButton("Stop", TablerIcons.PlayerStop, { model.stopIosApp() }, enabled = !ios.isAppBusy)
                    ActionButton("Restart", TablerIcons.Refresh, { model.restartIosApp() }, enabled = !ios.isAppBusy)
                    ActionButton(
                        "Clear data", TablerIcons.Eraser, { model.clearIosAppData() },
                        enabled = !ios.isAppBusy && selected.dataContainer.isNotEmpty(),
                    )
                    ActionButton("Uninstall", TablerIcons.Trash, { confirmUninstall = true }, enabled = !ios.isAppBusy, danger = true)
                }
                if (selected.path.isNotEmpty()) HelpText(selected.path, Modifier.padding(top = 8.dp))
                if (selected.dataContainer.isEmpty() && target?.isSimulator == false) {
                    HelpText("Clear data is available on simulators only.", Modifier.padding(top = 4.dp))
                }
            }
        }

        when {
            ios.isLoadingApps -> LoadingSpinner(Modifier.padding(Dimensions.spinnerPadding).fillMaxWidth())
            shown.isEmpty() -> HelpText(if (target == null) "No target." else "No app matches.", Modifier.padding(start = 4.dp))
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(shown, key = { it.bundleId }) { app ->
                    val favorite = app.bundleId in ios.favoriteApps
                    ListRowCard(
                        title = app.name,
                        subtitle = app.bundleId,
                        icon = TablerIcons.Package,
                        selected = app.bundleId == ios.selectedApp,
                        modifier = Modifier.clickable { model.selectIosApp(app.bundleId) },
                    ) {
                        if (app.version.isNotEmpty()) Pill(app.version, MyColors.textMuted)
                        RowIconButton(
                            if (favorite) TablerIcons.Star else TablerIcons.Bookmark,
                            if (favorite) "Remove from favorites" else "Add to favorites",
                            onClick = { model.toggleIosFavorite(app.bundleId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherTab(model: AppStore = koinInject()) {
    val ios = model.state.ios
    var args by remember { mutableStateOf(TextFieldValue("")) }
    var env by remember { mutableStateOf(TextFieldValue("")) }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState()),
    ) {
        SectionCard(
            title = "Launch with arguments",
            icon = TablerIcons.PlayerPlay,
            description = "Starts the selected app with command line arguments and environment variables. A running copy is restarted.",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                TextFieldX(value = args, onValueChange = { args = it }, label = "Arguments (separated by spaces)", modifier = Modifier.fillMaxWidth())
                TextFieldX(
                    value = env, onValueChange = { env = it }, label = "Environment, one KEY=VALUE per line",
                    modifier = Modifier.fillMaxWidth(), singleLine = false,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActionButton(
                        "Launch", TablerIcons.PlayerPlay, { model.launchIosApp(args.text, env.text) },
                        enabled = ios.selectedApp.isNotEmpty() && !ios.isAppBusy, primary = true,
                    )
                    ActionButton(
                        "Stop all user apps", TablerIcons.PlayerStop, { model.stopAllIosUserApps() },
                        Modifier.padding(start = 8.dp), enabled = !ios.isAppBusy,
                    )
                }
                HelpText(
                    if (ios.selectedApp.isEmpty()) "Select an app on the Apps tab first." else "App: ${ios.selectedApp}. Stop all keeps your favorite apps running.",
                )
            }
        }
    }
}

@Composable
private fun DeepLinksTab(model: AppStore = koinInject()) {
    var url by remember { mutableStateOf(TextFieldValue("")) }
    var title by remember { mutableStateOf(TextFieldValue("")) }
    var editingTitle by remember { mutableStateOf<String?>(null) }
    val saved = model.state.ios.savedDeepLinks

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        SectionCard(
            title = "Open a link",
            icon = TablerIcons.Link,
            description = "Opens a custom scheme (myapp://home) or a universal link on the selected targets, the same as tapping it.",
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                TextFieldX(value = url, onValueChange = { url = it }, label = "Deep link url", modifier = Modifier.weight(1f), saveValueKey = "iosDeepLinkInput")
                ActionButton("Open", TablerIcons.ExternalLink, { model.openIosDeepLink(url.text) }, primary = true, enabled = url.text.isNotBlank())
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                TextFieldX(value = title, onValueChange = { title = it }, label = "Title (to save this link)", modifier = Modifier.weight(1f))
                ActionButton(
                    if (editingTitle != null) "Update" else "Save", TablerIcons.DeviceFloppy,
                    {
                        if (model.saveIosDeepLink(DeepLink(title.text, url.text), editingTitle)) {
                            title = TextFieldValue("")
                            editingTitle = null
                        }
                    },
                    enabled = title.text.isNotBlank() && url.text.isNotBlank(),
                )
            }
        }
        SectionCard(title = "Saved deep links", icon = TablerIcons.Bookmarks, modifier = Modifier.weight(1f), trailing = { Pill("${saved.size}") }) {
            if (saved.isEmpty()) {
                HelpText("Nothing saved yet.", Modifier.padding(top = 10.dp))
                return@SectionCard
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                items(saved, key = { it.title }) { link ->
                    ListRowCard(title = link.title, subtitle = link.url, icon = TablerIcons.Bookmark, selected = link.title == editingTitle) {
                        RowIconButton(TablerIcons.PlayerPlay, "Open", onClick = { url = TextFieldValue(link.url); model.openIosDeepLink(link.url) })
                        RowIconButton(TablerIcons.Pencil, "Edit", onClick = {
                            url = TextFieldValue(link.url)
                            title = TextFieldValue(link.title)
                            editingTitle = link.title
                        })
                        RowIconButton(TablerIcons.Trash, "Delete", onClick = {
                            if (editingTitle == link.title) editingTitle = null
                            model.deleteIosDeepLink(link.title)
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun AppDataTab(model: AppStore = koinInject()) {
    val ios = model.state.ios
    val hasApp = ios.selectedApp.isNotEmpty()
    val isSimulator = model.infoIosTarget?.isSimulator == true
    var restoring by remember { mutableStateOf(false) }
    if (restoring) {
        FileDialog(mode = AwtFileDialog.LOAD, title = "Choose a backup (.tar.gz)") { dir, file ->
            restoring = false
            if (dir != null && file != null) model.restoreIosAppData(java.io.File(dir, file))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        SectionCard(
            title = "App data",
            icon = TablerIcons.Package,
            description = if (hasApp) ios.selectedApp else "Select an app on the Apps tab first.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                ActionButton("Load", TablerIcons.Refresh, { model.loadIosAppData() }, enabled = hasApp, primary = true)
                ActionButton("Pull", TablerIcons.Download, { model.pullIosAppData() }, enabled = hasApp && !ios.isAppBusy)
                ActionButton("Backup", TablerIcons.DeviceFloppy, { model.backupIosAppData() }, enabled = hasApp && isSimulator && !ios.isAppBusy)
                ActionButton("Restore", TablerIcons.ExternalLink, { restoring = true }, enabled = hasApp && isSimulator && !ios.isAppBusy)
            }
            HelpText(
                if (isSimulator) "Pull copies the whole data container to the ADBugger files folder." else "Real devices expose data of development-signed apps only. Pull copies Documents.",
                Modifier.padding(top = 8.dp),
            )
            if (ios.appFilesNote.isNotEmpty()) HelpText(ios.appFilesNote, Modifier.padding(top = 4.dp), MyColors.warn)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
            SectionCard(title = "Preferences and databases", modifier = Modifier.weight(1f), trailing = { Pill("${ios.appFiles.size}") }) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    items(ios.appFiles, key = { it.path }) { entry ->
                        ListRowCard(
                            title = entry.name,
                            subtitle = entry.path,
                            selected = entry.name == ios.openFileName,
                            modifier = Modifier.clickable { model.openIosAppFile(entry) },
                        ) {
                            Pill(if (entry.kind == IosAppFiles.Kind.PREFERENCE) "plist" else "database", MyColors.textMuted)
                        }
                    }
                }
            }
            SectionCard(title = ios.openFileName.ifEmpty { "Preview" }, modifier = Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        ios.openFileContent.ifEmpty { "Select a .plist file to see its values." },
                        color = MyColors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}

package ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.FileExport
import compose.icons.tablericons.FileImport
import compose.icons.tablericons.Keyboard
import model.BuiltInAction
import model.Shortcut
import model.ShortcutAction
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.Pill
import ui.widgets.SectionCard
import ui.widgets.ShortcutField
import ui.widgets.SubHeader
import java.awt.FileDialog as AwtFileDialog

private data class ShortcutRow(val action: ShortcutAction, val title: String, val group: String)

@Composable
fun ShortcutsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var dialogMode by remember { mutableStateOf<Int?>(null) }
    var warnings by remember { mutableStateOf(mapOf<ShortcutAction, String>()) }
    val state = model.state
    val rows = BuiltInAction.entries.filter { it.supportedOn(state.platform) }.map { ShortcutRow(it.action(), it.title, it.group) } +
            state.macros.filter { it.platform == state.platform }.map { ShortcutRow(ShortcutAction.Macro(it.name), it.name, "Macros") } +
            state.customButtons.filter { it.type.supportedOn(state.platform) }.map { ShortcutRow(ShortcutAction.CustomButton(it.name), it.name, "Custom buttons") }
    val groups = rows.groupBy { it.group }

    fun change(row: ShortcutRow, shortcut: Shortcut?) {
        val owner = shortcut?.let { state.shortcuts[it] }
        if (owner != null && owner != row.action) {
            warnings = warnings + (row.action to "$shortcut is already used by ${owner.label()}")
        } else {
            warnings = warnings - row.action
            model.assignShortcut(row.action, shortcut)
        }
    }

    SectionCard(
        title = "Global shortcuts",
        icon = TablerIcons.Keyboard,
        badge = state.shortcuts.size.toString(),
        description = "Click a field and press a key with Ctrl, Alt, Shift or Cmd. Backspace clears it. " +
                "A shortcut can run only one action. They work while other apps are focused " +
                "(on macOS allow ADBugger in Privacy & Security > Accessibility).",
        modifier = modifier.fillMaxSize().padding(top = 8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            ActionButton("Export", TablerIcons.FileExport, { dialogMode = AwtFileDialog.SAVE }, enabled = state.shortcuts.isNotEmpty())
            ActionButton("Import", TablerIcons.FileImport, { dialogMode = AwtFileDialog.LOAD })
            ActionButton(
                "Clear all", TablerIcons.Eraser,
                { warnings = emptyMap(); model.resetShortcuts() },
                enabled = state.shortcuts.isNotEmpty(), danger = true,
            )
        }
        HelpText("No shortcut is set by default. Export saves them to a text file, Import applies such a file.", Modifier.padding(top = 6.dp, bottom = 8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEach { (group, items) ->
                item(key = "group-$group") { SubHeader(group, modifier = Modifier.padding(top = 8.dp)) }
                items(items, key = { it.action.encode() }) { row ->
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(row.title, fontSize = 13.sp, color = MyColors.textPrimary, modifier = Modifier.weight(1f))
                            ShortcutField(
                                shortcut = state.shortcuts.entries.firstOrNull { it.value == row.action }?.key,
                                onChange = { change(row, it) },
                                modifier = Modifier.weight(1f),
                                label = "Shortcut",
                            )
                        }
                        warnings[row.action]?.let { Pill(it, MyColors.warn) }
                    }
                }
            }
        }
    }

    dialogMode?.let { mode ->
        val exporting = mode == AwtFileDialog.SAVE
        FileDialog(
            mode = mode,
            title = if (exporting) "Export shortcuts" else "Import shortcuts",
            defaultFile = if (exporting) "shortcuts.txt" else null,
        ) { dir, file ->
            dialogMode = null
            if (!dir.isNullOrEmpty() && !file.isNullOrEmpty()) {
                if (exporting) model.exportShortcuts(dir + file) else model.importShortcuts(dir + file)
            }
        }
    }
}

package ui.sections
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Bookmarks
import compose.icons.tablericons.Click
import compose.icons.tablericons.Copy
import compose.icons.tablericons.FileExport
import compose.icons.tablericons.FileImport
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Square
import compose.icons.tablericons.SquareCheck
import compose.icons.tablericons.Stack
import compose.icons.tablericons.Trash
import model.Macro
import model.MacroStepType
import store.AppStore
import ui.widgets.ActionButton
import ui.theme.MyColors
import ui.widgets.ExplainLink
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.ShortcutField

@Composable
internal fun SavedMacrosCard(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onEdit: (Macro) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier,
    model: AppStore,
) {
    val state = model.state
    val idle = !state.isMacroRecording && !state.isMacroPlaying
    val macros = state.macros.filter { it.platform == state.platform }
    var shortcutFor by remember { mutableStateOf<String?>(null) }

    SectionCard(
        title = "Saved macros",
        icon = TablerIcons.Bookmarks,
        badge = if (macros.isEmpty()) "" else "${macros.size}",
        trailing = {
            ExplainLink {
                HelpText("Play runs on the selected targets. Click a row to select it for export.", color = MyColors.textSecondary)
                HelpText("Export writes a text file you can share. Import adds the macros from such a file. Macros are stored as plain text, so keep secrets out of them.", Modifier.padding(top = 4.dp), color = MyColors.textSecondary)
            }
        },
        modifier = modifier,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            ActionButton(
                text = if (selected.isEmpty()) "Export all" else "Export ${selected.size}",
                icon = TablerIcons.FileExport,
                enabled = idle && state.macros.isNotEmpty(),
                onClick = onExport,
            )
            ActionButton("Import", TablerIcons.FileImport, onImport, enabled = idle)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (macros.isEmpty()) {
                HelpText("No saved macros yet.", Modifier.align(Alignment.Center))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(macros, key = { it.name }) { macro ->
                    val isSelected = macro.name in selected
                    val shortcut = macro.shortcut?.let { " · $it" } ?: ""
                    Column {
                        ListRowCard(
                            title = macro.name,
                            subtitle = "${macro.steps.size} steps, about ${formatDuration(macro.steps)}$shortcut",
                            icon = if (isSelected) TablerIcons.SquareCheck else TablerIcons.Square,
                            selected = isSelected,
                            modifier = Modifier.clickable { onToggle(macro.name) },
                        ) {
                            RowIconButton(TablerIcons.PlayerPlay, "Play", { model.playMacro(macro.steps) }, idle)
                            RowIconButton(TablerIcons.Copy, "Copy as CLI one-liner", {
                                model.macroCliCommand(macro.steps)?.let(::copyToClipboard)
                            })
                            RowIconButton(TablerIcons.Stack, "Add to the recorder as a step that plays this macro", {
                                model.addMacroStep(MacroStepType.RUN_MACRO, macro.name)
                            }, idle)
                            RowIconButton(TablerIcons.Keyboard, "Set a global keyboard shortcut that plays this macro", {
                                shortcutFor = macro.name.takeIf { it != shortcutFor }
                            })
                            RowIconButton(TablerIcons.Pencil, "Load into the recorder to edit", { onEdit(macro) }, idle)
                            RowIconButton(TablerIcons.Trash, "Delete", { model.deleteMacro(macro.name) }, idle)
                        }
                        if (shortcutFor == macro.name) {
                            ShortcutField(
                                shortcut = macro.shortcut,
                                onChange = { model.setMacroShortcut(macro.name, it) },
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            HelpText(
                                "Works system wide, also from the tray. Backspace clears it. " +
                                    "On macOS allow ADBugger in Privacy & Security > Accessibility.",
                                Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

package ui.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.AlertDialog
import androidx.compose.material.Icon
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowDown
import compose.icons.tablericons.Rocket
import compose.icons.tablericons.Stack
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.Plug
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.Camera
import compose.icons.tablericons.Ban
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.Bookmarks
import compose.icons.tablericons.Check
import compose.icons.tablericons.Click
import compose.icons.tablericons.Clock
import compose.icons.tablericons.HandFinger
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.Eye
import compose.icons.tablericons.FileExport
import compose.icons.tablericons.FileImport
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerRecord
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Square
import compose.icons.tablericons.SquareCheck
import compose.icons.tablericons.Terminal
import compose.icons.tablericons.Trash
import compose.icons.tablericons.X
import model.Macro
import model.MacroPlayOptions
import model.MacroImportReview
import model.MacroPrompt
import model.MacroRunResult
import model.MacroRunStatus
import model.MacroStep
import model.MacroStepType
import org.koin.compose.koinInject
import store.AppStore
import ui.navigation.sidebar.MenuItemId
import ui.theme.MyColors
import ui.widgets.ShortcutField
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import pref.preference
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.StepRow
import ui.widgets.SubHeader
import ui.widgets.TextFieldX
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.FileDialog as AwtFileDialog

@Composable
internal fun MacroImportDialog(review: MacroImportReview, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text("Import macros that run on this computer?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Only import files you trust. These steps will run with your user permissions:")
                review.hostSteps.take(10).forEach { Text(it, maxLines = 2) }
                if (review.hostSteps.size > 10) Text("... and ${review.hostSteps.size - 10} more")
            }
        },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text("Import") } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text("Cancel") } },
    )
}

@Composable
internal fun MacroPromptDialog(prompt: MacroPrompt, onAnswer: (Map<String, String>?) -> Unit) {
    var values by remember(prompt) { mutableStateOf(prompt.labels.associateWith { TextFieldValue("") }) }
    AlertDialog(
        onDismissRequest = { onAnswer(null) },
        title = { Text("Values for this run") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                prompt.labels.forEach { label ->
                    TextFieldX(
                        modifier = Modifier.fillMaxWidth(),
                        value = values.getValue(label),
                        label = label,
                        singleLine = true,
                        onValueChange = { values = values + (label to it) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(values.mapValues { it.value.text }) }) { Text("Play") }
        },
        dismissButton = { TextButton(onClick = { onAnswer(null) }) { Text("Cancel") } },
    )
}

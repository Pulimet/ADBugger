package ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import model.MacroPlayOptions
import model.MacroStep
import org.koin.compose.koinInject
import pref.preference
import store.AppStore
import ui.widgets.FileDialog
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.FileDialog as AwtFileDialog

@Composable
fun MacrosPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var nameInput by remember { mutableStateOf(TextFieldValue("")) }
    var dialogMode by remember { mutableStateOf<Int?>(null) }
    var savedVisiblePref: Boolean by preference("macroSavedVisible", true)
    var savedVisible by remember { mutableStateOf(savedVisiblePref) }
    var selected by remember { mutableStateOf(setOf<String>()) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        RecorderCard(
            nameInput = nameInput,
            onNameChange = { nameInput = it },
            modifier = Modifier.weight(1.3f).fillMaxHeight(),
            model = model,
            savedVisible = savedVisible,
            onToggleSaved = {
                savedVisible = !savedVisible
                savedVisiblePref = savedVisible
            },
        )
        if (savedVisible) SavedMacrosCard(
            selected = selected,
            onToggle = { name -> selected = if (name in selected) selected - name else selected + name },
            onEdit = { macro ->
                model.loadMacroToEditor(macro)
                nameInput = TextFieldValue(macro.name)
            },
            onExport = { dialogMode = AwtFileDialog.SAVE },
            onImport = { dialogMode = AwtFileDialog.LOAD },
            modifier = Modifier.weight(1f).fillMaxHeight(),
            model = model
        )
    }

    model.state.macroPrompt?.let { prompt -> MacroPromptDialog(prompt, model::answerMacroPrompt) }
    model.state.macroImportReview?.let { review -> MacroImportDialog(review, model::confirmMacroImport) }

    dialogMode?.let { mode ->
        val exporting = mode == AwtFileDialog.SAVE
        FileDialog(
            mode = mode,
            title = if (exporting) "Export macros" else "Import macros",
            defaultFile = if (exporting) "macros.txt" else null,
        ) { dir, file ->
            dialogMode = null
            if (!dir.isNullOrEmpty() && !file.isNullOrEmpty()) {
                if (exporting) model.exportMacros(selected, dir + file) else model.importMacros(dir + file)
            }
        }
    }
}


internal fun copyToClipboard(text: String) {
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
}

internal fun formatDuration(steps: List<MacroStep>, options: MacroPlayOptions = MacroPlayOptions()): String {
    val ms = steps.sumOf { (it as? MacroStep.Delay)?.ms?.let(options::delayMs) ?: 0L }
    return if (ms < 1000) "$ms ms" else "%.1f s".format(ms / 1000.0)
}

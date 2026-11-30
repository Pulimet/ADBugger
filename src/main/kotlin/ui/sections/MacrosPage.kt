package ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.awt.FileDialog as AwtFileDialog
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_add_delay
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_clear
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_delete
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_edit
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_play
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_record
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_save
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_stop_play
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_stop_record
import net.alexandroid.adbugger.adbugger.generated.resources.macros_empty_saved
import net.alexandroid.adbugger.adbugger.generated.resources.macros_empty_steps
import net.alexandroid.adbugger.adbugger.generated.resources.macros_hint
import net.alexandroid.adbugger.adbugger.generated.resources.macros_label_delay
import net.alexandroid.adbugger.adbugger.generated.resources.macros_label_name
import net.alexandroid.adbugger.adbugger.generated.resources.macros_saved
import net.alexandroid.adbugger.adbugger.generated.resources.macros_saved_item
import net.alexandroid.adbugger.adbugger.generated.resources.macros_steps
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_export
import net.alexandroid.adbugger.adbugger.generated.resources.macros_btn_import
import net.alexandroid.adbugger.adbugger.generated.resources.macros_export_hint
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.CardX
import ui.widgets.FileDialog
import ui.widgets.TextFieldX
import ui.widgets.buttons.BtnIcon
import ui.widgets.buttons.BtnWithText

@Composable
fun MacrosPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val state = model.state
    var delayInput by remember { mutableStateOf(TextFieldValue("1000")) }
    var nameInput by remember { mutableStateOf(TextFieldValue("")) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var dialogMode by remember { mutableStateOf<Int?>(null) }
    val delayMs = delayInput.text.toLongOrNull()
    val idle = !state.isMacroRecording && !state.isMacroPlaying

    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Text(stringResource(Res.string.macros_hint), color = MyColors.textSecondary)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                BtnWithText(
                    icon = if (state.isMacroRecording) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    description = stringResource(
                        if (state.isMacroRecording) Res.string.macros_btn_stop_record else Res.string.macros_btn_record
                    ),
                    enabled = !state.isMacroPlaying,
                    toggle = state.isMacroRecording,
                    onClick = { model.onMacroRecordToggle() },
                )
                BtnWithText(
                    icon = if (state.isMacroPlaying) Icons.Rounded.Close else Icons.Rounded.PlayArrow,
                    description = stringResource(
                        if (state.isMacroPlaying) Res.string.macros_btn_stop_play else Res.string.macros_btn_play
                    ),
                    enabled = state.isMacroPlaying || (idle && state.macroSteps.isNotEmpty()),
                    toggle = state.isMacroPlaying,
                    onClick = {
                        if (state.isMacroPlaying) model.stopMacro() else model.playMacro(state.macroSteps)
                    },
                )
                BtnWithText(
                    icon = Icons.Rounded.Clear,
                    description = stringResource(Res.string.macros_btn_clear),
                    enabled = idle && state.macroSteps.isNotEmpty(),
                    onClick = { model.clearMacroSteps() },
                )
                TextFieldX(
                    modifier = Modifier.weight(1f),
                    value = delayInput,
                    label = stringResource(Res.string.macros_label_delay),
                    keyboardType = KeyboardType.Number,
                    enabled = !state.isMacroPlaying,
                    onValueChange = { delayInput = it },
                )
                BtnIcon(
                    icon = Icons.Rounded.Add,
                    enabled = !state.isMacroPlaying && delayMs != null && delayMs > 0,
                    onClick = { model.addMacroDelay(delayMs!!) },
                    description = stringResource(Res.string.macros_btn_add_delay),
                )
            }

            Text(stringResource(Res.string.macros_steps, state.macroSteps.size), color = MyColors.textPrimary)
            if (state.macroSteps.isEmpty()) {
                Text(stringResource(Res.string.macros_empty_steps), color = MyColors.textMuted)
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(state.macroSteps) { index, step ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "${index + 1}. ${step.label()}",
                            color = MyColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        BtnIcon(
                            icon = Icons.Rounded.Delete,
                            enabled = idle,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = { model.removeMacroStep(index) },
                            description = stringResource(Res.string.macros_btn_delete),
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.weight(1f),
                    value = nameInput,
                    label = stringResource(Res.string.macros_label_name),
                    onValueChange = { nameInput = it },
                )
                BtnIcon(
                    icon = Icons.Rounded.Check,
                    modifier = Modifier.padding(start = 8.dp),
                    enabled = idle && nameInput.text.isNotBlank() && state.macroSteps.isNotEmpty(),
                    onClick = { model.saveMacro(nameInput.text) },
                    description = stringResource(Res.string.macros_btn_save),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(Res.string.macros_saved),
                    color = MyColors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                BtnWithText(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    description = stringResource(Res.string.macros_btn_export),
                    enabled = idle && state.macros.isNotEmpty(),
                    onClick = { dialogMode = AwtFileDialog.SAVE },
                )
                BtnWithText(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    description = stringResource(Res.string.macros_btn_import),
                    enabled = idle,
                    onClick = { dialogMode = AwtFileDialog.LOAD },
                )
            }
            if (state.macros.isNotEmpty()) {
                Text(stringResource(Res.string.macros_export_hint), color = MyColors.textMuted)
            }
            if (state.macros.isEmpty()) {
                Text(stringResource(Res.string.macros_empty_saved), color = MyColors.textMuted)
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(state.macros) { _, macro ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(
                            checked = macro.name in selected,
                            onCheckedChange = { selected = if (it) selected + macro.name else selected - macro.name },
                            colors = CheckboxDefaults.colors(checkedColor = MyColors.accent),
                        )
                        Text(
                            stringResource(Res.string.macros_saved_item, macro.name, macro.steps.size),
                            color = MyColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        BtnIcon(
                            icon = Icons.Rounded.PlayArrow,
                            enabled = idle,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = { model.playMacro(macro.steps) },
                            description = stringResource(Res.string.macros_btn_play),
                        )
                        BtnIcon(
                            icon = Icons.Rounded.Edit,
                            enabled = idle,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = {
                                model.loadMacroToEditor(macro)
                                nameInput = TextFieldValue(macro.name)
                            },
                            description = stringResource(Res.string.macros_btn_edit),
                        )
                        BtnIcon(
                            icon = Icons.Rounded.Delete,
                            enabled = idle,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = { model.deleteMacro(macro.name) },
                            description = stringResource(Res.string.macros_btn_delete),
                        )
                    }
                }
            }
        }
    }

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

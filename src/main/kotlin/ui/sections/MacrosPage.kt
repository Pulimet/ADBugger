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
fun MacrosPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var nameInput by remember { mutableStateOf(TextFieldValue("")) }
    var dialogMode by remember { mutableStateOf<Int?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        RecorderCard(
            nameInput = nameInput,
            onNameChange = { nameInput = it },
            modifier = Modifier.weight(1.3f).fillMaxHeight(),
            model = model
        )
        SavedMacrosCard(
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

@Composable
private fun MacroImportDialog(review: MacroImportReview, onAnswer: (Boolean) -> Unit) {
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
private fun MacroPromptDialog(prompt: MacroPrompt, onAnswer: (Map<String, String>?) -> Unit) {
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

@Composable
private fun RecorderCard(
    nameInput: TextFieldValue,
    onNameChange: (TextFieldValue) -> Unit,
    modifier: Modifier,
    model: AppStore,
) {
    val state = model.state
    val idle = !state.isMacroRecording && !state.isMacroPlaying
    var stepType by remember { mutableStateOf(MacroStepType.SHELL) }
    var stepInput by remember { mutableStateOf(TextFieldValue("")) }
    val newStep = stepType.create(stepInput.text)
    var hideHelpPref: Boolean by preference("macroHideRecorderHelp", false)
    var hideHelp by remember { mutableStateOf(hideHelpPref) }

    SectionCard(
        title = "Recorder",
        icon = TablerIcons.PlayerRecord,
        description = "Records what you send to the device, with the time between actions, so you can replay it later.",
        modifier = modifier,
        trailing = {
            when {
                state.isMacroRecording -> Pill("Recording", MyColors.fail)
                state.isMacroPlaying -> Pill("Playing")
                else -> {}
            }
            RowIconButton(
                if (hideHelp) TablerIcons.ChevronDown else TablerIcons.ChevronUp,
                if (hideHelp) "Show instructions" else "Hide instructions",
                onClick = {
                    hideHelp = !hideHelp
                    hideHelpPref = hideHelp
                },
            )
        }
    ) {
        if (!hideHelp) Column(Modifier.padding(top = 10.dp)) {
            StepRow(1, "Press Record.")
            StepRow(2, "Use Remote input and On-screen keys or the top bar buttons. Taps, swipes, keys and text are captured. Touches made on the device itself are only captured with \"Record device touches\" on.", links = mapOf("Remote input" to MenuItemId.KEYBOARD, "On-screen keys" to MenuItemId.KEYBOARD))
            StepRow(3, "Press Stop, then reorder, edit or add steps below, give the macro a name and save it.")
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            ActionButton(
                text = if (state.isMacroRecording) "Stop recording" else "Record",
                icon = if (state.isMacroRecording) TablerIcons.PlayerStop else TablerIcons.PlayerRecord,
                primary = true,
                danger = state.isMacroRecording,
                enabled = !state.isMacroPlaying,
                onClick = model::onMacroRecordToggle,
            )
            ActionButton(
                text = if (state.isMacroPlaying) "Stop" else "Play",
                icon = if (state.isMacroPlaying) TablerIcons.PlayerStop else TablerIcons.PlayerPlay,
                enabled = state.isMacroPlaying || (idle && state.macroSteps.isNotEmpty()),
                onClick = { if (state.isMacroPlaying) model.stopMacro() else model.playMacro(state.macroSteps) },
            )
            ActionButton(
                text = "Clear",
                icon = TablerIcons.Eraser,
                enabled = idle && state.macroSteps.isNotEmpty(),
                onClick = model::clearMacroSteps,
            )
            ActionButton(
                text = "Copy as CLI",
                icon = TablerIcons.Copy,
                enabled = state.macroSteps.isNotEmpty(),
                onClick = { model.macroCliCommand(state.macroSteps)?.let(::copyToClipboard) },
            )
        }
        Row(modifier = Modifier.padding(top = 8.dp)) {
            OptionSwitch(
                title = "Independent timelines",
                help = "Each device replays at its own pace, so a slow device does not hold back the others.",
                checked = state.isMacroIndependentTimelines,
                enabled = !state.isMacroPlaying,
                onChange = model::setMacroIndependentTimelines,
                modifier = Modifier.weight(1f),
            )
            OptionSwitch(
                title = "Stop on error",
                help = "A device that fails a step skips the rest of the macro. Other devices continue.",
                checked = state.isMacroStopOnError,
                enabled = !state.isMacroPlaying,
                onChange = model::setMacroStopOnError,
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.padding(top = 8.dp)) {
            OptionSwitch(
                title = "Record device touches",
                help = "Taps, swipes and long presses made on the first target's screen are recorded too. " +
                    "Hold the device in its natural orientation.",
                checked = state.isMacroRecordTouches,
                enabled = !state.isMacroRecording,
                onChange = model::setMacroRecordTouches,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.weight(1f))
        }
        PlayOptionsRow(state.macroPlayOptions, onChange = model::setMacroPlayOptions)

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) {
            SubHeader("Steps")
            Spacer(Modifier.width(8.dp))
            Pill("${state.macroSteps.size}")
            if (state.macroSteps.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Pill("about ${formatDuration(state.macroSteps, state.macroPlayOptions)} per run", MyColors.textSecondary)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.macroSteps.isEmpty()) {
                HelpText("No steps yet. Record some, or add steps below.", Modifier.align(Alignment.Center))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(state.macroSteps) { index, step ->
                    StepItem(
                        index = index,
                        step = step,
                        isLast = index == state.macroSteps.lastIndex,
                        enabled = idle,
                        onMove = { to -> model.moveMacroStep(index, to) },
                        onUpdate = { model.updateMacroStep(index, it) },
                        onDelete = { model.removeMacroStep(index) },
                    )
                }
            }
        }

        if (state.macroRunResults.isNotEmpty()) {
            RunResults(state.macroRunResults)
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp)
        ) {
            Dropdown(
                options = MacroStepType.entries.map { it.title },
                title = "Step type",
                initialSelection = stepType.title,
                minWidth = 130.dp,
                onOptionSelected = { title ->
                    stepType = MacroStepType.entries.first { it.title == title }
                    stepInput = TextFieldValue(if (stepType == MacroStepType.DELAY) "1000" else "")
                },
            )
            TextFieldX(
                modifier = Modifier.weight(1f),
                value = stepInput,
                label = stepType.hint,
                singleLine = true,
                enabled = !state.isMacroPlaying,
                isError = stepInput.text.isNotBlank() && newStep == null,
                onValueChange = { stepInput = it },
            )
            ActionButton(
                text = "Add step",
                icon = TablerIcons.Plus,
                enabled = !state.isMacroPlaying && newStep != null,
                onClick = {
                    if (model.addMacroStep(stepType, stepInput.text) && stepType != MacroStepType.DELAY) {
                        stepInput = TextFieldValue("")
                    }
                },
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp)
        ) {
            TextFieldX(
                modifier = Modifier.weight(1f),
                value = nameInput,
                label = "Macro name",
                singleLine = true,
                onValueChange = onNameChange,
            )
            ActionButton(
                text = "Save",
                icon = TablerIcons.DeviceFloppy,
                primary = true,
                enabled = idle && nameInput.text.isNotBlank() && state.macroSteps.isNotEmpty(),
                onClick = { model.saveMacro(nameInput.text) },
            )
        }
        HelpText(
            "Saving with an existing name replaces that macro. Copy as CLI gives a one-liner for the selected targets, or all connected devices when none is selected. " +
                "Taps and swipes are saved as screen percentages, so they land in the same spot on any resolution. " +
                "Step text can use \${package} (the selected package), \${serial} (each device) and \${text:Label} (asked before each run).",
            Modifier.padding(top = 4.dp)
        )
    }
}

// Changes apply from the next run
@Composable
private fun PlayOptionsRow(options: MacroPlayOptions, onChange: (MacroPlayOptions) -> Unit) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 8.dp)
    ) {
        // Keyed so the dropdowns show the saved values once they load
        key(options) {
            Dropdown(
                options = MacroPlayOptions.REPEATS.map(MacroPlayOptions::repeatLabel),
                title = "Repeat",
                initialSelection = MacroPlayOptions.repeatLabel(options.repeat),
                minWidth = 140.dp,
                onOptionSelected = { label ->
                    onChange(options.copy(repeat = MacroPlayOptions.REPEATS.first { MacroPlayOptions.repeatLabel(it) == label }))
                },
            )
            Dropdown(
                options = MacroPlayOptions.SPEEDS.map(MacroPlayOptions::speedLabel),
                title = "Speed",
                initialSelection = MacroPlayOptions.speedLabel(options.speed),
                minWidth = 90.dp,
                onOptionSelected = { label ->
                    onChange(options.copy(speed = MacroPlayOptions.SPEEDS.first { MacroPlayOptions.speedLabel(it) == label }))
                },
            )
        }
        HelpText("Speed changes the waits between steps. Waits for a condition keep their timeout.", Modifier.weight(1f).padding(bottom = 6.dp))
    }
}

@Composable
private fun OptionSwitch(
    title: String,
    help: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MyColors.accent,
                checkedTrackColor = MyColors.accent,
            ),
        )
        Column(Modifier.padding(start = 4.dp, end = 8.dp)) {
            Text(title, color = MyColors.textPrimary, fontSize = 13.sp)
            HelpText(help)
        }
    }
}

@Composable
private fun RunResults(results: List<MacroRunResult>) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
        SubHeader("Last run")
        Spacer(Modifier.width(8.dp))
        val passed = results.count { it.status == MacroRunStatus.PASSED }
        Pill("$passed/${results.size} passed", if (passed == results.size) MyColors.ok else MyColors.textSecondary)
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp)
    ) {
        items(results, key = { it.serial }) { result ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.width(64.dp)) { Pill(result.status.label, result.status.color()) }
                Text(
                    result.serial,
                    color = MyColors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(150.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val details = buildList {
                    result.failedStepIndex?.let { step ->
                        add("failed at step ${step + 1}" + (result.failedRun?.takeIf { it > 1 }?.let { " in run $it" } ?: ""))
                    }
                    if (result.runs > 1) add("${result.runs} runs")
                    if (result.status != MacroRunStatus.RUNNING) add("%.1f s".format(result.durationMs / 1000.0))
                    result.lastOutput.lastOrNull()?.let { add(it) }
                }.joinToString(" · ")
                Text(
                    details,
                    color = MyColors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun MacroRunStatus.color() = when (this) {
    MacroRunStatus.RUNNING -> MyColors.accent
    MacroRunStatus.PASSED -> MyColors.ok
    MacroRunStatus.FAILED -> MyColors.fail
    MacroRunStatus.STOPPED -> MyColors.warn
}

@Composable
private fun StepItem(
    index: Int,
    step: MacroStep,
    isLast: Boolean,
    enabled: Boolean,
    onMove: (Int) -> Unit,
    onUpdate: (MacroStep) -> Unit,
    onDelete: () -> Unit,
) {
    val isDelay = step is MacroStep.Delay
    var editValue by remember(step) { mutableStateOf<TextFieldValue?>(null) }
    val editing = editValue != null && enabled
    val edited = editValue?.text?.let(step::withEditText)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp)
    ) {
        Text(
            "${index + 1}",
            fontSize = 11.sp,
            color = MyColors.textMuted,
            modifier = Modifier.width(28.dp)
        )
        Icon(
            when (step) {
                is MacroStep.Delay -> TablerIcons.Clock
                is MacroStep.Tap -> TablerIcons.Click
                is MacroStep.Swipe -> TablerIcons.HandFinger
                is MacroStep.Command -> TablerIcons.Terminal
                is MacroStep.Adb -> TablerIcons.Plug
                is MacroStep.Local -> TablerIcons.DeviceDesktop
                is MacroStep.LaunchApp -> TablerIcons.Rocket
                is MacroStep.StopApp -> TablerIcons.Ban
                is MacroStep.Screenshot -> TablerIcons.Camera
                is MacroStep.RunMacro -> TablerIcons.Stack
                is MacroStep.Wait -> TablerIcons.Eye
                is MacroStep.Assert -> TablerIcons.ShieldCheck
            },
            null,
            tint = if (isDelay) MyColors.textMuted else MyColors.accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        if (editing) {
            TextFieldX(
                modifier = Modifier.weight(1f),
                value = editValue!!,
                label = step.type.hint,
                singleLine = true,
                isError = edited == null,
                keyboardType = if (step is MacroStep.Delay) KeyboardType.Number else KeyboardType.Text,
                onValueChange = { editValue = it },
            )
            RowIconButton(TablerIcons.Check, "Apply", {
                edited?.let(onUpdate)
                editValue = null
            }, edited != null)
            RowIconButton(TablerIcons.X, "Cancel", { editValue = null })
        } else {
            Text(
                step.label(),
                fontSize = 12.sp,
                fontFamily = if (isDelay) FontFamily.Default else FontFamily.Monospace,
                color = if (isDelay) MyColors.textMuted else MyColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            RowIconButton(TablerIcons.ArrowUp, "Move up", { onMove(index - 1) }, enabled && index > 0)
            RowIconButton(TablerIcons.ArrowDown, "Move down", { onMove(index + 1) }, enabled && !isLast)
            RowIconButton(TablerIcons.Pencil, "Edit step", { editValue = TextFieldValue(step.editText()) }, enabled)
            RowIconButton(TablerIcons.Trash, "Remove step", onDelete, enabled)
        }
    }
}

@Composable
private fun SavedMacrosCard(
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
    var shortcutFor by remember { mutableStateOf<String?>(null) }

    SectionCard(
        title = "Saved macros",
        icon = TablerIcons.Bookmarks,
        badge = if (state.macros.isEmpty()) "" else "${state.macros.size}",
        description = "Play runs on the selected targets. Click a row to select it for export.",
        modifier = modifier,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            ActionButton(
                text = if (selected.isEmpty()) "Export all" else "Export ${selected.size}",
                icon = TablerIcons.FileExport,
                enabled = idle && state.macros.isNotEmpty(),
                onClick = onExport,
            )
            ActionButton("Import", TablerIcons.FileImport, onImport, enabled = idle)
        }
        HelpText(
            "Export writes a text file you can share. Import adds the macros from such a file. Macros are stored as plain text, so keep secrets out of them.",
            Modifier.padding(top = 6.dp, bottom = 10.dp)
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.macros.isEmpty()) {
                HelpText("No saved macros yet.", Modifier.align(Alignment.Center))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.macros, key = { it.name }) { macro ->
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

private fun copyToClipboard(text: String) {
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
}

private fun formatDuration(steps: List<MacroStep>, options: MacroPlayOptions = MacroPlayOptions()): String {
    val ms = steps.sumOf { (it as? MacroStep.Delay)?.ms?.let(options::delayMs) ?: 0L }
    return if (ms < 1000) "$ms ms" else "%.1f s".format(ms / 1000.0)
}

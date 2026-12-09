package ui.sections
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.LayoutSidebarRight
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerRecord
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Plus
import model.Macro
import model.MacroStepType
import pref.preference
import store.AppStore
import ui.navigation.sidebar.MenuItemId
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.ExplainLink
import ui.widgets.HelpText
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.StepRow
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecorderCard(
    nameInput: TextFieldValue,
    onNameChange: (TextFieldValue) -> Unit,
    modifier: Modifier,
    model: AppStore,
    savedVisible: Boolean,
    onToggleSaved: () -> Unit,
) {
    val state = model.state
    val idle = !state.isMacroRecording && !state.isMacroPlaying
    val platform = state.platform
    val stepTypes = MacroStepType.entries.filter { it.supportedOn(platform) }
    var stepType by remember(platform) { mutableStateOf(MacroStepType.SHELL) }
    var stepInput by remember { mutableStateOf(TextFieldValue("")) }
    val newStep = stepType.create(stepInput.text)

    SectionCard(
        title = "Recorder",
        icon = TablerIcons.PlayerRecord,
        modifier = modifier,
        trailing = {
            when {
                state.isMacroRecording -> Pill("Recording", MyColors.fail)
                state.isMacroPlaying -> Pill("Playing")
                else -> {}
            }
            ExplainLink(Modifier.padding(horizontal = 8.dp)) { RecorderHelp() }
            RowIconButton(
                TablerIcons.LayoutSidebarRight,
                if (savedVisible) "Hide saved macros" else "Show saved macros",
                onToggleSaved,
            )
        }
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp)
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
        FlowRow(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OptionSwitch(
                title = "Independent timelines",
                help = "Each device replays at its own pace, so a slow device does not hold back the others.",
                checked = state.isMacroIndependentTimelines,
                enabled = !state.isMacroPlaying,
                onChange = model::setMacroIndependentTimelines,
            )
            OptionSwitch(
                title = "Stop on error",
                help = "A device that fails a step skips the rest of the macro. Other devices continue.",
                checked = state.isMacroStopOnError,
                enabled = !state.isMacroPlaying,
                onChange = model::setMacroStopOnError,
            )
            OptionSwitch(
                title = "Record device touches",
                help = "Taps, swipes and long presses made on the first target's screen are recorded too. " +
                    "Hold the device in its natural orientation.",
                checked = state.isMacroRecordTouches,
                enabled = !state.isMacroRecording,
                onChange = model::setMacroRecordTouches,
            )
        }
        PlayOptionsRow(state.macroPlayOptions, onChange = model::setMacroPlayOptions)

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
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
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Dropdown(
                options = stepTypes.map { it.titleOn(platform) },
                initialSelection = stepType.titleOn(platform),
                minWidth = 130.dp,
                height = 34.dp,
                onOptionSelected = { title ->
                    stepType = stepTypes.first { it.titleOn(platform) == title }
                    stepInput = TextFieldValue(if (stepType == MacroStepType.DELAY) "1000" else "")
                },
            )
            TextFieldX(
                modifier = Modifier.weight(1f),
                value = stepInput,
                label = stepType.hintOn(platform),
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
            modifier = Modifier.padding(top = 6.dp)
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
            ExplainLink { SaveHelp() }
        }
    }
}

@Composable
private fun RecorderHelp() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HelpText("Records what you send to the device, with the time between actions, so you can replay it later.", color = MyColors.textPrimary)
        StepRow(1, "Press Record.")
        StepRow(2, "Use Remote input and On-screen keys (Keyboard page) or the top bar buttons. Taps, swipes, keys and text are captured. Touches made on the device itself are only captured with \"Record device touches\" on.")
        StepRow(3, "Press Stop, then reorder, edit or add steps below, give the macro a name and save it.")
    }
}

@Composable
private fun SaveHelp() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HelpText("Saving with an existing name replaces that macro.", color = MyColors.textSecondary)
        HelpText("Copy as CLI gives a one-liner for the selected targets, or all connected devices when none is selected.", color = MyColors.textSecondary)
        HelpText("Taps and swipes are saved as screen percentages, so they land in the same spot on any resolution.", color = MyColors.textSecondary)
        HelpText("Step text can use \${package} (the selected package), \${serial} (each device) and \${text:Label} (asked before each run).", color = MyColors.textSecondary)
    }
}

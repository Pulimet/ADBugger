package ui.sections
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Icon
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowDown
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Link
import compose.icons.tablericons.Camera
import compose.icons.tablericons.Check
import compose.icons.tablericons.Click
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.Eye
import compose.icons.tablericons.HandFinger
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.Plug
import compose.icons.tablericons.Rocket
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.Stack
import compose.icons.tablericons.Terminal
import compose.icons.tablericons.Trash
import compose.icons.tablericons.X
import model.MacroPlayOptions
import model.MacroStep
import ui.theme.MyColors
import ui.widgets.Dropdown
import ui.widgets.ExplainLink
import ui.widgets.HelpText
import ui.widgets.RowIconButton
import ui.widgets.TooltipX
import ui.widgets.TextFieldX


// Changes apply from the next run
@Composable
internal fun PlayOptionsRow(options: MacroPlayOptions, onChange: (MacroPlayOptions) -> Unit) {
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
        ExplainLink(Modifier.padding(bottom = 8.dp)) {
            HelpText("Speed changes the waits between steps. Waits for a condition keep their timeout.", color = MyColors.textSecondary)
        }
    }
}

@Composable
internal fun OptionSwitch(
    title: String,
    help: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    TooltipX(help, enabled = true) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
            // The Switch keeps its 34x24 layout size, so scale it down inside a smaller box
            Box(Modifier.size(width = 26.dp, height = 16.dp), contentAlignment = Alignment.Center) {
                Switch(
                    checked = checked,
                    onCheckedChange = onChange,
                    enabled = enabled,
                    modifier = Modifier.requiredSize(34.dp, 24.dp).scale(0.72f),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MyColors.accent,
                        checkedTrackColor = MyColors.accent,
                    ),
                )
            }
            Text(title, color = MyColors.textPrimary, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, end = 12.dp))
        }
    }
}

@Composable
internal fun StepItem(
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
                is MacroStep.OpenUrl -> TablerIcons.Link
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

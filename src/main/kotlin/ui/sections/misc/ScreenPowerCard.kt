package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Battery
import compose.icons.tablericons.Check
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Send
import compose.icons.tablericons.X
import model.PowerControls
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenPowerCard(model: AppStore, modifier: Modifier = Modifier) {
    var custom by remember { mutableStateOf(TextFieldValue("")) }
    var current by remember { mutableStateOf("") }
    SectionCard(
        title = "Screen, power and volume",
        icon = TablerIcons.Battery,
        description = "Keep the screen on, change the timeout and set volumes. Applied to the selected targets (or all).",
        modifier = modifier,
    ) {
        SubHeader("Stay awake while charging", modifier = Modifier.padding(top = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PowerControls.stayOnModes.forEach { mode ->
                val label = when (mode) { "true" -> "Any power"; "false" -> "Off"; else -> mode.uppercase() }
                ActionButton(label, null, { model.setStayAwake(mode) })
            }
        }

        SubHeader("Screen timeout", modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PowerControls.timeoutPresets.forEach { (label, ms) -> ActionButton(label, null, { model.setScreenTimeout(ms) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            TextFieldX(value = custom, onValueChange = { custom = it }, label = "Custom seconds", modifier = Modifier.weight(1f))
            ActionButton("Set", TablerIcons.Send, {
                PowerControls.parseTimeoutSeconds(custom.text)?.let(model::setScreenTimeout)
            }, enabled = PowerControls.parseTimeoutSeconds(custom.text) != null, primary = true)
            ActionButton("Read current", TablerIcons.Refresh, { model.readScreenTimeout { current = it } })
        }
        if (current.isNotEmpty()) HelpText("Current timeout: $current ms")

        SubHeader("Volume", modifier = Modifier.padding(top = 8.dp))
        PowerControls.VolumeStream.entries.forEach { stream -> VolumeRow(model, stream) }
        HelpText("Uses cmd media_session (Android 11 or newer). Older devices fall back to volume keys for the media stream.")

        SubHeader("Doze", modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Disable doze", TablerIcons.X, { model.setDoze(false) })
            ActionButton("Enable doze", TablerIcons.Check, { model.setDoze(true) })
        }
        HelpText("Advanced. Disabling doze stops idle battery saving until you enable it again or reboot.")
    }
}

@Composable
private fun VolumeRow(model: AppStore, stream: PowerControls.VolumeStream) {
    var min by remember { mutableStateOf(stream.defaultMin) }
    var max by remember { mutableStateOf(stream.defaultMax) }
    var level by remember { mutableStateOf(5f.coerceIn(min.toFloat(), max.toFloat())) }
    var committed by remember { mutableStateOf(level.toInt()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stream.label, fontSize = 12.sp, color = MyColors.textSecondary, modifier = Modifier.width(56.dp))
        Slider(
            value = level,
            onValueChange = { level = it },
            onValueChangeFinished = {
                val target = level.toInt()
                model.setVolume(stream, target, committed, min, max)
                committed = target
            },
            valueRange = min.toFloat()..max.toFloat(),
            steps = (max - min - 1).coerceAtLeast(0),
            colors = SliderDefaults.colors(thumbColor = MyColors.accent, activeTrackColor = MyColors.accent),
            modifier = Modifier.weight(1f),
        )
        Text(level.toInt().toString(), fontSize = 12.sp, color = MyColors.textPrimary, modifier = Modifier.width(24.dp))
        ActionButton("Read", TablerIcons.Refresh, {
            model.readVolume(stream) { value -> value?.let { min = it.min; max = it.max; level = it.level.toFloat(); committed = it.level } }
        })
    }
}

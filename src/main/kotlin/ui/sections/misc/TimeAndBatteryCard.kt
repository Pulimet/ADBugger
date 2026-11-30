package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.BatteryCharging
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Plug
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Send
import model.Simulation
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeAndBatteryCard(model: AppStore, modifier: Modifier = Modifier) {
    var locale by remember { mutableStateOf(TextFieldValue("")) }
    var zone by remember { mutableStateOf(TextFieldValue("")) }
    var date by remember { mutableStateOf(TextFieldValue("")) }
    var level by remember { mutableStateOf(TextFieldValue("")) }
    SectionCard(
        title = "Locale, time and battery",
        icon = TablerIcons.Clock,
        description = "Check formatting, time zones, date changes and low battery. Applied to the selected targets (or all).",
        modifier = modifier,
    ) {
        SubHeader("Language", modifier = Modifier.padding(top = 4.dp))
        InputRow(locale, { locale = it }, "en-US", "Set", { model.setLocale(locale.text) })
        Presets(Simulation.localePresets) { locale = TextFieldValue(it); model.setLocale(it) }

        SubHeader("Time zone", modifier = Modifier.padding(top = 8.dp))
        InputRow(zone, { zone = it }, "Europe/Paris", "Set", { model.setTimeZone(zone.text) })
        Presets(Simulation.timeZonePresets) { zone = TextFieldValue(it); model.setTimeZone(it) }

        SubHeader("Date and time", modifier = Modifier.padding(top = 8.dp))
        InputRow(date, { date = it }, Simulation.DATE_PATTERN, "Set", { model.setDateTime(date.text) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Back to automatic", TablerIcons.Refresh, model::restoreAutoTime)
        }
        HelpText("Setting a date or time zone turns automatic time off. The date uses this computer's time zone.")

        SubHeader("Battery", modifier = Modifier.padding(top = 8.dp))
        InputRow(level, { level = it }, "0 to 100", "Set level", { model.setBatteryLevel(level.text) })
        Presets(Simulation.batteryPresets.map { "$it%" }) {
            level = TextFieldValue(it.removeSuffix("%")); model.setBatteryLevel(level.text)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Unplug", TablerIcons.Plug, model::batteryUnplug)
            ActionButton("Reset", TablerIcons.BatteryCharging, model::batteryReset)
        }
        HelpText("Reset gives control back to the real battery.")
    }
}

@Composable
private fun InputRow(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    label: String,
    button: String,
    onApply: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp),
    ) {
        TextFieldX(value = value, onValueChange = onChange, label = label, modifier = Modifier.weight(1f))
        ActionButton(button, TablerIcons.Send, onApply, primary = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Presets(items: List<String>, onClick: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 6.dp),
    ) {
        items.forEach { ActionButton(it, null, { onClick(it) }) }
    }
}

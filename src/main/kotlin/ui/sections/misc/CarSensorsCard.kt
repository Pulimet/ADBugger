package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Check
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Settings
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader

@Composable
fun CarSensorsCard(model: AppStore, modifier: Modifier = Modifier) {
    var sensors by remember { mutableStateOf("") }
    SectionCard(
        title = "Car mode and sensors",
        icon = TablerIcons.Settings,
        description = "Switch the UI mode and block the microphone or camera at the system level.",
        modifier = modifier,
    ) {
        SubHeader("Car mode", modifier = Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Enable", TablerIcons.Check, { model.setCarMode(true) }, primary = true)
            ActionButton("Disable", TablerIcons.Ban, { model.setCarMode(false) })
        }
        HelpText("Runs cmd uimode car. Needs Android 10 or newer.")
        SubHeader("Sensor privacy", modifier = Modifier.padding(top = 8.dp))
        CmdSensors.forEach { sensor ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                ActionButton("Block $sensor", TablerIcons.Ban, { model.setSensorBlocked(sensor, true) }, danger = true)
                ActionButton("Allow $sensor", TablerIcons.Check, { model.setSensorBlocked(sensor, false) })
            }
        }
        HelpText("Runs cmd sensor_privacy for user 0. Needs Android 12 or newer, and some builds reject it for the shell user.")
        SubHeader("Sensors", modifier = Modifier.padding(top = 8.dp))
        ActionButton("Read sensor list", TablerIcons.Refresh, { model.loadSensorSummary { sensors = it } })
        if (sensors.isNotEmpty()) Text(sensors, fontSize = 12.sp, color = MyColors.textPrimary, modifier = Modifier.padding(top = 6.dp))
    }
}

private val CmdSensors = terminal.commands.CmdCommands.SENSORS

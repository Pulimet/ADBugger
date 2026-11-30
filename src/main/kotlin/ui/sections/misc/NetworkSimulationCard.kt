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
import compose.icons.tablericons.Check
import compose.icons.tablericons.Send
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Wifi
import compose.icons.tablericons.X
import store.AppStore
import terminal.commands.EmulatorCommands
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkSimulationCard(model: AppStore, modifier: Modifier = Modifier) {
    var proxy by remember { mutableStateOf(TextFieldValue("")) }
    SectionCard(
        title = "Network simulation",
        icon = TablerIcons.Wifi,
        description = "Test slow, flaky or offline networks. Applied to the selected targets (or all when none is selected).",
        modifier = modifier,
    ) {
        SubHeader("Mobile data", modifier = Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Turn on", TablerIcons.Check, model::onMobileDataOn, primary = true)
            ActionButton("Turn off", TablerIcons.X, model::onMobileDataOff)
        }
        HelpText("Wi-Fi and airplane mode are in the cards above.")

        SubHeader("Emulator speed", modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EmulatorCommands.networkSpeedList.forEach { speed ->
                ActionButton(if (speed == "full") "Full" else speed.uppercase(), null, { model.setEmulatorNetwork(speed = speed) })
            }
        }
        SubHeader("Emulator latency", modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EmulatorCommands.networkDelayList.forEach { delay ->
                ActionButton(if (delay == "none") "None" else delay.uppercase(), null, { model.setEmulatorNetwork(delay = delay) })
            }
        }
        HelpText("Speed and latency use the emulator console, so they only work on a running emulator.")

        SubHeader("HTTP proxy", modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextFieldX(
                value = proxy,
                onValueChange = { proxy = it },
                label = "server:port",
                modifier = Modifier.weight(1f),
            )
            ActionButton("Apply", TablerIcons.Send, { model.setProxy(proxy.text.trim()) }, enabled = proxy.text.isNotBlank(), primary = true)
            ActionButton("Remove", TablerIcons.Trash, model::removeProxy)
        }
    }
}

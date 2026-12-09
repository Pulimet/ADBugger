package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Plug
import compose.icons.tablericons.PlayerStop
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.SectionCard
import ui.widgets.TextFieldX

@Composable
fun IosPortsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val ios = model.state.ios
    val targets = model.resolveIosTargets()
    val realDevice = targets.singleOrNull { !it.isSimulator }
    var local by remember { mutableStateOf(TextFieldValue("8080")) }
    var device by remember { mutableStateOf(TextFieldValue("8080")) }
    CardX(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(Dimensions.cardPadding).fillMaxSize()) {
            SectionCard(
                title = "Ports",
                icon = TablerIcons.Plug,
                description = if (targets.any { it.isSimulator } && realDevice == null) {
                    "A simulator shares the network of this Mac, so an app listening on a port is reachable at localhost:<port>. No forwarding is needed."
                } else {
                    "Forwards a Mac port to a port of the selected real device with iproxy (brew install libimobiledevice). Reverse forwarding is not available on iOS."
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextFieldX(local, { local = it }, Modifier.width(120.dp), label = "Mac port")
                    TextFieldX(device, { device = it }, Modifier.width(120.dp), label = "Device port")
                    ActionButton(
                        "Forward", TablerIcons.Plug,
                        { model.iosControls?.startPortForward(local.text.trim().toIntOrNull() ?: 0, device.text.trim().toIntOrNull() ?: 0) },
                        enabled = realDevice != null, primary = true,
                    )
                }
            }
            if (realDevice == null && targets.none { it.isSimulator }) HelpText("Connect a real device to forward ports.")
            ios.portForwards.forEach { forward ->
                ListRowCard(title = "localhost:${forward.local} -> device:${forward.device}", subtitle = forward.udid) {
                    ActionButton("Stop", TablerIcons.PlayerStop, { model.iosControls?.stopPortForward(forward) }, danger = true)
                }
            }
        }
    }
}

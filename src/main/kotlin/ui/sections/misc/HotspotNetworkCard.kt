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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Send
import compose.icons.tablericons.Wifi
import compose.icons.tablericons.X
import model.NetworkStatus
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@Composable
fun HotspotNetworkCard(model: AppStore, modifier: Modifier = Modifier) {
    var ssid by remember { mutableStateOf(TextFieldValue("")) }
    var pass by remember { mutableStateOf(TextFieldValue("")) }
    var security by remember { mutableStateOf(NetworkStatus.securityModes[1]) }
    var summary by remember { mutableStateOf("") }
    var raw by remember { mutableStateOf<String?>(null) }
    var showRaw by remember { mutableStateOf(false) }
    SectionCard(
        title = "Hotspot and network status",
        icon = TablerIcons.Wifi,
        description = "Start a local-only hotspot and read the connection state of the first selected target.",
        modifier = modifier,
    ) {
        SubHeader("Hotspot", modifier = Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextFieldX(value = ssid, onValueChange = { ssid = it }, label = "Network name", modifier = Modifier.weight(1f))
            TextFieldX(value = pass, onValueChange = { pass = it }, label = "Passphrase (8 to 63)", modifier = Modifier.weight(1f))
            Dropdown(NetworkStatus.securityModes, onOptionSelected = { security = it }, initialSelection = security)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            ActionButton("Start", TablerIcons.Send, { model.startHotspot(ssid.text, security, pass.text) }, primary = true)
            ActionButton("Stop", TablerIcons.X, model::stopHotspot)
        }
        HelpText("Needs Android 11 or newer. This starts a local-only access point, it does not enable internet tethering.")

        SubHeader("Network status", modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Refresh", TablerIcons.Refresh, { model.loadNetworkStatus { s, r -> summary = s; raw = r } }, primary = true)
            if (raw != null) ActionButton(if (showRaw) "Hide raw output" else "Show raw output", null, { showRaw = !showRaw })
        }
        if (summary.isNotEmpty()) Text(summary, fontSize = 12.sp, color = MyColors.textPrimary, modifier = Modifier.padding(top = 6.dp))
        if (showRaw) raw?.let { Text(it, fontSize = 10.sp, color = MyColors.textMuted, modifier = Modifier.padding(top = 6.dp)) }
        HelpText("Parsing is best effort and varies by vendor. Use the raw output when a value shows unknown.")
    }
}

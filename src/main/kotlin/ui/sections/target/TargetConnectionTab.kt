package ui.sections.target

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Link
import compose.icons.tablericons.Lock
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Plug
import compose.icons.tablericons.Search
import compose.icons.tablericons.Server
import compose.icons.tablericons.Unlink
import compose.icons.tablericons.Wifi
import compose.icons.tablericons.WifiOff
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.target_adb_connect
import net.alexandroid.adbugger.adbugger.generated.resources.target_adb_disconnect
import net.alexandroid.adbugger.adbugger.generated.resources.target_adb_kill
import net.alexandroid.adbugger.adbugger.generated.resources.target_adb_pair
import net.alexandroid.adbugger.adbugger.generated.resources.target_adb_start
import net.alexandroid.adbugger.adbugger.generated.resources.target_adb_tcp_ip
import net.alexandroid.adbugger.adbugger.generated.resources.target_adb_usb
import net.alexandroid.adbugger.adbugger.generated.resources.target_disconnect_all
import net.alexandroid.adbugger.adbugger.generated.resources.target_get_device_ip
import net.alexandroid.adbugger.adbugger.generated.resources.target_label_ip
import net.alexandroid.adbugger.adbugger.generated.resources.target_label_paring_code
import net.alexandroid.adbugger.adbugger.generated.resources.target_label_port
import net.alexandroid.adbugger.adbugger.generated.resources.target_save_ip_value_key
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.StepRow
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TargetConnectionTab(model: AppStore = koinInject()) {
    val defaultPort = "5555"
    var inputPortTcpIp by remember { mutableStateOf(TextFieldValue(defaultPort)) }
    var inputPortConnect by remember { mutableStateOf(TextFieldValue(defaultPort)) }
    var inputPortPair by remember { mutableStateOf(TextFieldValue("")) }
    var inputIpConnect by remember { mutableStateOf(TextFieldValue("")) }
    var inputParingCode by remember { mutableStateOf(TextFieldValue("")) }

    var disconnectOnExit by remember { mutableStateOf(model.disconnectOnExit) }
    val ipLabel = stringResource(Res.string.target_label_ip)
    val portLabel = stringResource(Res.string.target_label_port)

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 8.dp)
    ) {
        HelpText(
            "USB works out of the box. To debug over Wi-Fi, the computer and the device must be on the same network. " +
                    "Pick the section that matches the device's Android version. Command results appear in Logs > Command history."
        )

        model.state.wirelessHint?.let { hint ->
            SectionCard(
                title = "Device left in TCP mode",
                badge = "Security",
                icon = TablerIcons.Wifi,
                description = hint,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    ActionButton("Back to USB mode", TablerIcons.Plug, { model.onAdbUsb() }, primary = true)
                    ActionButton(stringResource(Res.string.target_disconnect_all), TablerIcons.Unlink, { model.onDisconnectAll() })
                    ActionButton("Dismiss", TablerIcons.WifiOff, { model.dismissWirelessHint() })
                }
            }
        }

        SectionCard(
            title = "Wireless debugging",
            badge = "Android 11+",
            icon = TablerIcons.Lock,
            description = "Recommended. No USB cable needed. Pair once, then connect.",
        ) {
            Column(Modifier.padding(top = 10.dp)) {
                StepRow(1, "On the device open Developer options > Wireless debugging > Pair device with pairing code.")
                StepRow(2, "Enter the IP address, the pairing port and the 6 digit code shown in that dialog, then press Pair.")
                StepRow(3, "Use the IP address and port shown on the Wireless debugging screen (not the pairing port) in \"Connect over Wi-Fi\" below.")
            }
            FlowRow(
                verticalArrangement = Arrangement.Center,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.width(180.dp),
                    value = inputIpConnect,
                    keyboardType = KeyboardType.Uri,
                    label = ipLabel,
                    saveValueKey = stringResource(Res.string.target_save_ip_value_key),
                    onValueChange = { inputIpConnect = it }
                )
                TextFieldX(
                    modifier = Modifier.width(120.dp),
                    value = inputPortPair,
                    maxLength = 5,
                    keyboardType = KeyboardType.Number,
                    label = "Pairing port",
                    onValueChange = { inputPortPair = it }
                )
                TextFieldX(
                    modifier = Modifier.width(120.dp),
                    value = inputParingCode,
                    maxLength = 6,
                    keyboardType = KeyboardType.Number,
                    label = stringResource(Res.string.target_label_paring_code),
                    onValueChange = { inputParingCode = it }
                )
                ActionButton(
                    text = stringResource(Res.string.target_adb_pair),
                    icon = TablerIcons.Link,
                    primary = true,
                    enabled = inputIpConnect.text.isNotBlank() && inputPortPair.text.isNotBlank() && inputParingCode.text.isNotBlank(),
                    onClick = { model.onAdbPair(inputIpConnect.text, inputPortPair.text, inputParingCode.text) },
                )
            }
        }

        SectionCard(
            title = "Connect over Wi-Fi",
            icon = TablerIcons.Wifi,
            description = "Connect to a device that is already paired (Android 11+) or switched to TCP/IP mode (Android 10 and below).",
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.width(180.dp),
                    value = inputIpConnect,
                    keyboardType = KeyboardType.Uri,
                    label = ipLabel,
                    onValueChange = { inputIpConnect = it }
                )
                TextFieldX(
                    modifier = Modifier.width(120.dp),
                    value = inputPortConnect,
                    maxLength = 5,
                    keyboardType = KeyboardType.Number,
                    label = portLabel,
                    onValueChange = { inputPortConnect = it }
                )
                ActionButton(
                    text = stringResource(Res.string.target_adb_connect),
                    icon = TablerIcons.Wifi,
                    primary = true,
                    enabled = inputIpConnect.text.isNotBlank(),
                    onClick = { model.onAdbConnect(inputIpConnect.text, inputPortConnect.text) },
                )
                ActionButton(
                    text = stringResource(Res.string.target_adb_disconnect),
                    icon = TablerIcons.WifiOff,
                    enabled = inputIpConnect.text.isNotBlank(),
                    onClick = { model.onAdbDisconnect(inputIpConnect.text, inputPortConnect.text) },
                )
            }
        }

        SectionCard(
            title = "Switch a USB device to Wi-Fi",
            badge = "Android 10 and below",
            icon = TablerIcons.Plug,
            description = "Older devices have no pairing screen. Start with the device connected by USB and selected as the target.",
        ) {
            Column(Modifier.padding(top = 10.dp)) {
                StepRow(1, "Press \"Get device IP\" and copy the address from Logs > Command history into the IP field above.")
                StepRow(2, "Press \"Adb tcpip\" to make adbd listen on the port (default 5555).")
                StepRow(3, "Unplug the cable and press \"Adb connect\" in \"Connect over Wi-Fi\".")
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                ActionButton(
                    text = stringResource(Res.string.target_get_device_ip),
                    icon = TablerIcons.Search,
                    onClick = { model.onGetDeviceIp() },
                )
                TextFieldX(
                    modifier = Modifier.width(120.dp),
                    value = inputPortTcpIp,
                    maxLength = 5,
                    keyboardType = KeyboardType.Number,
                    label = portLabel,
                    onValueChange = { inputPortTcpIp = it }
                )
                ActionButton(
                    text = stringResource(Res.string.target_adb_tcp_ip),
                    icon = TablerIcons.Wifi,
                    primary = true,
                    onClick = { model.onAdbTcpIp(inputPortTcpIp.text) },
                )
                ActionButton(
                    text = stringResource(Res.string.target_adb_usb),
                    icon = TablerIcons.DeviceMobile,
                    onClick = { model.onAdbUsb() },
                )
            }
            HelpText("\"USB mode\" switches the device back to USB only mode.", Modifier.padding(top = 6.dp))
        }

        SectionCard(
            title = "ADB server and troubleshooting",
            icon = TablerIcons.Server,
            description = "Use when devices are missing, show as offline or unauthorized. Restarting the server fixes most connection problems.",
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                ActionButton(
                    text = stringResource(Res.string.target_adb_start),
                    icon = TablerIcons.PlayerPlay,
                    onClick = { model.onStartServer() },
                )
                ActionButton(
                    text = stringResource(Res.string.target_adb_kill),
                    icon = TablerIcons.PlayerStop,
                    danger = true,
                    onClick = { model.onKillServer() },
                )
                ActionButton(
                    text = stringResource(Res.string.target_disconnect_all),
                    icon = TablerIcons.Unlink,
                    onClick = { model.onDisconnectAll() },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                androidx.compose.material.Switch(
                    checked = disconnectOnExit,
                    onCheckedChange = { disconnectOnExit = it; model.disconnectOnExit = it },
                )
                HelpText("Disconnect Wi-Fi devices when ADBugger closes", Modifier.padding(start = 8.dp))
            }
        }
    }
}

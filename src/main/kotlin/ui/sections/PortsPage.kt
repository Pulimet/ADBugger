package ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowNarrowRight
import compose.icons.tablericons.ArrowsLeftRight
import compose.icons.tablericons.Bolt
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.List
import compose.icons.tablericons.Plug
import compose.icons.tablericons.Trash
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@Composable
fun PortsPage(
    modifier: Modifier = Modifier,
    model: AppStore = koinInject()
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())
    ) {
        SectionCard(
            title = "Which one do I need?",
            icon = TablerIcons.ArrowsLeftRight,
            description = "Both map a port on one side to a port on the other side over USB or Wi-Fi ADB. " +
                "Pick by who opens the connection. Rules stay until the device reconnects or you remove them.",
            modifier = Modifier.fillMaxWidth()
        )

        PortRuleCard(
            title = "Reverse: device to computer",
            description = "The app on the device calls localhost:<device port> and reaches a server running on your computer. " +
                "Use it for Metro bundler, a local backend or a mock server, without knowing your computer's IP.",
            fromLabel = "Device port",
            fromIcon = TablerIcons.DeviceMobile,
            toLabel = "Computer port",
            toIcon = TablerIcons.DeviceDesktop,
            arrow = TablerIcons.ArrowNarrowRight,
            presets = listOf(8081 to "React Native Metro", 9090 to "Reactotron", 8080 to "Local server"),
            onAdd = model::onAdbReverse,
            onList = model::onAdbReverseList,
            onClear = model::onAdbReverseClear,
        )

        PortRuleCard(
            title = "Forward: computer to device",
            description = "A tool on your computer calls localhost:<computer port> and reaches a socket opened on the device. " +
                "Use it for a server running inside the app, a debugger or a test driver such as Appium or Espresso servers.",
            fromLabel = "Computer port",
            fromIcon = TablerIcons.DeviceDesktop,
            toLabel = "Device port",
            toIcon = TablerIcons.DeviceMobile,
            arrow = TablerIcons.ArrowNarrowRight,
            presets = emptyList(),
            onAdd = model::onAdbForward,
            onList = model::onAdbForwardList,
            onClear = model::onAdbForwardClear,
        )
    }
}

@Composable
private fun PortRuleCard(
    title: String,
    description: String,
    fromLabel: String,
    fromIcon: ImageVector,
    toLabel: String,
    toIcon: ImageVector,
    arrow: ImageVector,
    presets: List<Pair<Int, String>>,
    onAdd: (Int?, Int?) -> Unit,
    onList: () -> Unit,
    onClear: () -> Unit,
) {
    var from by remember { mutableStateOf(TextFieldValue("")) }
    var to by remember { mutableStateOf(TextFieldValue("")) }
    val fromPort = from.text.toIntOrNull()?.takeIf { it in 1..65535 }
    val toPort = to.text.toIntOrNull()?.takeIf { it in 1..65535 }

    SectionCard(
        title = title,
        icon = TablerIcons.Plug,
        description = description,
        modifier = Modifier.fillMaxWidth(),
        trailing = {
            ActionButton("List rules", TablerIcons.List, onList)
            Spacer(Modifier.width(8.dp))
            ActionButton("Remove all", TablerIcons.Trash, onClear, danger = true)
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 14.dp)
        ) {
            PortField(fromIcon, fromLabel, from, Modifier.weight(1f)) {
                from = it
                if (to.text.isEmpty() || to.text == from.text) to = it
            }
            Icon(arrow, null, tint = MyColors.accent, modifier = Modifier.size(22.dp))
            PortField(toIcon, toLabel, to, Modifier.weight(1f)) { to = it }
            ActionButton(
                text = "Add rule",
                icon = arrow,
                primary = true,
                enabled = fromPort != null && toPort != null,
                onClick = { onAdd(fromPort, toPort) }
            )
        }
        HelpText(
            "Usually both ports are the same. Typing the first port fills the second one. List rules prints the active rules to Logs > Command history.",
            Modifier.padding(top = 6.dp)
        )
        if (presets.isNotEmpty()) {
            SubHeader("Quick presets", TablerIcons.Bolt, Modifier.padding(top = 12.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { (port, name) ->
                    ActionButton("$port  $name", null, { onAdd(port, port) })
                }
            }
        }
    }
}

@Composable
private fun PortField(
    icon: ImageVector,
    label: String,
    value: TextFieldValue,
    modifier: Modifier,
    onChange: (TextFieldValue) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Icon(icon, null, tint = MyColors.textSecondary, modifier = Modifier.padding(end = 6.dp).size(18.dp))
        TextFieldX(
            modifier = Modifier.weight(1f),
            singleLine = true,
            value = value,
            keyboardType = KeyboardType.Number,
            maxLength = 5,
            label = label,
            onValueChange = onChange
        )
    }
}

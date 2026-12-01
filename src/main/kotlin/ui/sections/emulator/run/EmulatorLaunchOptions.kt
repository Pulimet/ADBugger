package ui.sections.emulator.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.AdjustmentsHorizontal
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Copy
import compose.icons.tablericons.Database
import compose.icons.tablericons.Power
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Search
import compose.icons.tablericons.Send
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Wifi
import model.RunEmulatorParams
import org.koin.compose.koinInject
import pref.preference
import store.AppStore
import terminal.commands.EmulatorCommands
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
fun EmulatorLaunchOptions(
    params: RunEmulatorParams,
    model: AppStore = koinInject(),
    onParamsChanged: (RunEmulatorParams) -> Unit,
) {
    var expandedPref: Boolean by preference("Card_emulatorLaunchOptions", true)
    var expanded by remember { mutableStateOf(expandedPref) }
    // Bumped on Reset so every field is recreated with its default value
    var resetCount by remember { mutableIntStateOf(0) }
    val command = EmulatorCommands.getLaunchEmulator("<avd>", params)

    SectionCard(
        title = "Launch options",
        icon = TablerIcons.AdjustmentsHorizontal,
        description = "Applied when you press Launch. Leave a field empty to use the emulator default.",
        trailing = {
            ActionButton(
                text = "Reset",
                icon = TablerIcons.Refresh,
                onClick = {
                    onParamsChanged(RunEmulatorParams())
                    resetCount++
                },
            )
            RowIconButton(
                if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                if (expanded) "Hide options" else "Show options",
                onClick = {
                    expanded = !expanded
                    expandedPref = expanded
                }
            )
        },
    ) {
        if (expanded) key(resetCount) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                OptionGroup("Network", TablerIcons.Wifi, Modifier.weight(1f)) {
                    OptionField(
                        label = "HTTP proxy",
                        help = "server:port or user:password@server:port",
                    ) { onParamsChanged(params.copy(proxy = it)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        HelpText("Running emulator:", Modifier.weight(1f))
                        RowIconButton(TablerIcons.Send, "Apply the proxy to running emulators", onClick = { model.setProxy(params.proxy) })
                        RowIconButton(TablerIcons.Search, "Print the current proxy to Logs > Command history", onClick = { model.getProxy() })
                        RowIconButton(TablerIcons.Trash, "Remove the proxy", onClick = { model.removeProxy() })
                    }
                    OptionDropdown(
                        title = "Latency",
                        options = EmulatorCommands.networkDelayList,
                        details = EmulatorCommands.networkDelayListDetails,
                        initial = params.latency,
                    ) { onParamsChanged(params.copy(latency = it)) }
                    OptionDropdown(
                        title = "Speed",
                        options = EmulatorCommands.networkSpeedList,
                        details = EmulatorCommands.networkSpeedListDetails,
                        initial = params.speed,
                    ) { onParamsChanged(params.copy(speed = it)) }
                }
                OptionGroup("Hardware", TablerIcons.Database, Modifier.weight(1f)) {
                    OptionField(
                        label = "RAM (MB)",
                        help = "1536 to 8192. Empty uses the AVD setting.",
                        numeric = true,
                    ) { onParamsChanged(params.copy(ram = it.toIntOrNull() ?: 0)) }
                    OptionField(
                        label = "Data partition (MB)",
                        help = "800 to 8192. Default is 800.",
                        numeric = true,
                    ) { onParamsChanged(params.copy(partition = it.toIntOrNull() ?: 0)) }
                    OptionDropdown(
                        title = "Touch mode",
                        options = EmulatorCommands.touchList,
                        details = EmulatorCommands.touchListDetails,
                        initial = params.touchMode,
                    ) { onParamsChanged(params.copy(touchMode = it)) }
                }
                OptionGroup("Boot", TablerIcons.Power, Modifier.weight(1f)) {
                    OptionDropdown(
                        title = "Quick Boot",
                        options = EmulatorCommands.quickBootList,
                        details = EmulatorCommands.quickBootListDetails,
                        initial = params.quickBoot,
                    ) { onParamsChanged(params.copy(quickBoot = it)) }
                    OptionSwitch("Boot animation", "Turn off for a faster start", params.bootAnimEnabled) {
                        onParamsChanged(params.copy(bootAnimEnabled = it))
                    }
                    OptionSwitch("Audio", "Turn off to avoid host audio issues", params.audioEnabled) {
                        onParamsChanged(params.copy(audioEnabled = it))
                    }
                }
            }
            OptionField(
                label = "Extra arguments",
                help = "Appended to the command as is, for example -gpu host -no-window",
                modifier = Modifier.padding(top = 4.dp),
            ) { onParamsChanged(params.copy(extraArgs = it)) }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(Dimensions.controlCornerRadius))
                .background(MyColors.bgDeep)
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Text(
                text = "$ $command",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = MyColors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            RowIconButton(TablerIcons.Copy, "Copy command", onClick = {
                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(command), null)
            })
        }
    }
}

@Composable
private fun OptionGroup(title: String, icon: ImageVector, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ui.widgets.SubHeader(title, icon)
        content()
    }
}

@Composable
private fun OptionField(
    label: String,
    help: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    onChange: (String) -> Unit,
) {
    var value by remember { mutableStateOf(TextFieldValue("")) }
    Column(modifier = modifier.fillMaxWidth()) {
        TextFieldX(
            value = value,
            onValueChange = {
                value = it
                onChange(it.text)
            },
            label = label,
            maxLength = if (numeric) 4 else -1,
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            modifier = Modifier.fillMaxWidth(),
        )
        HelpText(help, Modifier.padding(start = 4.dp, top = 2.dp))
    }
}

@Composable
private fun OptionDropdown(
    title: String,
    options: List<String>,
    details: List<String>,
    initial: String,
    onSelected: (String) -> Unit,
) {
    Dropdown(
        options = options,
        optionsDetails = details,
        title = title,
        initialSelection = initial,
        minWidth = 200.dp,
        modifier = Modifier.fillMaxWidth(),
        contentModifier = Modifier.fillMaxWidth(),
        onOptionSelected = onSelected,
    )
}

@Composable
private fun OptionSwitch(title: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, color = MyColors.textPrimary)
            HelpText(help)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = MyColors.accent, checkedTrackColor = MyColors.accent),
        )
    }
}

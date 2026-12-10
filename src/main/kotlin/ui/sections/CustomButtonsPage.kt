package ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.Prompt
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.SquarePlus
import compose.icons.tablericons.Terminal
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Window
import compose.icons.tablericons.X
import model.CustomButton
import model.CustomButtonType
import model.Platform
import model.Shortcut
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.SegmentedControl
import ui.widgets.SubHeader
import ui.widgets.ShortcutField
import ui.widgets.TextFieldX

private val CustomButtonType.icon
    get() = when (this) {
        CustomButtonType.ADB_SHELL, CustomButtonType.IOS_COMMAND -> TablerIcons.DeviceMobile
        CustomButtonType.LOCAL_SHELL -> TablerIcons.DeviceDesktop
        CustomButtonType.TERMINAL -> TablerIcons.Window
    }

private fun CustomButtonType.explanation(platform: Platform) =
    when (this) {
        CustomButtonType.ADB_SHELL ->
            "Runs on the selected devices as \"adb shell <command>\". Example: getprop ro.product.model"
        CustomButtonType.LOCAL_SHELL ->
            "Runs on this computer and waits for it to finish. Example: " +
                if (platform == Platform.IOS) "xcrun simctl list devices" else "adb devices -l"
        CustomButtonType.IOS_COMMAND ->
            "Runs on this computer for each selected iOS target. \${udid} is the target and \${bundle} the selected app. " +
                "Example: xcrun simctl openurl \${udid} https://example.com"
        CustomButtonType.TERMINAL ->
            "Opens a new Terminal window and runs the command there. Use it for long or interactive commands."
    }

@Composable
fun CustomButtonsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var command by remember { mutableStateOf(TextFieldValue("")) }
    val platform = model.state.platform
    val types = CustomButtonType.entries.filter { it.supportedOn(platform) }
    var type by remember(platform) { mutableStateOf(types.first()) }
    var shortcut by remember { mutableStateOf<Shortcut?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }

    val buttons = model.state.customButtons.filter { it.type.supportedOn(platform) }

    fun resetEditor() {
        name = TextFieldValue("")
        command = TextFieldValue("")
        type = types.first()
        shortcut = null
        editing = null
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1.2f).fillMaxHeight()
        ) {
            SectionCard(
                title = if (editing == null) "New button" else "Edit \"$editing\"",
                icon = if (editing == null) TablerIcons.SquarePlus else TablerIcons.Pencil,
                description = "Save a command you use often and run it with one click or a keyboard shortcut.",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextFieldX(
                        modifier = Modifier.fillMaxWidth(),
                        value = name,
                        label = "Button name",
                        onValueChange = { name = it },
                    )
                    SubHeader("Runs in")
                    SegmentedControl(
                        options = types.map { it.icon to it.label },
                        selectedIndex = types.indexOf(type).coerceAtLeast(0),
                        onSelect = { type = types[it] },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HelpText(type.explanation(platform))
                    TextFieldX(
                        modifier = Modifier.fillMaxWidth(),
                        value = command,
                        label = if (type == CustomButtonType.ADB_SHELL) "Command (after adb shell)" else "Command",
                        onValueChange = { command = it },
                    )
                    ShortcutField(shortcut = shortcut, onChange = { shortcut = it })
                    HelpText(
                        "Optional. Click the field and press a key with Ctrl, Alt, Shift or Cmd. Backspace clears it. " +
                                "Shortcuts work system wide, also while other apps are focused " +
                                "(on macOS allow ADBugger in Privacy & Security > Accessibility)."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton(
                            text = if (editing == null) "Save button" else "Save changes",
                            icon = TablerIcons.DeviceFloppy,
                            primary = true,
                            enabled = name.text.isNotBlank() && command.text.isNotBlank(),
                            onClick = {
                                model.saveCustomButton(
                                    CustomButton(name.text.trim(), type, command.text.trim(), shortcut),
                                    editing
                                )
                                resetEditor()
                            },
                        )
                        ActionButton(
                            text = if (editing == null) "Clear" else "Cancel",
                            icon = TablerIcons.Eraser,
                            onClick = { resetEditor() },
                        )
                    }
                }
            }
            OutputCard(model = model, modifier = Modifier.weight(1f).fillMaxWidth())
        }

        SectionCard(
            title = "Your buttons",
            icon = TablerIcons.Terminal,
            badge = buttons.size.toString(),
            description = "Press play to run. The result appears in Output on the left.",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            if (buttons.isEmpty()) {
                HelpText("No buttons yet. Create one on the left.")
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(buttons, key = { it.name }) { button ->
                    ListRowCard(
                        title = button.name,
                        icon = button.type.icon,
                        subtitle = button.command,
                        selected = editing == button.name,
                        trailing = {
                            button.shortcut?.let { Pill(it.toString(), MyColors.textSecondary) }
                            RowIconButton(TablerIcons.PlayerPlay, "Run", { model.runCustomButton(button) })
                            RowIconButton(TablerIcons.Pencil, "Edit", {
                                name = TextFieldValue(button.name)
                                command = TextFieldValue(button.command)
                                type = button.type
                                shortcut = button.shortcut
                                editing = button.name
                            })
                            RowIconButton(TablerIcons.Trash, "Delete", { model.deleteCustomButton(button.name) })
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OutputCard(model: AppStore, modifier: Modifier) {
    val result = model.state.customButtonResult
    SectionCard(
        title = "Output",
        icon = TablerIcons.Prompt,
        description = result?.let { "${it.button.name}: ${it.button.command}" }
            ?: "Run a button to see its result here.",
        trailing = {
            if (result?.isRunning == true) Pill("Running", MyColors.warn)
            if (result != null) RowIconButton(TablerIcons.X, "Clear output", model::clearCustomButtonResult)
        },
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MyColors.bgDeep, shape)
                .border(1.dp, MyColors.border, shape)
                .padding(12.dp)
        ) {
            val lines = when {
                result == null -> listOf("No output yet")
                result.isRunning -> listOf("Running...")
                else -> result.lines
            }
            SelectionContainer {
                Text(
                    lines.joinToString("\n"),
                    color = if (result == null || result.isRunning) MyColors.textMuted else MyColors.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                )
            }
        }
    }
}

package ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import model.CustomButton
import model.CustomButtonType
import model.Shortcut
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.CardX
import ui.widgets.TextFieldX
import ui.widgets.buttons.BtnIcon
import ui.widgets.buttons.BtnWithText
import java.awt.event.KeyEvent as AwtKeyEvent

@Composable
fun CustomButtonsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var command by remember { mutableStateOf(TextFieldValue("")) }
    var type by remember { mutableStateOf(CustomButtonType.ADB_SHELL) }
    var shortcut by remember { mutableStateOf<Shortcut?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }

    fun resetEditor() {
        name = TextFieldValue("")
        command = TextFieldValue("")
        type = CustomButtonType.ADB_SHELL
        shortcut = null
        editing = null
    }

    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Text(
                "Run adb shell, local shell or Terminal window commands with one click. " +
                        "Shortcuts work system wide, also while other apps are focused " +
                        "(on macOS allow ADBugger in Privacy & Security > Accessibility).",
                color = MyColors.textSecondary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.weight(1f),
                    value = name,
                    label = "Button name",
                    onValueChange = { name = it },
                )
                BtnWithText(
                    icon = Icons.Rounded.Refresh,
                    description = type.label,
                    width = 90.dp,
                    onClick = { type = type.next() },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.weight(2f),
                    value = command,
                    label = "Command",
                    onValueChange = { command = it },
                )
                TextFieldX(
                    modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val key = AwtKeyEvent.getKeyText(event.key.nativeKeyCode).uppercase()
                        val hasModifier = event.isCtrlPressed || event.isAltPressed ||
                                event.isShiftPressed || event.isMetaPressed
                        when {
                            !hasModifier && (key == "BACKSPACE" || key == "DELETE") -> shortcut = null
                            hasModifier && Shortcut.isSupportedKey(key) -> shortcut = Shortcut(
                                ctrl = event.isCtrlPressed,
                                alt = event.isAltPressed,
                                shift = event.isShiftPressed,
                                meta = event.isMetaPressed,
                                key = key
                            )
                        }
                        // Keeps the field display only, the shortcut is shown from state
                        key != "TAB"
                    },
                    value = TextFieldValue(shortcut?.toString() ?: ""),
                    label = "Click and press shortcut",
                    onValueChange = {},
                )
                BtnIcon(
                    icon = Icons.Rounded.Check,
                    enabled = name.text.isNotBlank() && command.text.isNotBlank(),
                    onClick = {
                        model.saveCustomButton(
                            CustomButton(name.text.trim(), type, command.text.trim(), shortcut),
                            editing
                        )
                        resetEditor()
                    },
                    description = "Save button",
                )
                BtnIcon(
                    icon = Icons.Rounded.Clear,
                    onClick = { resetEditor() },
                    description = "Clear form",
                )
            }

            Text("Buttons (${model.state.customButtons.size})", color = MyColors.textPrimary)
            if (model.state.customButtons.isEmpty()) {
                Text("No custom buttons", color = MyColors.textMuted)
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(model.state.customButtons, key = { it.name }) { button ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        BtnIcon(
                            icon = Icons.Rounded.PlayArrow,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = { model.runCustomButton(button) },
                            description = "Run",
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(
                                button.name + (button.shortcut?.let { "  [$it]" } ?: ""),
                                color = MyColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${button.type.label}: ${button.command}",
                                color = MyColors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BtnIcon(
                            icon = Icons.Rounded.Edit,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = {
                                name = TextFieldValue(button.name)
                                command = TextFieldValue(button.command)
                                type = button.type
                                shortcut = button.shortcut
                                editing = button.name
                            },
                            description = "Edit",
                        )
                        BtnIcon(
                            icon = Icons.Rounded.Delete,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = { model.deleteCustomButton(button.name) },
                            description = "Delete",
                        )
                    }
                }
            }
        }
    }
}

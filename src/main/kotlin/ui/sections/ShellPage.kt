package ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.CardX
import ui.widgets.TextFieldX
import ui.widgets.buttons.BtnIcon
import ui.widgets.list.CopyAllAndClearBox
import ui.widgets.list.ListX

@Composable
fun ShellPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var input by remember { mutableStateOf(TextFieldValue("")) }
    // -1 means a fresh line, otherwise an index into the history
    var historyIndex by remember { mutableStateOf(-1) }
    val history = model.state.shellHistory
    val output = model.state.shellOutput

    fun setInput(text: String) {
        input = TextFieldValue(text, selection = androidx.compose.ui.text.TextRange(text.length))
    }

    fun run() {
        if (input.text.isBlank() || model.state.isShellRunning) return
        model.runShellCommand(input.text)
        input = TextFieldValue("")
        historyIndex = -1
    }

    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding).fillMaxSize()) {
            Text(
                "Run commands on this computer. Working directory: ${model.state.shellWorkDir}",
                color = MyColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Enter, Key.NumPadEnter -> {
                                run()
                                true
                            }

                            Key.DirectionUp -> {
                                if (history.isNotEmpty()) {
                                    historyIndex = (if (historyIndex == -1) history.lastIndex else historyIndex - 1)
                                        .coerceAtLeast(0)
                                    setInput(history[historyIndex])
                                }
                                true
                            }

                            Key.DirectionDown -> {
                                if (historyIndex != -1) {
                                    historyIndex++
                                    if (historyIndex > history.lastIndex) {
                                        historyIndex = -1
                                        setInput("")
                                    } else {
                                        setInput(history[historyIndex])
                                    }
                                }
                                true
                            }

                            else -> false
                        }
                    },
                    value = input,
                    label = "Command (Enter to run, Up/Down for history)",
                    onValueChange = {
                        input = it
                        historyIndex = -1
                    },
                )
                if (model.state.isShellRunning) {
                    BtnIcon(
                        icon = Icons.Rounded.Close,
                        onClick = { model.stopShellCommand() },
                        description = "Stop",
                    )
                } else {
                    BtnIcon(
                        icon = Icons.Rounded.PlayArrow,
                        enabled = input.text.isNotBlank(),
                        onClick = { run() },
                        description = "Run",
                    )
                }
            }

            androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                ListX(output, modifier = Modifier.padding(end = 60.dp))
                CopyAllAndClearBox(output, Modifier.align(Alignment.TopEnd)) {
                    model.clearShellOutput()
                }
            }
        }
    }
}

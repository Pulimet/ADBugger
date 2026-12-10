package ui.sections

import model.Platform
import ui.navigation.sidebar.MenuItemId
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.PlayerStop
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.HelpText
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SegmentedControl
import utils.Clipboard
import java.awt.Toolkit

private val terminalText
    get() = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = MyColors.textPrimary,
    )

private fun shortPath(path: String): String {
    val home = System.getProperty("user.home")
    return if (path.startsWith(home)) "~" + path.removePrefix(home) else path
}

@Composable
fun ShellPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val onDevice = model.state.isShellOnDevice
    // Each mode keeps its own draft line and history position
    var input by remember(onDevice) { mutableStateOf(TextFieldValue("")) }
    // -1 means a fresh line, otherwise an index into the history
    var historyIndex by remember(onDevice) { mutableStateOf(-1) }
    val history = model.state.shellHistory
    val output = model.state.shellOutput
    val isRunning = model.state.isShellRunning
    val isIos = model.state.platform == Platform.IOS
    val targets = if (isIos) model.resolveIosTargets().map { it.name } else model.state.selectedTargetsList
    val promptPath = if (onDevice) model.state.shellDeviceDir else shortPath(model.state.shellWorkDir)
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(output.size, isRunning, onDevice) {
        // Output lines plus the prompt line
        listState.scrollToItem(output.size)
    }
    LaunchedEffect(isRunning) { runCatching { focus.requestFocus() } }

    fun setInput(text: String) {
        input = TextFieldValue(text, selection = TextRange(text.length))
    }

    fun run() {
        if (input.text.isBlank() || isRunning) return
        model.runShellCommand(input.text)
        input = TextFieldValue("")
        historyIndex = -1
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        val shape = RoundedCornerShape(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            SegmentedControl(
                options = listOf(TablerIcons.DeviceDesktop to "Computer", TablerIcons.DeviceMobile to "Device"),
                selectedIndex = if (onDevice) 1 else 0,
                onSelect = { model.setShellOnDevice(it == 1) },
            )
            Spacer(Modifier.weight(1f))
            if (!onDevice) {
                Text("Load ~/.zprofile and ~/.zshrc", color = MyColors.textSecondary, fontSize = 12.sp)
                Switch(
                    checked = model.state.isShellLoadingZsh,
                    onCheckedChange = model::setShellLoadingZsh,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MyColors.accent,
                        checkedTrackColor = MyColors.accent,
                    ),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (onDevice && targets.isEmpty()) {
            HelpText(
                "Select a target on the Devices page to run commands on a device.",
                color = MyColors.warn,
                links = mapOf("Devices page" to MenuItemId.DEVICES),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MyColors.bgDeep, shape)
                .border(1.dp, MyColors.border, shape)
        ) {
            TitleBar(
                title = if (onDevice) "${if (isIos) "simctl spawn" else "adb shell"}: ${targets.joinToString().ifEmpty { "no target" }}" else "shell: $promptPath",
                isRunning = isRunning,
                onCopy = { Clipboard.copyAllLogsToClipboard(Toolkit.getDefaultToolkit().systemClipboard, output) },
                onClear = model::clearShellOutput,
                onStop = model::stopShellCommand,
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { runCatching { focus.requestFocus() } }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                items(output) { line -> SelectionContainer { OutputLine(line) } }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isRunning) {
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(color = MyColors.accent2, fontWeight = FontWeight.Bold)) {
                                        append(promptPath)
                                    }
                                    withStyle(SpanStyle(color = MyColors.accent, fontWeight = FontWeight.Bold)) {
                                        append(" $ ")
                                    }
                                },
                                style = terminalText,
                            )
                        }
                        BasicTextField(
                            value = input,
                            onValueChange = {
                                input = it
                                historyIndex = -1
                            },
                            readOnly = isRunning,
                            singleLine = true,
                            textStyle = terminalText,
                            cursorBrush = SolidColor(if (isRunning) Color.Transparent else MyColors.accent),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focus)
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val ctrl = event.isCtrlPressed
                                    when {
                                        ctrl && event.key == Key.C -> {
                                            if (isRunning) model.stopShellCommand() else setInput("")
                                            true
                                        }

                                        (ctrl && event.key == Key.L) || (event.isMetaPressed && event.key == Key.K) -> {
                                            model.clearShellOutput()
                                            true
                                        }

                                        event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                                            run()
                                            true
                                        }

                                        event.key == Key.DirectionUp -> {
                                            if (history.isNotEmpty() && !isRunning) {
                                                historyIndex = (if (historyIndex == -1) history.lastIndex else historyIndex - 1)
                                                    .coerceAtLeast(0)
                                                setInput(history[historyIndex])
                                            }
                                            true
                                        }

                                        event.key == Key.DirectionDown -> {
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
                        )
                    }
                }
            }
        }
        HelpText(
            (if (isIos) "Computer mode runs on this computer, Device mode runs simctl spawn on the selected simulators (real devices have no shell). "
            else "Computer mode runs on this computer, Device mode runs adb shell on the selected targets. ") +
                    "Enter runs, Up and Down walk the history, " +
                    "Ctrl+C stops the running command, Ctrl+L or clear clears the screen."
        )
    }
}

@Composable
private fun TitleBar(
    title: String,
    isRunning: Boolean,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    onStop: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(MyColors.bg2, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .padding(horizontal = 12.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            listOf(MyColors.fail, MyColors.warn, MyColors.ok).forEach {
                Box(Modifier.size(11.dp).background(it, CircleShape))
            }
        }
        Text(
            title,
            color = MyColors.textSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 140.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            if (isRunning) {
                Pill("Running", MyColors.warn)
                RowIconButton(TablerIcons.PlayerStop, "Stop (Ctrl+C)", onStop)
            }
            RowIconButton(TablerIcons.Copy, "Copy all", onCopy)
            RowIconButton(TablerIcons.Eraser, "Clear (Ctrl+L)", onClear)
        }
    }
}

@Composable
private fun OutputLine(line: String) {
    val text = when {
        line.startsWith("$ ") -> buildAnnotatedString {
            withStyle(SpanStyle(color = MyColors.accent, fontWeight = FontWeight.Bold)) { append("$ ") }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.removePrefix("$ ")) }
        }

        else -> buildAnnotatedString {
            val color = when {
                line.startsWith("Error:") || line.startsWith("[exit code") || line.startsWith("cd: ") -> MyColors.fail
                line == "[stopped]" -> MyColors.warn
                else -> MyColors.textSecondary
            }
            withStyle(SpanStyle(color = color)) { append(line) }
        }
    }
    Text(text, style = terminalText, modifier = Modifier.fillMaxWidth())
}

package ui.sections.logcat

import ui.navigation.sidebar.MenuItemId
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Activity
import compose.icons.tablericons.Bug
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.FileDownload
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Trash
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.logcat_btn_start
import net.alexandroid.adbugger.adbugger.generated.resources.logcat_btn_stop
import net.alexandroid.adbugger.adbugger.generated.resources.logcat_dropdown_buffer
import net.alexandroid.adbugger.adbugger.generated.resources.logcat_dropdown_format
import net.alexandroid.adbugger.adbugger.generated.resources.logcat_dropdown_level
import net.alexandroid.adbugger.adbugger.generated.resources.logcat_label_tag_
import net.alexandroid.adbugger.adbugger.generated.resources.logcat_text_no_logs_yet
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import model.CrashDetector
import store.AppStore
import terminal.commands.LogcatCommands
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX
import ui.widgets.list.LogPanel
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
fun LogcatPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    var buffer by remember { mutableStateOf(LogcatCommands.bufferList[0]) }
    var format by remember { mutableStateOf(LogcatCommands.formatLst[0]) }
    var level by remember { mutableStateOf(LogcatCommands.priorityLevelList[0]) }
    var tag by remember { mutableStateOf(TextFieldValue("")) }

    val isRunning = model.state.isLogcatRunning
    val isListening = model.state.isLogcatActivitiesRunning
    val targets = model.state.selectedTargetsList
    val hasOneTarget = targets.size == 1
    val command = LogcatCommands.getLogCatCommand(targets.firstOrNull().orEmpty(), buffer, format, level, tag.text)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        SectionCard(
            title = "Logcat",
            icon = TablerIcons.Bug,
            description = "Stream device logs, filtered by buffer, level and tag. Click a line to copy it. Crashes and ANRs are marked, notify the tray, and copy their whole stack trace on click.",
            modifier = Modifier.fillMaxWidth(),
            trailing = {
                if (isRunning) {
                    Pill("Live", MyColors.ok)
                    Spacer(Modifier.width(10.dp))
                }
                ActionButton(
                    text = stringResource(if (isRunning) Res.string.logcat_btn_stop else Res.string.logcat_btn_start),
                    icon = if (isRunning) TablerIcons.PlayerStop else TablerIcons.PlayerPlay,
                    primary = true,
                    danger = isRunning,
                    enabled = isRunning || hasOneTarget,
                    onClick = { model.startStopLogcat(buffer, format, level, tag.text) },
                )
            }
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Dropdown(
                    options = LogcatCommands.bufferList,
                    optionsDetails = LogcatCommands.bufferListDetails,
                    title = stringResource(Res.string.logcat_dropdown_buffer),
                    onOptionSelected = { buffer = it },
                    minWidth = 120.dp,
                )
                Dropdown(
                    options = LogcatCommands.formatLst,
                    optionsDetails = LogcatCommands.formatLstDetails,
                    title = stringResource(Res.string.logcat_dropdown_format),
                    onOptionSelected = { format = it },
                    minWidth = 130.dp,
                )
                Dropdown(
                    options = LogcatCommands.priorityLevelList,
                    optionsDetails = LogcatCommands.priorityLevelListDetails,
                    title = stringResource(Res.string.logcat_dropdown_level),
                    onOptionSelected = { level = it },
                    minWidth = 90.dp,
                )
                Column(Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 2.dp)) {
                    Text(
                        stringResource(Res.string.logcat_label_tag_),
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = MyColors.textMuted,
                        modifier = Modifier.padding(start = 4.dp, bottom = 3.dp)
                    )
                    TextFieldX(
                        value = tag,
                        onValueChange = { tag = it },
                        height = 36.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            CommandPreview(command, Modifier.padding(top = 10.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            ActionButton("Save logs to Desktop", TablerIcons.DeviceFloppy, model::saveLogcatLogsToDesktop, enabled = hasOneTarget)
            ActionButton("Save bugreport", TablerIcons.FileDownload, model::saveBugreport, enabled = hasOneTarget)
            ActionButton(
                text = if (isListening) "Stop listening" else "Listen for activities",
                icon = if (isListening) TablerIcons.PlayerStop else TablerIcons.Activity,
                onClick = { if (isListening) model.stopLogcatActivities() else model.onListenForActivities() },
                enabled = isListening || hasOneTarget,
                primary = isListening,
            )
            ActionButton("Clear device logcat", TablerIcons.Trash, model::clearTargetLogcatLogs, enabled = hasOneTarget, danger = true)
        }

        if (!hasOneTarget) {
            HelpText(
                if (targets.isEmpty()) "Select a target on the Devices page to use logcat."
                else "Logcat works with one target at a time. ${targets.size} targets are selected.",
                color = MyColors.warn,
                links = mapOf("Devices page" to MenuItemId.DEVICES),
            )
        }

        LogPanel(
            title = "Output",
            icon = TablerIcons.Bug,
            lines = model.state.logcatLogs,
            emptyText = stringResource(Res.string.logcat_text_no_logs_yet),
            emptyHint = "Press Start to stream logs, or Listen for activities to capture am start commands.",
            onClear = model::clearLocalLogcatLogs,
            lineColor = ::logcatLineColor,
            lineMarked = { CrashDetector.detect(it) != null },
            lineCopyText = CrashDetector::copyText,
            status = { if (isListening) Pill("Listening for activities", MyColors.accent2) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CommandPreview(command: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .background(MyColors.bgDeep, shape)
            .border(1.dp, MyColors.border, shape)
            .padding(start = 12.dp, end = 2.dp)
    ) {
        Text("$", color = MyColors.accent, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        SelectionContainer(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(
                command,
                color = MyColors.textSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RowIconButton(TablerIcons.Copy, "Copy command", {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(command), null)
        })
    }
}

// threadtime and time: "11-30 08:40:01.120  1234  1250 I Tag: msg", brief and tag: "I/Tag( 123): msg"
private val threadtimeLevel = Regex("""^\S+\s+\S+\s+\d+\s+\d+\s+([VDIWEFA])\s""")
private val slashLevel = Regex("""(?:^|\s)([VDIWEFA])/""")

private fun logcatLineColor(line: String): Color {
    if (line.startsWith("adb shell am start")) return MyColors.accent2
    if (line.startsWith("---------")) return MyColors.textMuted
    val level = (threadtimeLevel.find(line) ?: slashLevel.find(line))?.groupValues?.get(1)
    return when (level) {
        "V" -> MyColors.textMuted
        "D" -> MyColors.textSecondary
        "W" -> MyColors.warn
        "E", "F", "A" -> MyColors.fail
        else -> MyColors.textPrimary
    }
}

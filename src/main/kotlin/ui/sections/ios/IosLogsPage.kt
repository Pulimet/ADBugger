package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.Bug
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Activity
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Trash
import model.ios.IosLogLevel
import model.ios.IosLogs
import org.koin.compose.koinInject
import store.AppStore
import ui.navigation.sidebar.MenuItemId
import ui.sections.AdbLogsPage
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import ui.widgets.SectionCard
import ui.widgets.TextFieldX
import ui.widgets.list.LogPanel
import ui.widgets.tabs.Tabs

@Composable
fun IosLogsPage(modifier: Modifier = Modifier) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Tabs(listOf("Logs", "Crashes", "Diagnostics", "Command log"), saveSelectedTabKey = "iosLogsTab") {
                when (it) {
                    0 -> IosLogStream()
                    1 -> IosCrashes()
                    2 -> IosDiagnostics()
                    3 -> AdbLogsPage()
                }
            }
        }
    }
}

@Composable
private fun IosLogStream(model: AppStore = koinInject()) {
    var level by remember { mutableStateOf(IosLogLevel.DEBUG) }
    var process by remember { mutableStateOf(TextFieldValue("")) }
    var subsystem by remember { mutableStateOf(TextFieldValue("")) }
    var text by remember { mutableStateOf(TextFieldValue("")) }
    var appOnly by remember { mutableStateOf(false) }
    val ios = model.state.ios
    val targets = model.resolveIosTargets()
    val one = targets.size == 1
    val target = targets.firstOrNull()
    val app = ios.apps.firstOrNull { it.bundleId == ios.selectedApp }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        SectionCard(
            title = "Log stream",
            icon = TablerIcons.Bug,
            description = "Streams the unified log of a simulator, or the syslog of a real device. " +
                "Filter by level, process, subsystem and text. Click a line to copy it.",
            modifier = Modifier.fillMaxWidth(),
            trailing = {
                if (ios.isLogRunning) {
                    Pill("Live", MyColors.ok)
                    Spacer(Modifier.width(10.dp))
                }
                ActionButton(
                    text = if (ios.isLogRunning) "Stop" else "Start",
                    icon = if (ios.isLogRunning) TablerIcons.PlayerStop else TablerIcons.PlayerPlay,
                    primary = true,
                    danger = ios.isLogRunning,
                    enabled = ios.isLogRunning || one,
                    onClick = { model.startStopIosLogs(level, process.text, subsystem.text, text.text, appOnly) },
                )
            },
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                if (target?.isSimulator != false) {
                    Dropdown(
                        options = IosLogLevel.entries.map { it.label },
                        title = "Level",
                        onOptionSelected = { label -> level = IosLogLevel.entries.first { it.label == label } },
                        minWidth = 100.dp,
                    )
                }
                TextFieldX(process, { process = it }, label = "Process", modifier = Modifier.weight(1f))
                if (target?.isSimulator != false) {
                    TextFieldX(subsystem, { subsystem = it }, label = "Subsystem", modifier = Modifier.weight(1f))
                }
                TextFieldX(text, { text = it }, label = "Contains text", modifier = Modifier.weight(1f))
                ActionButton(
                    "Selected app only",
                    TablerIcons.Bug,
                    { appOnly = !appOnly },
                    primary = appOnly,
                    enabled = app != null,
                )
            }
            if (app == null) HelpText("Select an app on the Apps page to limit the log to it.", Modifier.padding(top = 6.dp), links = mapOf("Apps page" to MenuItemId.PACKAGES))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Save logs to Desktop", TablerIcons.DeviceFloppy, model::saveIosLogs, enabled = ios.logs.isNotEmpty())
        }
        if (!one) {
            HelpText(
                if (targets.isEmpty()) "Boot a simulator or connect a device on the Devices page."
                else "The log works with one target at a time. ${targets.size} targets are selected.",
                color = MyColors.warn,
                links = mapOf("Devices page" to MenuItemId.DEVICES),
            )
        }
        LogPanel(
            title = "Output",
            icon = TablerIcons.Bug,
            lines = ios.logs,
            emptyText = "No log lines yet",
            emptyHint = "Press Start to stream the log. A real device needs idevicesyslog from libimobiledevice.",
            onClear = model::clearIosLogs,
            lineColor = ::iosLineColor,
            lineMarked = { it.startsWith(IosLogs.CRASH_MARK) },
            modifier = Modifier.weight(1f),
        )
    }
}

private fun iosLineColor(line: String): Color {
    if (line.startsWith(IosLogs.CRASH_MARK)) return MyColors.fail
    return when (IosLogs.severity(line)) {
        IosLogs.Severity.DEBUG -> MyColors.textMuted
        IosLogs.Severity.INFO -> MyColors.textSecondary
        IosLogs.Severity.WARNING -> MyColors.warn
        IosLogs.Severity.ERROR -> MyColors.fail
        IosLogs.Severity.NORMAL -> MyColors.textPrimary
    }
}

@Composable
private fun IosCrashes(model: AppStore = koinInject()) {
    val crashes = model.state.ios.crashes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        SectionCard(
            title = "Crash reports",
            icon = TablerIcons.AlertTriangle,
            description = "Watches ~/Library/Logs/DiagnosticReports for crashes of simulator apps, and pulls the reports of " +
                "connected devices with idevicecrashreport. A new crash notifies the tray and marks the log. Only crashes that happen while ADBugger runs in iOS mode are listed.",
            trailing = { ActionButton("Clear", TablerIcons.Trash, model::clearIosCrashes, enabled = crashes.isNotEmpty(), danger = true) },
        )
        if (crashes.isEmpty()) HelpText("No crashes since iOS mode started.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(crashes, key = { it.fileName }) { crash ->
                ListRowCard(
                    title = crash.app,
                    icon = TablerIcons.AlertTriangle,
                    subtitle = listOf(crash.exception, crash.bundleId, crash.time).filter { it.isNotEmpty() }.joinToString("  ·  "),
                ) {
                    Pill(if (crash.isSimulator) "Simulator" else "Device")
                    ActionButton("Copy report", TablerIcons.Copy, { model.copyIosCrash(crash) }, Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun IosDiagnostics(model: AppStore = koinInject()) {
    val busy = model.state.ios.isDiagnosing
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        SectionCard(
            title = "Bug report bundle",
            icon = TablerIcons.Bug,
            description = "Zips a screenshot, the last 2000 log lines, device info and the selected app version to the " +
                "Desktop, one zip per target. Without a running log stream, a simulator contributes its last 5 minutes of log.",
        ) {
            Row(Modifier.padding(top = 4.dp)) {
                ActionButton("Create bundle", TablerIcons.Bug, model::createBugReport, primary = true)
            }
            HelpText("Also available as a global shortcut in Settings > Shortcuts.", links = mapOf("Settings" to MenuItemId.SETTINGS))
        }
        SectionCard(
            title = "System diagnostics",
            icon = TablerIcons.Activity,
            description = "A simulator runs simctl diagnose. A real device runs devicectl sysdiagnose. Both take several minutes and " +
                "can contain personal data, so review the folder before sharing it.",
        ) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionButton(if (busy) "Collecting..." else "Collect diagnostics", TablerIcons.Activity, model::iosDiagnose, enabled = !busy)
            }
        }
    }
}

package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Activity
import compose.icons.tablericons.Download
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.X
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.ChartSeries
import ui.widgets.HelpText
import ui.widgets.LineChart
import ui.widgets.Pill
import ui.widgets.SectionCard

@Composable
fun IosPerformancePage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val ios = model.state.ios
    val samples = ios.perfSamples
    val app = ios.apps.firstOrNull { it.bundleId == ios.selectedApp }
    val target = model.resolveIosTargets().firstOrNull()
    val isDevice = target?.isSimulator == false

    SectionCard(
        title = "Performance",
        icon = TablerIcons.Activity,
        description = if (isDevice) {
            "Polls the first selected device every 2 seconds. Battery comes from libimobiledevice. App CPU, memory and temperature " +
                "need pymobiledevice3 and, on iOS 17 and newer, a running tunnel."
        } else {
            "Polls the first selected simulator every 2 seconds: the CPU of everything it runs, and the CPU and memory of the selected app."
        },
        trailing = { Pill(app?.name ?: "no app selected") },
        modifier = modifier.fillMaxSize().padding(top = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        ) {
            if (ios.isPerfRunning) ActionButton("Stop", TablerIcons.X, model::stopIosPerf, danger = true)
            else ActionButton("Start", TablerIcons.PlayerPlay, model::startIosPerf, primary = true, enabled = target != null)
            ActionButton("Export CSV", TablerIcons.Download, model::exportIosPerfCsv, enabled = samples.isNotEmpty())
        }
        if (ios.perfNote.isNotEmpty()) HelpText(ios.perfNote, Modifier.padding(top = 8.dp), color = MyColors.warn)
        else if (samples.isEmpty()) HelpText("Press Start to collect samples. The last 120 readings are kept.", Modifier.padding(top = 8.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp).verticalScroll(rememberScrollState()),
        ) {
            LineChart(
                "CPU", "%",
                listOf(
                    ChartSeries("simulator", MyColors.accent, samples.map { it.cpuTotal }),
                    ChartSeries("app", MyColors.warn, samples.map { it.appCpu }),
                ),
            )
            LineChart("Memory (resident)", " MB", listOf(ChartSeries("app", MyColors.accent2, samples.map { it.memoryMb })))
            if (isDevice) {
                LineChart("Battery", "%", listOf(ChartSeries("level", MyColors.ok, samples.map { it.batteryLevel?.toDouble() })), maxValue = 100.0)
                LineChart("Temperature", " C", listOf(ChartSeries("battery", MyColors.warn, samples.map { it.temperature })))
            }
        }
    }
}

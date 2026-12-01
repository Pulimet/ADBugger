package ui.sections

import androidx.compose.foundation.layout.Arrangement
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
fun PerformancePage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val samples = model.state.perfSamples
    val pkg = model.state.selectedPackage.takeIf { it != AppStore.PACKAGE_NONE && it.isNotBlank() }

    SectionCard(
        title = "Performance",
        icon = TablerIcons.Activity,
        description = "Polls dumpsys cpuinfo, meminfo, gfxinfo and battery of the first selected device every 2 seconds. " +
                "Select a package to also chart its CPU, memory and janky frames.",
        trailing = { Pill(pkg ?: "device only") },
        modifier = modifier.fillMaxSize().padding(top = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            if (model.state.perfRunning) ActionButton("Stop", TablerIcons.X, { model.stopPerf() }, danger = true)
            else ActionButton("Start", TablerIcons.PlayerPlay, { model.startPerf() }, primary = true)
            ActionButton("Export CSV", TablerIcons.Download, { model.exportPerfCsv() }, enabled = samples.isNotEmpty())
        }
        if (samples.isEmpty()) {
            HelpText("Press Start to collect samples. The last 120 readings are kept.", Modifier.padding(top = 8.dp))
        }
        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp).verticalScroll(rememberScrollState())) {
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                LineChart(
                    "CPU", "%",
                    listOf(
                        ChartSeries("total", MyColors.accent, samples.map { it.cpuTotal }),
                        ChartSeries("app", MyColors.warn, samples.map { it.appCpu }),
                    ),
                )
                LineChart("Memory (PSS)", " MB", listOf(ChartSeries("app", MyColors.accent2, samples.map { it.memoryMb })))
                LineChart("Janky frames", "%", listOf(ChartSeries("jank", MyColors.fail, samples.map { it.jankPercent })), maxValue = 100.0)
                LineChart("Battery", "%", listOf(ChartSeries("level", MyColors.ok, samples.map { it.batteryLevel?.toDouble() })), maxValue = 100.0)
                LineChart("Temperature", " C", listOf(ChartSeries("battery", MyColors.warn, samples.map { it.temperature })))
            }
        }
    }
}

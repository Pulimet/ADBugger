package ui.sections.logcat

import ui.navigation.sidebar.MenuItemId
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Bug
import compose.icons.tablericons.Video
import org.koin.compose.koinInject
import store.AppStore
import ui.sections.AdbLogsPage
import ui.theme.Dimensions
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.tabs.Tabs

@Composable
fun LogsPage(modifier: Modifier = Modifier) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Tabs(
                listOf("Logcat", "Command history", "Bug report"),
                saveSelectedTabKey = "logsTab"
            ) {
                when (it) {
                    0 -> LogcatPage()
                    1 -> AdbLogsPage()
                    2 -> BugReportTab()
                }
            }
        }
    }
}

@Composable
private fun BugReportTab(model: AppStore = koinInject()) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        SectionCard(
            title = "Bug report bundle",
            icon = TablerIcons.Bug,
            description = "Zips a screenshot, the last 2000 logcat lines, device properties and the selected app " +
                    "version to the Desktop, one zip per target. Attach it to a bug ticket.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                ActionButton("Create bundle", TablerIcons.Bug, { model.createBugReport() }, primary = true)
                ActionButton("With 10s recording", TablerIcons.Video, { model.createBugReport(includeRecording = true) })
            }
            HelpText("Also available as a global shortcut in Settings > Shortcuts.", links = mapOf("Settings" to MenuItemId.SETTINGS))
        }
    }
}

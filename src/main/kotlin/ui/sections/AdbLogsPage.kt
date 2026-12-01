package ui.sections

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Terminal2
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.adb_logs_no_logs_yet
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.list.LogPanel

@Composable
fun AdbLogsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    LogPanel(
        title = "Command history",
        icon = TablerIcons.Terminal2,
        lines = model.state.adbLogs,
        emptyText = stringResource(Res.string.adb_logs_no_logs_yet),
        emptyHint = "Every command ADBugger runs and its output appear here.",
        onClear = model::clearAdbLogs,
        lineColor = ::adbLogLineColor,
        modifier = modifier.padding(top = 8.dp, bottom = 6.dp),
    )
}

private fun adbLogLineColor(line: String): Color = when {
    line.startsWith(">>>") -> MyColors.textSecondary
    line.contains("error", ignoreCase = true) || line.contains("failed", ignoreCase = true) -> MyColors.fail
    line.startsWith("Please") || line.startsWith("Stopping") -> MyColors.warn
    else -> MyColors.textPrimary
}

package ui.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.AlertDialog
import androidx.compose.material.Icon
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowDown
import compose.icons.tablericons.Rocket
import compose.icons.tablericons.Stack
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.ShieldCheck
import compose.icons.tablericons.Plug
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.Camera
import compose.icons.tablericons.Ban
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.Bookmarks
import compose.icons.tablericons.Check
import compose.icons.tablericons.Click
import compose.icons.tablericons.Clock
import compose.icons.tablericons.HandFinger
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.Eye
import compose.icons.tablericons.FileExport
import compose.icons.tablericons.FileImport
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerRecord
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Square
import compose.icons.tablericons.SquareCheck
import compose.icons.tablericons.Terminal
import compose.icons.tablericons.Trash
import compose.icons.tablericons.X
import model.Macro
import model.MacroPlayOptions
import model.MacroImportReview
import model.MacroPrompt
import model.MacroRunResult
import model.MacroRunStatus
import model.MacroStep
import model.MacroStepType
import org.koin.compose.koinInject
import store.AppStore
import ui.navigation.sidebar.MenuItemId
import ui.theme.MyColors
import ui.widgets.ShortcutField
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import pref.preference
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.StepRow
import ui.widgets.SubHeader
import ui.widgets.TextFieldX
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.FileDialog as AwtFileDialog

@Composable
internal fun RunResults(results: List<MacroRunResult>) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
        SubHeader("Last run")
        Spacer(Modifier.width(8.dp))
        val passed = results.count { it.status == MacroRunStatus.PASSED }
        Pill("$passed/${results.size} passed", if (passed == results.size) MyColors.ok else MyColors.textSecondary)
    }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp)
    ) {
        items(results, key = { it.serial }) { result ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.width(64.dp)) { Pill(result.status.label, result.status.color()) }
                Text(
                    result.serial,
                    color = MyColors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(150.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val details = buildList {
                    result.failedStepIndex?.let { step ->
                        add("failed at step ${step + 1}" + (result.failedRun?.takeIf { it > 1 }?.let { " in run $it" } ?: ""))
                    }
                    if (result.runs > 1) add("${result.runs} runs")
                    if (result.status != MacroRunStatus.RUNNING) add("%.1f s".format(result.durationMs / 1000.0))
                    result.lastOutput.lastOrNull()?.let { add(it) }
                }.joinToString(" · ")
                Text(
                    details,
                    color = MyColors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun MacroRunStatus.color() = when (this) {
    MacroRunStatus.RUNNING -> MyColors.accent
    MacroRunStatus.PASSED -> MyColors.ok
    MacroRunStatus.FAILED -> MyColors.fail
    MacroRunStatus.STOPPED -> MyColors.warn
}

package ui.sections.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import java.awt.datatransfer.StringSelection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import model.ComponentKind
import model.PackageComponent
import store.AppStore
import ui.theme.MyColors
import ui.widgets.HelpText

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ComponentsDialog(model: AppStore, onClose: () -> Unit) {
    var components by remember { mutableStateOf<List<PackageComponent>?>(null) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val pkg = model.state.selectedPackage
    LaunchedEffect(pkg) { model.loadComponents { components = it } }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Components of $pkg") },
        text = {
            Column(Modifier.width(620.dp).heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                val list = components
                when {
                    list == null -> Text("Reading...", color = MyColors.textMuted, fontSize = 12.sp)
                    list.isEmpty() -> Text("No components found", color = MyColors.textMuted, fontSize = 12.sp)
                    else -> list.groupBy { it.kind }.forEach { (kind, items) ->
                        Text(kind.label, color = MyColors.accent, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        items.forEach { c ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(c.className.removePrefix(c.packageName), fontSize = 11.sp, color = MyColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                TextButton({ model.setComponentEnabled(c, true) }) { Text("Enable", fontSize = 11.sp) }
                                TextButton({ model.setComponentEnabled(c, false) }) { Text("Disable", fontSize = 11.sp) }
                                if (kind.startVerb != null) TextButton({ model.startComponent(c) }) { Text(if (kind == ComponentKind.RECEIVER) "Broadcast" else "Start", fontSize = 11.sp) }
                                TextButton({ scope.launch { clipboard.setClipEntry(ClipEntry(StringSelection(c.flat))) } }) { Text("Copy", fontSize = 11.sp) }
                            }
                        }
                    }
                }
                HelpText("Lists components that declare intent filters, plus providers. Disabling a component needs a device that allows it (root or a debuggable app on some builds).")
            }
        },
        confirmButton = { TextButton(onClose) { Text("Close") } },
    )
}

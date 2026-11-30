package ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import compose.icons.TablerIcons
import compose.icons.tablericons.Copy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.asAwtTransferable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import model.ClipboardEntry
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.CardX
import ui.widgets.TextFieldX
import ui.widgets.buttons.BtnIcon

@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun ClipboardPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf(TextFieldValue("")) }
    var text by remember { mutableStateOf(TextFieldValue("")) }
    var editing by remember { mutableStateOf<String?>(null) }

    fun resetEditor() {
        label = TextFieldValue("")
        text = TextFieldValue("")
        editing = null
    }

    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding).fillMaxSize()) {
            Text(
                "Hold several named texts, for example logins of different test users, " +
                        "and copy any of them to the system clipboard with one click.",
                color = MyColors.textSecondary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.weight(1f),
                    value = label,
                    label = "Label (for example a user name)",
                    onValueChange = { label = it },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                TextFieldX(
                    modifier = Modifier.weight(1f),
                    value = text,
                    label = "Text to keep",
                    onValueChange = { text = it },
                )
                BtnIcon(
                    icon = Icons.Rounded.Refresh,
                    onClick = {
                        scope.launch {
                            val pasted = clipboard.getClipEntry()?.asAwtTransferable
                                ?.takeIf { it.isDataFlavorSupported(DataFlavor.stringFlavor) }
                                ?.getTransferData(DataFlavor.stringFlavor) as? String
                            pasted?.let { text = TextFieldValue(it) }
                        }
                    },
                    description = "Paste from system clipboard",
                )
                BtnIcon(
                    icon = Icons.Rounded.Check,
                    enabled = label.text.isNotBlank() && text.text.isNotEmpty(),
                    onClick = {
                        model.saveClipboardEntry(ClipboardEntry(label.text.trim(), text.text), editing)
                        resetEditor()
                    },
                    description = "Save entry",
                )
                BtnIcon(
                    icon = Icons.Rounded.Clear,
                    onClick = { resetEditor() },
                    description = "Clear form",
                )
            }

            Text("Entries (${model.state.clipboardEntries.size})", color = MyColors.textPrimary)
            if (model.state.clipboardEntries.isEmpty()) {
                Text("No saved entries", color = MyColors.textMuted)
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(model.state.clipboardEntries, key = { it.label }) { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        BtnIcon(
                            icon = TablerIcons.Copy,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(StringSelection(entry.text))) } },
                            description = "Copy to system clipboard",
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(
                                entry.label,
                                color = MyColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                entry.text.replace('\n', ' '),
                                color = MyColors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BtnIcon(
                            icon = Icons.Rounded.Edit,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = {
                                label = TextFieldValue(entry.label)
                                text = TextFieldValue(entry.text)
                                editing = entry.label
                            },
                            description = "Edit",
                        )
                        BtnIcon(
                            icon = Icons.Rounded.Delete,
                            buttonSize = Dimensions.btnSizeSmall,
                            iconSize = Dimensions.btnIconSizeSmall,
                            onClick = { model.deleteClipboardEntry(entry.label) },
                            description = "Delete",
                        )
                    }
                }
            }
        }
    }
}

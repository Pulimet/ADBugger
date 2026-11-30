package ui.sections.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Bookmark
import compose.icons.tablericons.Bookmarks
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Link
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Trash
import model.DeepLink
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.packages_btn_open
import net.alexandroid.adbugger.adbugger.generated.resources.packages_input_deep_link
import net.alexandroid.adbugger.adbugger.generated.resources.packages_save_value_key_input_deep_link
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX

@Composable
fun DeepLinkTab(model: AppStore = koinInject()) {
    var url by remember { mutableStateOf(TextFieldValue("")) }
    var title by remember { mutableStateOf(TextFieldValue("")) }
    var query by remember { mutableStateOf(TextFieldValue("")) }
    // Title of the saved link being edited, so saving renames it instead of adding a copy
    var editingTitle by remember { mutableStateOf<String?>(null) }
    val isPackageSelected = model.state.selectedPackage != AppStore.PACKAGE_NONE
    val saved = model.state.savedDeepLinks
    val filtered = saved.filter { it.matches(query.text) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp)
    ) {
        SectionCard(
            title = "Open a deep link",
            icon = TablerIcons.Link,
            description = "Sends a VIEW intent with the url to the selected package, the same as tapping the link on the device. " +
                    "Works for custom schemes (myapp://home) and verified https App Links.",
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                TextFieldX(
                    value = url,
                    onValueChange = { url = it },
                    label = stringResource(Res.string.packages_input_deep_link),
                    modifier = Modifier.weight(1f),
                    saveValueKey = stringResource(Res.string.packages_save_value_key_input_deep_link),
                )
                ActionButton(
                    text = stringResource(Res.string.packages_btn_open),
                    icon = TablerIcons.ExternalLink,
                    primary = true,
                    enabled = isPackageSelected && url.text.isNotBlank(),
                    onClick = { model.onOpenDeepLink(url.text.trim()) },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                TextFieldX(
                    value = title,
                    onValueChange = { title = it },
                    label = "Title (to save this link)",
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = if (editingTitle != null) "Update" else "Save",
                    icon = TablerIcons.DeviceFloppy,
                    enabled = title.text.isNotBlank() && url.text.isNotBlank(),
                    onClick = {
                        if (model.saveDeepLink(DeepLink(title.text, url.text), editingTitle)) {
                            title = TextFieldValue("")
                            editingTitle = null
                        }
                    },
                )
            }
            if (!isPackageSelected) {
                HelpText("Select a package first. The link is opened in that app.", Modifier.padding(top = 8.dp))
            }
        }

        SectionCard(
            title = "Saved deep links",
            icon = TablerIcons.Bookmarks,
            modifier = Modifier.weight(1f),
            trailing = { Pill("${saved.size}") },
        ) {
            if (saved.isEmpty()) {
                HelpText(
                    "Nothing saved yet. Enter a url and a title above and press Save to keep links you open often.",
                    Modifier.padding(top = 10.dp)
                )
                return@SectionCard
            }
            TextFieldX(
                value = query,
                onValueChange = { query = it },
                label = "Search by title or url",
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            if (filtered.isEmpty()) {
                HelpText("No saved link matches \"${query.text}\".", Modifier.padding(top = 10.dp))
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                items(filtered, key = { it.title }) { link ->
                    ListRowCard(
                        title = link.title,
                        subtitle = link.url,
                        icon = TablerIcons.Bookmark,
                        selected = link.title == editingTitle,
                    ) {
                        RowIconButton(TablerIcons.PlayerPlay, "Open in the selected package", enabled = isPackageSelected, onClick = {
                            url = TextFieldValue(link.url)
                            model.onOpenDeepLink(link.url)
                        })
                        RowIconButton(TablerIcons.Pencil, "Edit", onClick = {
                            url = TextFieldValue(link.url)
                            title = TextFieldValue(link.title)
                            editingTitle = link.title
                        })
                        RowIconButton(TablerIcons.Trash, "Delete", onClick = {
                            if (editingTitle == link.title) editingTitle = null
                            model.deleteDeepLink(link.title)
                        })
                    }
                }
            }
        }
    }
}

package ui.sections.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import compose.icons.tablericons.Code
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Send
import compose.icons.tablericons.Trash
import model.ExtraType
import model.Extras
import model.IntentMode
import model.IntentSpec
import org.koin.compose.koinInject
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntentTab(model: AppStore = koinInject()) {
    var spec by remember { mutableStateOf(IntentSpec()) }
    var title by remember { mutableStateOf(TextFieldValue("")) }
    var editingTitle by remember { mutableStateOf<String?>(null) }
    var extraKey by remember { mutableStateOf(TextFieldValue("")) }
    var extraValue by remember { mutableStateOf(TextFieldValue("")) }
    var extraType by remember { mutableStateOf(ExtraType.STRING) }
    val saved = model.state.savedIntents
    val problem = spec.validate()

    @Composable
    fun RowScope.field(label: String, value: String, onChange: (String) -> Unit) {
        // Keeps the cursor while typing, and follows changes made outside (loading a saved intent)
        var field by remember { mutableStateOf(TextFieldValue(value)) }
        if (field.text != value) field = TextFieldValue(value)
        TextFieldX(
            value = field,
            onValueChange = { field = it; onChange(it.text) },
            label = label,
            modifier = Modifier.weight(1f),
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())
    ) {
        SectionCard(
            title = "Intent builder",
            icon = TablerIcons.Send,
            description = "Builds a full am start, am broadcast or am startservice command. " +
                    "Categories and flags are separated by commas. Flags take names (NEW_TASK, CLEAR_TOP) or numbers (0x10000000).",
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                IntentMode.entries.forEach { mode ->
                    ActionButton(
                        text = mode.label,
                        icon = TablerIcons.Send,
                        primary = spec.mode == mode,
                        onClick = { spec = spec.copy(mode = mode) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field("Action", spec.action) { spec = spec.copy(action = it) }
                field("Component (pkg/.Activity)", spec.component) { spec = spec.copy(component = it) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field("Data (uri)", spec.data) { spec = spec.copy(data = it) }
                field("MIME type", spec.mimeType) { spec = spec.copy(mimeType = it) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field("Categories", spec.categories) { spec = spec.copy(categories = it) }
                field("Flags", spec.flags) { spec = spec.copy(flags = it) }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                TextFieldX(extraKey, { extraKey = it }, Modifier.weight(1f), label = "Extra key")
                TextFieldX(extraValue, { extraValue = it }, Modifier.weight(1f), label = "Extra value")
                ActionButton(
                    text = extraType.toString(),
                    icon = TablerIcons.Code,
                    onClick = { extraType = ExtraType.entries[(extraType.ordinal + 1) % ExtraType.entries.size] },
                )
                ActionButton(
                    text = "Add",
                    icon = TablerIcons.Plus,
                    enabled = extraKey.text.isNotBlank(),
                    onClick = {
                        spec = spec.copy(extras = spec.extras + Extras(extraKey.text.trim(), extraValue.text, extraType))
                        extraKey = TextFieldValue("")
                        extraValue = TextFieldValue("")
                    },
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = if (spec.extras.isEmpty()) 0.dp else 8.dp)
            ) {
                spec.extras.forEach { e ->
                    ActionButton(
                        text = "${e.key}=${e.value} (${e.type})",
                        icon = TablerIcons.Trash,
                        onClick = { spec = spec.copy(extras = spec.extras - e) },
                    )
                }
            }
            HelpText(
                if (problem != null) problem else spec.command(),
                Modifier.padding(top = 8.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                ActionButton(
                    text = "Send",
                    icon = TablerIcons.PlayerPlay,
                    primary = true,
                    enabled = problem == null,
                    onClick = { model.sendIntent(spec) },
                )
                TextFieldX(title, { title = it }, Modifier.weight(1f), label = "Title (to save this intent)")
                ActionButton(
                    text = if (editingTitle != null) "Update" else "Save",
                    icon = TablerIcons.DeviceFloppy,
                    enabled = title.text.isNotBlank(),
                    onClick = {
                        if (model.saveIntent(title.text, spec, editingTitle)) {
                            title = TextFieldValue("")
                            editingTitle = null
                        }
                    },
                )
            }
        }

        SectionCard(
            title = "Saved intents",
            icon = TablerIcons.Bookmarks,
            trailing = { Pill("${saved.size}") },
        ) {
            if (saved.isEmpty()) {
                HelpText("Nothing saved yet. Build an intent, enter a title and press Save.", Modifier.padding(top = 10.dp))
                return@SectionCard
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(180.dp)
            ) {
                items(saved, key = { it.title }) { item ->
                    ListRowCard(
                        title = item.title,
                        subtitle = item.spec.command(),
                        icon = TablerIcons.Bookmark,
                        selected = item.title == editingTitle,
                    ) {
                        RowIconButton(TablerIcons.PlayerPlay, "Send", enabled = item.spec.validate() == null, onClick = {
                            model.sendIntent(item.spec)
                        })
                        RowIconButton(TablerIcons.Pencil, "Edit", onClick = {
                            spec = item.spec
                            title = TextFieldValue(item.title)
                            editingTitle = item.title
                        })
                        RowIconButton(TablerIcons.Trash, "Delete", onClick = {
                            if (editingTitle == item.title) editingTitle = null
                            model.deleteIntent(item.title)
                        })
                    }
                }
            }
        }
    }
}

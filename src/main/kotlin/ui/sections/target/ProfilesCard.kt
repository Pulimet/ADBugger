package ui.sections.target

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Users
import model.DeviceProfile
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.TextFieldX

@Composable
fun ProfilesCard(
    profiles: List<DeviceProfile>,
    active: DeviceProfile?,
    hasSelection: Boolean,
    onSave: (String) -> Boolean,
    onApply: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf(TextFieldValue("")) }
    SectionCard(
        title = "Device profiles",
        icon = TablerIcons.Users,
        description = "Save the selected targets as a named group and select them again in one click, from the top bar or with a shortcut.",
        trailing = { Pill("${profiles.size}") },
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        ) {
            TextFieldX(name, { name = it }, Modifier.weight(1f), label = "Profile name")
            ActionButton(
                text = "Save selection",
                icon = TablerIcons.DeviceFloppy,
                enabled = name.text.isNotBlank() && hasSelection,
                onClick = { if (onSave(name.text)) name = TextFieldValue("") },
            )
        }
        if (!hasSelection) HelpText("Select one or more targets to save them as a profile.", Modifier.padding(top = 8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            profiles.forEach { p ->
                ListRowCard(
                    title = p.name,
                    subtitle = p.serials.joinToString(", "),
                    icon = TablerIcons.DeviceMobile,
                    selected = p.name == active?.name,
                ) {
                    RowIconButton(TablerIcons.PlayerPlay, "Select these targets", onClick = { onApply(p.name) })
                    RowIconButton(TablerIcons.Trash, "Delete", onClick = { onDelete(p.name) })
                }
            }
        }
    }
}

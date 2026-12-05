package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import compose.icons.tablericons.Apps
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Send
import model.DefaultRole
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@Composable
fun DefaultAppsCard(model: AppStore, modifier: Modifier = Modifier) {
    var role by remember { mutableStateOf(DefaultRole.SMS) }
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var holder by remember { mutableStateOf("") }
    SectionCard(
        title = "Default apps",
        icon = TablerIcons.Apps,
        description = "See and change which app handles SMS, browser, home, dialer and assistant.",
        modifier = modifier,
    ) {
        SubHeader("Role", modifier = Modifier.padding(top = 4.dp))
        Dropdown(
            DefaultRole.entries.map { it.label },
            onOptionSelected = { label ->
                role = DefaultRole.entries.first { it.label == label }
                holder = ""
            },
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            TextFieldX(
                value = value,
                onValueChange = { value = it },
                label = if (role == DefaultRole.HOME) "Package or package/activity" else "Package name",
                modifier = Modifier.weight(1f),
            )
            ActionButton("Use selected", null, {
                if (model.state.selectedPackage != AppStore.PACKAGE_NONE) value = TextFieldValue(model.state.selectedPackage)
            })
            ActionButton("Set default", TablerIcons.Send, { model.setDefaultApp(role, value.text) }, primary = true)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            ActionButton("Refresh holder", TablerIcons.Refresh, { model.refreshRoleHolder(role) { holder = it } })
            if (holder.isNotEmpty()) HelpText("Current: $holder")
        }
        HelpText("Roles need Android 10 (API 29) or newer. On older devices the command fails and the error shows in ADB Logs.")
    }
}

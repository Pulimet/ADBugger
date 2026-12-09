package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.X
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.SectionCard

@Composable
fun IosPermissionsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val ios = model.state.ios
    val hasSim = model.resolveIosTargets().any { it.isSimulator }
    val app = ios.selectedApp.ifEmpty { null }
    LaunchedEffect(Unit) { model.loadIosPrivacyServices() }
    CardX(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(Dimensions.cardPadding).fillMaxSize()) {
            SectionCard(
                title = "Permissions",
                icon = TablerIcons.Lock,
                description = if (!hasSim) "Not available on physical devices. Boot a simulator to change permissions."
                else "Grant, revoke or reset privacy permissions of " + (app ?: "an app (select one on the Apps page)") + " on the selected simulators.",
                trailing = {
                    ActionButton("Reset all", TablerIcons.Refresh, { model.iosPrivacy("reset", "all", app) }, enabled = hasSim, danger = true)
                },
            )
            if (hasSim) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(ios.privacyServices, key = { it.first }) { (service, text) ->
                        ListRowCard(title = service, subtitle = text) {
                            ActionButton("Grant", TablerIcons.Check, { model.iosPrivacy("grant", service, app) }, enabled = app != null, primary = true)
                            ActionButton("Revoke", TablerIcons.X, { model.iosPrivacy("revoke", service, app) }, Modifier.padding(horizontal = 6.dp), enabled = app != null)
                            ActionButton("Reset", TablerIcons.Refresh, { model.iosPrivacy("reset", service, app) })
                        }
                    }
                }
                if (ios.privacyServices.isEmpty()) HelpText("Could not read the permission list from simctl.")
            }
        }
    }
}

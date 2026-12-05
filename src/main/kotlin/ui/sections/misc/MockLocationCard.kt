package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import compose.icons.tablericons.Check
import compose.icons.tablericons.MapPin
import compose.icons.tablericons.Send
import compose.icons.tablericons.Trash
import model.MockLocation
import model.MockLocations
import store.AppStore
import terminal.commands.SettingsCommands
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MockLocationCard(model: AppStore, modifier: Modifier = Modifier) {
    var lat by remember { mutableStateOf(TextFieldValue("")) }
    var lon by remember { mutableStateOf(TextFieldValue("")) }
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var action by remember { mutableStateOf(TextFieldValue(SettingsCommands.DEFAULT_MOCK_ACTION)) }
    val valid = MockLocations.parseLat(lat.text) != null && MockLocations.parseLon(lon.text) != null
    fun pick(l: MockLocation) {
        lat = TextFieldValue(MockLocations.format(l.lat))
        lon = TextFieldValue(MockLocations.format(l.lon))
    }
    SectionCard(
        title = "Mock location",
        icon = TablerIcons.MapPin,
        description = "Set the GPS position. Emulators use the console, real devices use a mock location app.",
        modifier = modifier,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 4.dp),
        ) {
            TextFieldX(value = lat, onValueChange = { lat = it }, label = "Latitude (-90 to 90)", modifier = Modifier.weight(1f))
            TextFieldX(value = lon, onValueChange = { lon = it }, label = "Longitude (-180 to 180)", modifier = Modifier.weight(1f))
            ActionButton("Set location", TablerIcons.Send, { model.setMockLocation(lat.text, lon.text, action.text) }, enabled = valid, primary = true)
        }
        SubHeader("Presets", modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MockLocations.presets.forEach { ActionButton(it.name, null, { pick(it) }) }
        }
        SubHeader("Saved spots", modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextFieldX(value = name, onValueChange = { name = it }, label = "Name", modifier = Modifier.weight(1f))
            ActionButton("Save spot", TablerIcons.Check, { model.saveMockLocation(name.text, lat.text, lon.text) }, enabled = valid && name.text.isNotBlank())
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
            model.state.savedMockLocations.forEach { spot ->
                ActionButton(spot.name, null, { pick(spot) })
                ActionButton("", TablerIcons.Trash, { model.deleteMockLocation(spot.name) }, danger = true)
            }
        }
        SubHeader("Real device", modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextFieldX(value = action, onValueChange = { action = it }, label = "Broadcast action", modifier = Modifier.weight(1f))
            ActionButton("Allow for selected package", TablerIcons.MapPin, model::allowMockLocationForSelectedPackage)
        }
        HelpText(
            "A real device needs a debuggable app that feeds mock locations and listens to the broadcast action above. " +
                "Allow grants the mock location app op and the location permissions to the selected package."
        )
    }
}

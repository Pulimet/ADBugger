package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import compose.icons.tablericons.Bell
import compose.icons.tablericons.MapPin
import compose.icons.tablericons.Moon
import compose.icons.tablericons.Photo
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Send
import compose.icons.tablericons.Settings
import compose.icons.tablericons.Sun
import compose.icons.tablericons.Upload
import model.MockLocations
import model.ios.IosContentSizes
import model.ios.IosLocales
import model.ios.IosLocationInput
import model.ios.IosNetworkPreset
import model.ios.IosOrientation
import model.ios.IosPushPayload
import model.ios.IosStatusBar
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.Dropdown
import ui.widgets.FileDialog
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.TextFieldX
import ui.widgets.tabs.Tabs
import java.awt.FileDialog as AwtFileDialog

@Composable
fun IosDeviceControlsPage(modifier: Modifier = Modifier) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Tabs(listOf("Display", "Location", "System", "Extras", "Settings"), saveSelectedTabKey = "iosControlsTab") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    when (it) {
                        0 -> DisplayTab()
                        1 -> LocationTab()
                        2 -> SystemTab()
                        3 -> ExtrasTab()
                        4 -> SettingsTab()
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayTab(model: AppStore = koinInject()) {
    val c = model.iosControls ?: return
    SectionCard("Appearance", icon = TablerIcons.Sun, description = "Switches light and dark mode. The top bar day and night buttons do the same.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionButton("Light", TablerIcons.Sun, { c.setAppearance(false) })
            ActionButton("Dark", TablerIcons.Moon, { c.setAppearance(true) })
            ActionButton("Contrast on", TablerIcons.Settings, { c.setIncreaseContrast(true) })
            ActionButton("Contrast off", TablerIcons.Settings, { c.setIncreaseContrast(false) })
        }
    }
    SectionCard("Orientation", icon = TablerIcons.Refresh, description = "Real devices rotate directly. A simulator is rotated through its Device menu, which needs the Accessibility permission, and only left and right are available.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IosOrientation.entries.forEach { ActionButton(it.label, TablerIcons.Refresh, { c.setOrientation(it) }) }
        }
    }
    SectionCard("Content size", icon = TablerIcons.Settings, description = "Dynamic Type size.") {
        Dropdown(IosContentSizes.all, { c.setContentSize(it) }, title = "Size", minWidth = 260.dp)
    }
}

@Composable
private fun LocationTab(model: AppStore = koinInject()) {
    val c = model.iosControls ?: return
    var lat by remember { mutableStateOf(TextFieldValue("")) }
    var lon by remember { mutableStateOf(TextFieldValue("")) }
    var route by remember { mutableStateOf(TextFieldValue("")) }
    var speed by remember { mutableStateOf(TextFieldValue("20")) }
    val latV = MockLocations.parseLat(lat.text)
    val lonV = MockLocations.parseLon(lon.text)
    SectionCard("Location", icon = TablerIcons.MapPin, description = "Sets a fixed location on simulators and real devices.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.Bottom) {
            TextFieldX(lat, { lat = it }, Modifier.width(140.dp), label = "Latitude", isError = lat.text.isNotEmpty() && latV == null)
            TextFieldX(lon, { lon = it }, Modifier.width(140.dp), label = "Longitude", isError = lon.text.isNotEmpty() && lonV == null)
            ActionButton("Set", TablerIcons.MapPin, { c.setLocation(latV!!, lonV!!) }, enabled = latV != null && lonV != null, primary = true)
            ActionButton("Save", TablerIcons.Upload, { model.saveMockLocation("${lat.text}, ${lon.text}", lat.text, lon.text) }, enabled = latV != null && lonV != null)
            ActionButton("Clear", TablerIcons.PlayerStop, { c.clearLocation() })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
            (MockLocations.presets + model.state.savedMockLocations).forEach { place ->
                ActionButton(place.name, TablerIcons.MapPin, { c.setLocation(place.lat, place.lon) })
            }
        }
    }
    val waypoints = IosLocationInput.parseWaypoints(route.text)
    SectionCard("Route", icon = TablerIcons.PlayerPlay, description = "One lat,lon pair per line, at least two. Speed is in meters per second.") {
        TextFieldX(route, { route = it }, Modifier.fillMaxWidth(), label = "Waypoints", singleLine = false, maxLines = 5, height = 110.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
            TextFieldX(speed, { speed = it }, Modifier.width(100.dp), label = "Speed")
            ActionButton("Start", TablerIcons.PlayerPlay, { c.startRoute(speed.text.trim().toIntOrNull() ?: 20, waypoints!!) }, enabled = waypoints != null, primary = true)
        }
    }
}

@Composable
private fun SystemTab(model: AppStore = koinInject()) {
    val c = model.iosControls ?: return
    var volume by remember { mutableStateOf(TextFieldValue("50")) }
    var locale by remember { mutableStateOf(TextFieldValue("en_US")) }
    var bar by remember { mutableStateOf(IosStatusBar()) }
    var time by remember { mutableStateOf(TextFieldValue(bar.time)) }
    SectionCard("Network condition", icon = TablerIcons.Settings, description = "Real devices only, through pymobiledevice3. iOS 17 and newer need a running tunnel.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IosNetworkPreset.entries.forEach { ActionButton(it.label, TablerIcons.Settings, { c.setNetworkPreset(it) }) }
            ActionButton("Clear", TablerIcons.PlayerStop, { c.setNetworkPreset(null) })
        }
        if (model.state.ios.controlsNote.isNotEmpty()) HelpText(model.state.ios.controlsNote)
    }
    SectionCard("Volume", icon = TablerIcons.Settings, description = "Real devices only. 0 to 100.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.Bottom) {
            TextFieldX(volume, { volume = it }, Modifier.width(100.dp), label = "Volume")
            ActionButton("Set", TablerIcons.Send, { c.setVolume(volume.text.trim().toIntOrNull() ?: 50) }, primary = true)
        }
    }
    SectionCard("Locale", icon = TablerIcons.Settings, description = "Simulators only. Restart the simulator afterwards.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.Bottom) {
            TextFieldX(locale, { locale = it }, Modifier.width(140.dp), label = "Locale")
            Dropdown(IosLocales.presets, { locale = TextFieldValue(it) }, title = "Preset", minWidth = 120.dp)
            ActionButton("Apply", TablerIcons.Send, { c.setLocale(locale.text.trim()) }, primary = true)
        }
    }
    SectionCard("Status bar", icon = TablerIcons.Settings, description = "Simulators only. Useful for clean screenshots.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.Bottom) {
            TextFieldX(time, { time = it; bar = bar.copy(time = it.text) }, Modifier.width(100.dp), label = "Time")
            Dropdown(IosStatusBar.batteryStates, { bar = bar.copy(batteryState = it) }, title = "Battery", initialSelection = bar.batteryState)
            Dropdown((0..3).map { "$it" }, { bar = bar.copy(wifiBars = it.toInt()) }, title = "Wi-Fi bars", initialSelection = "${bar.wifiBars}")
            Dropdown((0..4).map { "$it" }, { bar = bar.copy(cellularBars = it.toInt()) }, title = "Cell bars", initialSelection = "${bar.cellularBars}")
            ActionButton("Apply", TablerIcons.Send, { c.setStatusBar(bar) }, primary = true)
            ActionButton("Clear", TablerIcons.PlayerStop, { c.clearStatusBar() })
        }
    }
    SectionCard("Biometrics", icon = TablerIcons.Settings, description = "Face ID and Touch ID. Simulators need biometrics enrolled first.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionButton("Enroll", TablerIcons.Settings, { c.enrollBiometrics(true) })
            ActionButton("Face match", TablerIcons.PlayerPlay, { c.biometric(success = true, finger = false) })
            ActionButton("Face fail", TablerIcons.PlayerStop, { c.biometric(success = false, finger = false) })
            ActionButton("Touch match", TablerIcons.PlayerPlay, { c.biometric(success = true, finger = true) })
            ActionButton("Touch fail", TablerIcons.PlayerStop, { c.biometric(success = false, finger = true) })
        }
    }
}

@Composable
private fun ExtrasTab(model: AppStore = koinInject()) {
    val c = model.iosControls ?: return
    var payload by remember { mutableStateOf(TextFieldValue(IosPushPayload.presets.getValue("Alert"))) }
    var picking by remember { mutableStateOf<String?>(null) }
    val problem = IosPushPayload.validate(payload.text)
    val app = model.state.ios.selectedApp
    picking?.let { kind ->
        FileDialog(mode = AwtFileDialog.LOAD, title = if (kind == "media") "Choose a photo or video" else "Choose a PEM certificate") { dir, file ->
            picking = null
            if (dir != null && file != null) {
                val f = java.io.File(dir, file)
                if (kind == "media") c.addMedia(listOf(f)) else c.addRootCert(f)
            }
        }
    }
    SectionCard("Push notification", icon = TablerIcons.Bell, description = "Simulators only. Sent to " + app.ifEmpty { "the selected app (choose one on the Apps page)" } + ".") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IosPushPayload.presets.forEach { (name, json) -> ActionButton(name, TablerIcons.Bell, { payload = TextFieldValue(json) }) }
        }
        TextFieldX(payload, { payload = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), label = "Payload", singleLine = false, maxLines = 8, height = 140.dp, isError = problem != null)
        problem?.let { HelpText(it) }
        ActionButton("Send", TablerIcons.Send, { c.pushNotification(payload.text) }, enabled = problem == null && app.isNotEmpty(), primary = true)
    }
    SectionCard("Media and certificates", icon = TablerIcons.Photo, description = "Simulators only.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionButton("Add photo or video", TablerIcons.Photo, { picking = "media" })
            ActionButton("Add root certificate", TablerIcons.Upload, { picking = "cert" })
        }
    }
}

@Composable
private fun SettingsTab(model: AppStore = koinInject()) {
    val ios = model.state.ios
    var domain by remember { mutableStateOf(TextFieldValue(ios.settingsDomain)) }
    SectionCard("Settings browser", icon = TablerIcons.Settings, description = "Reads a preference domain of a booted simulator. Read only.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.Bottom) {
            TextFieldX(domain, { domain = it }, Modifier.width(300.dp), label = "Domain")
            ActionButton("Read", TablerIcons.Refresh, { model.iosControls?.readSettings(domain.text.trim()) }, primary = true)
        }
        if (ios.settingsText.isNotEmpty()) {
            androidx.compose.material.Text(ios.settingsText, color = ui.theme.MyColors.textSecondary, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

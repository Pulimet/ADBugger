package store

import androidx.compose.ui.input.key.key
import kotlinx.coroutines.launch
import model.NetworkStatus
import model.PowerControls
import model.SensorSummary
import model.SettingsEntry
import terminal.commands.AmCommands
import terminal.commands.CmdCommands
import terminal.commands.ContentCommands
import terminal.commands.DumpsysCommands
import terminal.commands.InputCommands
import terminal.commands.PmCommands
import terminal.commands.SettingsCommands

interface DeviceSettingsOps : StoreContext {
    fun loadSettings(namespace: String, onResult: (List<SettingsEntry>) -> Unit) {
        val serial = firstTargetOrLog("read settings") ?: return
        launch { onResult(SettingsEntry.parseList(terminal.runShellWithOutput(listOf(serial), SettingsCommands.list(namespace)))) }
    }

    fun putSetting(namespace: String, key: String, value: String, onDone: () -> Unit) {
        if (key.isBlank()) return
        runShellShowing(SettingsCommands.put(namespace, key.trim(), value)) { onDone() }
    }

    fun deleteSetting(namespace: String, key: String, onDone: () -> Unit) {
        runShellShowing(SettingsCommands.delete(namespace, key)) { onDone() }
    }

    fun getSetting(namespace: String, key: String, onResult: (String) -> Unit) {
        val serial = firstTargetOrLog("read a setting") ?: return
        launch { onResult(terminal.runShellWithOutput(listOf(serial), SettingsCommands.get(namespace, key.trim())).joinToString("\n")) }
    }

    fun contentQuery(uri: String, onResult: (List<String>) -> Unit) {
        val serial = firstTargetOrLog("run a content query") ?: return
        if (uri.isBlank()) return
        launch { onResult(terminal.runShellWithOutput(listOf(serial), ContentCommands.query(uri.trim()))) }
    }

    fun setStayAwake(mode: String) = runShellShowing(SettingsCommands.stayOn(mode))

    fun setScreenTimeout(ms: Int) = runShellShowing(SettingsCommands.setScreenTimeout(ms))

    fun readScreenTimeout(onResult: (String) -> Unit) {
        val serial = firstTargetOrLog("read the screen timeout") ?: return
        launch { onResult(terminal.runShellWithOutput(listOf(serial), SettingsCommands.GET_SCREEN_TIMEOUT).firstOrNull().orEmpty()) }
    }

    fun setCarMode(enabled: Boolean) = runShellShowing(CmdCommands.carMode(enabled))

    fun setSensorBlocked(sensor: String, blocked: Boolean) {
        CmdCommands.sensorPrivacy(sensor, blocked)?.let { runShellShowing(it) }
    }

    fun loadSensorSummary(onResult: (String) -> Unit) {
        val serial = firstTargetOrLog("read the sensors") ?: return
        launch { onResult(SensorSummary.parse(terminal.runShellWithOutput(listOf(serial), CmdCommands.SENSOR_SERVICE))) }
    }

    fun setDoze(enabled: Boolean) = runShellShowing(DumpsysCommands.doze(enabled))

    fun readVolume(stream: PowerControls.VolumeStream, onResult: (PowerControls.VolumeInfo?) -> Unit) {
        val serial = firstTargetOrLog("read the volume") ?: return
        launch { onResult(PowerControls.parseVolume(terminal.runShellWithOutput(listOf(serial), CmdCommands.getVolume(stream.id)))) }
    }

    /** Sets a volume level, and falls back to volume keys when the media_session command is not supported. */
    fun setVolume(stream: PowerControls.VolumeStream, level: Int, previous: Int, min: Int, max: Int) {
        val target = PowerControls.clampVolume(level, min, max)
        launch {
            val output = terminal.runShellWithOutput(state.selectedTargetsList, CmdCommands.setVolume(stream.id, target))
            if (PowerControls.looksFailed(output)) {
                log("Volume command failed, using volume keys instead (media stream only)")
                val key = InputCommands.getVolumeKey(target > previous)
                repeat(kotlin.math.abs(target - previous)) { terminal.runShell(state.selectedTargetsList, key) }
            }
        }
    }

    fun loadComponents(onResult: (List<model.PackageComponent>) -> Unit) {
        val pkg = selectedPackageOrNull() ?: run { log("Select a package first"); return }
        val serial = firstTargetOrLog("read the components") ?: return
        launch {
            val lines = terminal.runShellWithOutput(listOf(serial), PmCommands.dumpPackage(pkg))
            onResult(model.PackageComponents.parse(lines, pkg))
        }
    }

    fun setComponentEnabled(component: model.PackageComponent, enabled: Boolean) =
        runShellShowing(PmCommands.setComponentEnabled(component.flat, enabled))

    fun startComponent(component: model.PackageComponent) {
        val command = AmCommands.startComponent(component.kind, component.flat) ?: return
        runShellShowing(command)
    }

    fun telephony(command: String?, invalid: String) {
        if (command == null) { log(invalid); return }
        runShellShowing(command)
    }

    fun startHotspot(ssid: String, security: String, passphrase: String) {
        NetworkStatus.validateHotspot(ssid, security, passphrase)?.let { log(it); return }
        runShellShowing(CmdCommands.startSoftAp(ssid.trim(), security, passphrase))
    }

    fun stopHotspot() = runShellShowing(CmdCommands.stopSoftAp())

    /** Reads Wi-Fi, mobile data and telephony state from the first selected target. */
    fun loadNetworkStatus(onResult: (String, String?) -> Unit) {
        val serial = firstTargetOrLog("read the network status") ?: return
        launch {
            val wifiRaw = terminal.runShellWithOutput(listOf(serial), CmdCommands.WIFI_STATUS)
            val dataRaw = terminal.runShellWithOutput(listOf(serial), CmdCommands.MOBILE_DATA_STATE)
            val telRaw = terminal.runShellWithOutput(listOf(serial), CmdCommands.TELEPHONY_REGISTRY)
            val ip = state.deviceInfo[serial]?.ip.orEmpty()
            fun label(v: Boolean?) = when (v) { true -> "on"; false -> "off"; null -> "unknown" }
            val summary = "Wi-Fi: ${label(NetworkStatus.parseWifiEnabled(wifiRaw))}\n" +
                "Mobile data: ${label(NetworkStatus.parseMobileData(dataRaw))}\n" +
                "IP: ${ip.ifEmpty { "unknown" }}\n" +
                "SIM: ${NetworkStatus.parseTelephony(telRaw)}"
            onResult(summary, (wifiRaw + dataRaw + telRaw.take(200)).joinToString("\n"))
        }
    }

}

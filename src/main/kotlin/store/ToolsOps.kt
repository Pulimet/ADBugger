package store

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import java.io.File
import kotlinx.coroutines.launch
import model.ExtraType
import model.Extras
import model.Package
import store.AppStore.Companion.PACKAGE_NONE

interface ToolsOps : StoreContext {
    fun checkPlatformTools() {
        launch {
            val result = terminal.checkPlatformTools()
            val isAdbAccessOk =
                result.isNotEmpty() && result[0].contains("Android Debug Bridge version")
            setState { copy(isAdbAccessOk = if (isAdbAccessOk) Status.OK else Status.FAIL) }
        }
    }

    // scrcpy can be installed with "brew install scrcpy"
    fun checkScrcpy() {
        launch {
            val result = terminal.checkScrcpy()
            val isOk = result.any { it.contains("scrcpy", ignoreCase = true) }
            val resolved = if (isOk) terminal.locateScrcpy() else ""
            setState { copy(isScrcpyAccessOk = if (isOk) Status.OK else Status.FAIL, scrcpyResolvedPath = resolved) }
        }
    }

    /** Opens a scrcpy window for each selected device (all devices when none is selected). */
    fun mirrorScreen() {
        launch {
            val serials = terminal.resolveTargets(state.selectedTargetsList)
            if (serials.isEmpty()) {
                log("No device connected")
                return@launch
            }
            if (terminal.locateScrcpy().isBlank()) {
                log("scrcpy not found. Install it with \"brew install scrcpy\" or set its folder in Settings.")
                setState { copy(isScrcpyAccessOk = Status.FAIL) }
                return@launch
            }
            terminal.mirrorScreens(serials)
        }
    }

    /** Screenshot of the first selected device (or the first connected one), or null when none is available. */
    suspend fun capturePreview(): File? {
        val serial = terminal.resolveTargets(state.selectedTargetsList).firstOrNull() ?: run {
            log("No device connected")
            return null
        }
        return terminal.capturePreview(serial)
    }

    fun checkEmulators() {
        launch {
            val result = terminal.checkEmulators()
            val isEmulatorAccessOk =
                result.isNotEmpty() && result[0].contains("Android emulator version")
            setState { copy(isEmulatorAccessOk = if (isEmulatorAccessOk) Status.OK else Status.FAIL) }
        }
    }

    fun testLaunch(selectedActivity: String) {
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select Target and Package before")
            return
        }
        launch {
            terminal.testLaunch(
                state.selectedTargetsList,
                selectedActivity,
                state.launchExtras
            )
        }
    }

    fun onGetPackageActivities() {
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select Target and Package before")
            return
        }
        launch { terminal.getPackageActivities(state.selectedTargetsList, state.selectedPackage) }
    }

    fun addExtra(key: String, value: String, type: String) {
        if (key.trim().isEmpty() || value.trim().isEmpty()) {
            log("Key and value could not be empty")
            return
        }
        setState {
            copy(
                launchExtras = launchExtras.toMutableList()
                    .also { it.add(Extras(key, value, ExtraType.fromName(type))) }
            )
        }
    }

    fun onExtraDeleteClick(key: String) {
        setState {
            copy(launchExtras = state.launchExtras.filter {
                it.key != key
            })
        }
    }

    fun onStartServer() {
        launch { terminal.startAdbServer() }
    }

    fun onKillServer() {
        launch { terminal.killAdbServer() }
    }

    fun onAdbUsb() {
        setState { copy(wirelessHint = null) }
        launch { terminal.adbUsb(state.selectedTargetsList) }
    }

    fun onAdbTcpIp(port: String) {
        launch { terminal.adbTcpIp(port, state.selectedTargetsList) }
        setState {
            copy(wirelessHint = "The device now listens on TCP port $port and stays that way until it reboots or you switch back. " +
                "Connect over Wi-Fi first, then unplug. Anyone on the same network can reach an open port, so use trusted networks only.")
        }
    }

    fun dismissWirelessHint() = setState { copy(wirelessHint = null) }

    fun onDisconnectAll() {
        launch { terminal.disconnectAll() }
    }

    fun onAdbConnect(ip: String, port: String) {
        launch { terminal.adbConnect(ip, port) }
    }

    fun onAdbDisconnect(ip: String, port: String) {
        launch { terminal.adbDisconnect(ip, port) }
    }

    fun onAdbPair(ip: String, port: String, code: String) {
        launch { terminal.adbPair(ip, port, code) }
    }

    fun onGetDeviceIp() {
        launch { terminal.getDeviceIp(state.selectedTargetsList) }
    }

}

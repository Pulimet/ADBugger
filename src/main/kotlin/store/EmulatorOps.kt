package store

import kotlinx.coroutines.launch
import model.RunEmulatorParams
import terminal.commands.EmulatorCommands

interface EmulatorOps : StoreContext {
    fun onLaunchEmulatorClick(emulatorName: String, params: RunEmulatorParams) {
        launch { terminal.launchEmulator(emulatorName, params) }
    }

    fun onWipeAndLaunch(emulatorName: String) {
        launch { terminal.wipeAndLaunchEmulator(emulatorName) }
    }

    fun loadAvdOptions() {
        launch {
            val images = terminal.systemImages()
            setState { copy(systemImages = images) }
            val devices = terminal.avdDevices()
            setState { copy(avdDevices = devices) }
        }
    }

    fun onInstallSystemImage(api: String, tag: String, abi: String) {
        val image = EmulatorCommands.systemImageId(api, tag, abi)
        if (image == null) {
            log("Invalid system image values")
            return
        }
        if (state.isSystemImageInstalling) return
        setState { copy(isSystemImageInstalling = true, systemImageInstallStatus = "Installing $image...") }
        launch {
            try {
                log("Installing $image with sdkmanager")
                val exitCode = terminal.installSystemImage(image) { log(it) }
                if (exitCode == 0) {
                    setState { copy(systemImageInstallStatus = "Installed $image.") }
                    loadAvdOptions()
                } else {
                    setState { copy(systemImageInstallStatus = "Installation failed (exit $exitCode). See Logs > Command history.") }
                    log("System image installation failed (exit $exitCode)")
                }
            } catch (e: java.io.IOException) {
                setState { copy(systemImageInstallStatus = "Could not start sdkmanager. See Logs > Command history.") }
                log("Could not start sdkmanager: ${e.message}")
            } finally {
                setState { copy(isSystemImageInstalling = false) }
            }
        }
    }

    fun onCreateEmulator(name: String, image: String, device: String) {
        if (!EmulatorCommands.isValidAvdName(name)) {
            log("Emulator name may contain only letters, digits, dot, underscore and dash")
            return
        }
        if (!EmulatorCommands.isValidSdkId(image) || (device.isNotEmpty() && !EmulatorCommands.isValidSdkId(device))) {
            log("Invalid system image or device profile")
            return
        }
        launch {
            setState { copy(isAvdBusy = true) }
            try {
                terminal.createAvd(name, image, device)
            } finally {
                setState { copy(isAvdBusy = false) }
            }
            getEmulatorsListClick()
        }
    }

    fun onDeleteEmulator(emulatorName: String) {
        if (!EmulatorCommands.isValidAvdName(emulatorName)) return
        launch {
            terminal.deleteAvd(emulatorName)
            getEmulatorsListClick()
        }
    }

    fun onKillEmulatorClick(serial: String) {
        launch { terminal.killEmulatorBySerial(serial) }
    }

    fun onKillAllEmulatorClick() {
        launch { terminal.killAllEmulators() }
    }
}

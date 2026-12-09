package store

import kotlinx.coroutines.launch
import model.ios.IosCatalogParser
import model.ios.IosTargetParser
import terminal.ios.DevicectlCommands
import terminal.ios.IosTerminal
import terminal.ios.SimctlCommands

/** Simulator lifecycle: list, boot, shut down, erase, create, clone, delete and runtime download. */
interface IosSimulatorOps : IosOps {
    fun refreshIosSimulators() {
        val terminal = iosTerminal ?: return
        if (state.ios.isLoadingSimulators) return
        updateIos { copy(isLoadingSimulators = true) }
        launch {
            val result = terminal.listSimulators()
            if (!result.isSuccess) log("Could not list simulators (is Xcode installed?)")
            val all = if (result.isSuccess) IosTargetParser.parseSimulators(result.output) else state.ios.simulators
            updateIos { copy(simulators = all, isLoadingSimulators = false) }
        }
    }

    fun loadIosCatalog() {
        val terminal = iosTerminal ?: return
        launch {
            val result = terminal.listCatalog()
            if (result.isSuccess) updateIos { copy(catalog = IosCatalogParser.parse(result.output)) }
        }
    }

    /** Runs the steps in order. A step marked optional may fail without stopping the sequence. */
    private fun runSimulatorSteps(title: String, steps: List<Pair<String, Boolean>>) {
        val terminal = iosTerminal ?: return
        if (state.ios.isSimulatorBusy) return
        updateIos { copy(isSimulatorBusy = true) }
        launch {
            try {
                for ((command, optional) in steps) {
                    val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
                    if (!result.isSuccess && !optional) {
                        log("$title failed: ${result.output.lastOrNull { it.isNotBlank() }.orEmpty()}")
                        break
                    }
                }
            } finally {
                updateIos { copy(isSimulatorBusy = false, isLoadingSimulators = false) }
                refreshIosSimulators()
                refreshIosTargets()
            }
        }
    }

    fun bootIosSimulator(udid: String) = runSimulatorSteps(
        "Boot", listOf(SimctlCommands.boot(udid) to true, SimctlCommands.openInSimulator(udid) to false),
    )

    fun openIosSimulator(udid: String) = runSimulatorSteps("Open", listOf(SimctlCommands.openInSimulator(udid) to false))

    fun shutdownIosSimulator(udid: String) = runSimulatorSteps("Shutdown", listOf(SimctlCommands.shutdown(udid) to false))

    fun shutdownAllIosSimulators() = runSimulatorSteps("Shutdown all", listOf(SimctlCommands.SHUTDOWN_ALL to false))

    fun eraseIosSimulator(udid: String) = runSimulatorSteps(
        "Erase", listOf(SimctlCommands.shutdown(udid) to true, SimctlCommands.erase(udid) to false),
    )

    fun deleteIosSimulator(udid: String) = runSimulatorSteps(
        "Delete", listOf(SimctlCommands.shutdown(udid) to true, SimctlCommands.delete(udid) to false),
    )

    fun cloneIosSimulator(udid: String, name: String) {
        if (!SimctlCommands.isValidName(name.trim())) {
            log("Simulator name may contain only letters, digits, spaces, dot, underscore, dash and parentheses")
            return
        }
        runSimulatorSteps("Clone", listOf(SimctlCommands.shutdown(udid) to true, SimctlCommands.clone(udid, name.trim()) to false))
    }

    fun createIosSimulator(name: String, deviceType: String, runtime: String) {
        if (!SimctlCommands.isValidName(name.trim()) || !SimctlCommands.isValidId(deviceType) || !SimctlCommands.isValidId(runtime)) {
            log("Invalid simulator name, device type or runtime")
            return
        }
        runSimulatorSteps("Create", listOf(SimctlCommands.create(name.trim(), deviceType, runtime) to false))
    }

    /** Reboots a real device. Simulators use shutdown and boot. */
    fun rebootIosDevice(udid: String) {
        val terminal = iosTerminal ?: return
        launch {
            val result = terminal.run(DevicectlCommands.reboot(udid), IosTerminal.ACTION_TIMEOUT_SECONDS)
            if (!result.isSuccess) log("Reboot failed: ${result.output.lastOrNull { it.isNotBlank() }.orEmpty()}")
            refreshIosTargets()
        }
    }

    fun downloadIosRuntime() {
        val terminal = iosTerminal ?: return
        if (state.ios.isDownloadingRuntime) return
        updateIos { copy(isDownloadingRuntime = true, runtimeStatus = "Downloading the iOS runtime...") }
        launch {
            try {
                val code = terminal.downloadRuntime { line ->
                    log(line)
                    if (line.isNotBlank()) updateIos { copy(runtimeStatus = line.trim()) }
                }
                updateIos {
                    copy(runtimeStatus = if (code == 0) "Runtime installed." else "Download failed (exit $code). See Logs > Command history.")
                }
                if (code == 0) loadIosCatalog()
            } catch (e: java.io.IOException) {
                updateIos { copy(runtimeStatus = "Could not start xcodebuild. See Logs > Command history.") }
                log("Could not start xcodebuild: ${e.message}")
            } finally {
                updateIos { copy(isDownloadingRuntime = false) }
            }
        }
    }
}

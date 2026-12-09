package store

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import model.ios.IosContentSizes
import model.ios.IosFileMode
import model.ios.IosFilePaths
import model.ios.IosFileSource
import model.ios.IosFilesState
import model.ios.AfcSource
import model.ios.DeviceContainerSource
import model.ios.IosApp
import model.ios.IosLocales
import model.ios.IosNetworkPreset
import model.ios.IosOrientation
import model.ios.IosPortForward
import model.ios.IosPushPayload
import model.ios.IosState
import model.ios.IosStatusBar
import model.ios.IosTarget
import model.ios.LocalFileSource
import terminal.ios.DevicectlCommands
import terminal.ios.IdeviceCommands
import terminal.ios.IosTerminal
import terminal.ios.PymdCommands
import terminal.ios.SimctlCommands
import utils.SafeFiles

/** iOS files, device controls, location, port forwards and simulator extras. */
class IosControlsController(
    private val terminal: IosTerminal,
    private val scope: CoroutineScope,
    private val state: () -> IosState,
    private val update: (IosState.() -> IosState) -> Unit,
    private val log: (String) -> Unit,
    private val targets: () -> List<IosTarget>,
    private val selectedApp: () -> IosApp?,
    private val filesDir: () -> File,
    private val simulatorRoot: (String) -> File = { File(System.getProperty("user.home"), "Library/Developer/CoreSimulator/Devices/$it/data") },
    private val pullDir: () -> File = { File(System.getProperty("user.home"), "Downloads") },
) {
    private val forwardJobs = mutableMapOf<IosPortForward, Job>()

    // Per target commands. A null builder means the target kind does not support the action.

    fun apply(title: String, sim: ((String) -> String?)?, device: ((String) -> String?)?, onDone: (() -> Unit)? = null) {
        val list = targets()
        if (list.isEmpty()) return log("Connect or boot an iOS target first")
        scope.launch {
            for (target in list) {
                val command = (if (target.isSimulator) sim else device)?.invoke(target.udid)
                if (command == null) {
                    log("$title is not supported on ${if (target.isSimulator) "simulators" else "real devices"}")
                    continue
                }
                val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
                if (!result.isSuccess) log("$title failed on ${target.name}: ${result.output.lastOrNull { it.isNotBlank() }.orEmpty()}")
            }
            onDone?.invoke()
        }
    }

    // Display

    fun setAppearance(dark: Boolean) =
        apply("Appearance", { SimctlCommands.appearance(it, dark) }, { DevicectlCommands.appearance(it, dark) })

    fun setOrientation(orientation: IosOrientation) = apply(
        "Orientation",
        {
            when (orientation) {
                IosOrientation.LANDSCAPE_LEFT -> SimctlCommands.rotate(left = true)
                IosOrientation.LANDSCAPE_RIGHT -> SimctlCommands.rotate(left = false)
                else -> null
            }
        },
        { DevicectlCommands.orientation(it, orientation.devicectl) },
    )

    fun setContentSize(size: String) = apply(
        "Content size", { SimctlCommands.contentSize(it, size) },
        {
            if (IosContentSizes.isAccessibility(size)) DevicectlCommands.textSize(it, IosContentSizes.deviceSize(size))
            else DevicectlCommands.textSize(it, size)
        },
    )

    fun setIncreaseContrast(enabled: Boolean) =
        apply("Increase contrast", { SimctlCommands.increaseContrast(it, enabled) }, { DevicectlCommands.increaseContrast(it, enabled) })

    // Location

    fun setLocation(lat: Double, lon: Double) =
        apply("Location", { SimctlCommands.locationSet(it, lat, lon) }, { DevicectlCommands.locationSet(it, lat, lon) })

    fun startRoute(speed: Int, waypoints: List<Pair<Double, Double>>) = apply(
        "Route", { SimctlCommands.locationStart(it, speed, waypoints) }, { DevicectlCommands.locationRoute(it, speed, waypoints) },
    )

    fun clearLocation() = apply("Clear location", { SimctlCommands.locationClear(it) }, { DevicectlCommands.locationClear(it) })

    // System

    fun setNetworkPreset(preset: IosNetworkPreset?) {
        update { copy(controlsNote = "") }
        apply(
            "Network condition", null,
            { if (preset == null) PymdCommands.conditionClear(it) else PymdCommands.conditionSet(it, preset.profile) },
            onDone = { update { copy(controlsNote = "iOS 17 and newer need a running tunnel: sudo pymobiledevice3 remote tunneld") } },
        )
    }

    fun setVolume(percent: Int) = apply("Volume", null, { DevicectlCommands.volume(it, percent) })

    fun setLocale(locale: String) {
        if (!SimctlCommands.isValidLocale(locale)) return log("Enter a locale such as en_US")
        apply(
            "Locale", { SimctlCommands.setLocale(it, IosLocales.language(locale), locale) }, null,
            onDone = { log("Locale saved. Restart the simulator for apps to pick it up") },
        )
    }

    fun readSettings(domain: String) {
        if (!SimctlCommands.isValidDomain(domain)) return log("Enter a preference domain such as .GlobalPreferences")
        val target = targets().firstOrNull { it.isSimulator } ?: return log("The settings browser needs a booted simulator")
        update { copy(settingsDomain = domain, settingsText = "") }
        scope.launch {
            val result = terminal.run(SimctlCommands.defaultsRead(target.udid, domain), IosTerminal.ACTION_TIMEOUT_SECONDS)
            update { copy(settingsText = result.output.joinToString("\n")) }
        }
    }

    fun biometric(success: Boolean, finger: Boolean) = apply(
        "Biometrics",
        {
            val event = when {
                finger && success -> SimctlCommands.Biometric.FINGER_MATCH
                finger -> SimctlCommands.Biometric.FINGER_FAIL
                success -> SimctlCommands.Biometric.FACE_MATCH
                else -> SimctlCommands.Biometric.FACE_FAIL
            }
            SimctlCommands.biometricEvent(it, event)
        },
        { DevicectlCommands.biometrics(it, success) },
    )

    fun enrollBiometrics(enrolled: Boolean) = apply("Biometric enrollment", { SimctlCommands.biometricEnroll(it, enrolled) }, null)

    // Extras

    fun pushNotification(payload: String) {
        val problem = IosPushPayload.validate(payload)
        if (problem != null) return log(problem)
        val bundle = selectedApp()?.bundleId ?: return log("Select an app first")
        val file = File(SafeFiles.privateDir(filesDir()), "push-payload.json").apply { writeText(payload) }
        apply("Push notification", { SimctlCommands.push(it, bundle, file.absolutePath) }, null)
    }

    fun setStatusBar(bar: IosStatusBar) = apply("Status bar", { SimctlCommands.statusBarOverride(it, bar.overrides()) }, null)

    fun clearStatusBar() = apply("Status bar", { SimctlCommands.statusBarClear(it) }, null)

    fun addMedia(files: List<File>) {
        if (files.isEmpty()) return
        apply("Add media", { SimctlCommands.addMedia(it, files.map(File::getAbsolutePath)) }, null, onDone = { log("Added ${files.size} file(s)") })
    }

    fun addRootCert(file: File) = apply("Root certificate", { SimctlCommands.addRootCert(it, file.absolutePath) }, null)

    // Ports

    fun startPortForward(local: Int, device: Int) {
        val target = targets().singleOrNull { !it.isSimulator } ?: return log("Select one real device to forward a port")
        if (local !in 1..65535 || device !in 1..65535) return log("Ports must be between 1 and 65535")
        val forward = IosPortForward(target.udid, local, device)
        if (forward in forwardJobs) return
        update { copy(portForwards = portForwards + forward) }
        forwardJobs[forward] = scope.launch {
            val code = terminal.stream(IdeviceCommands.proxy(target.udid, local, device)) { }
            if (code != 0) log("iproxy stopped with code $code. Is it installed?")
            forwardJobs.remove(forward)
            update { copy(portForwards = portForwards - forward) }
        }
    }

    fun stopPortForward(forward: IosPortForward) {
        forwardJobs.remove(forward)?.cancel()
        update { copy(portForwards = portForwards - forward) }
    }

    fun stopAllPortForwards() = forwardJobs.keys.toList().forEach(::stopPortForward)

    // Files

    private fun source(mode: IosFileMode): IosFileSource? {
        val target = targets().singleOrNull() ?: run { log("Select one target"); return null }
        val bundle = selectedApp()
        return when (mode) {
            IosFileMode.SIM_DATA -> target.takeIf { it.isSimulator }?.let { LocalFileSource(simulatorRoot(it.udid)) }
            IosFileMode.SIM_APP -> bundle?.dataContainer?.takeIf { target.isSimulator && it.isNotEmpty() }?.let { LocalFileSource(File(it)) }
            IosFileMode.DEVICE_APP -> bundle?.takeIf { !target.isSimulator }?.let { DeviceContainerSource(terminal, target.udid, it.bundleId) }
            IosFileMode.DEVICE_MEDIA -> target.takeIf { !target.isSimulator }?.let { AfcSource(terminal, it.udid) }
        }
    }

    fun openFiles(mode: IosFileMode, path: String = "") {
        val src = source(mode) ?: return log("${mode.label} is not available for the selected target or app")
        update { copy(files = IosFilesState(mode = mode, path = path, isBusy = true)) }
        scope.launch {
            val result = src.list(path)
            update {
                copy(files = files.copy(isBusy = false, entries = result.getOrDefault(emptyList()), error = result.exceptionOrNull()?.message))
            }
        }
    }

    fun openFolder(name: String) = state().files.let { f -> f.mode?.let { openFiles(it, IosFilePaths.join(f.path, name)) } }

    fun upFolder() = state().files.let { f -> f.mode?.let { openFiles(it, IosFilePaths.parent(f.path)) } }

    fun refreshFiles() = state().files.let { f -> f.mode?.let { openFiles(it, f.path) } }

    private fun withSource(action: suspend (IosFileSource) -> Unit) {
        val mode = state().files.mode ?: return
        val src = source(mode) ?: return
        scope.launch { action(src) }
    }

    fun pullFile(name: String) = withSource { src ->
        val ok = src.pull(IosFilePaths.join(state().files.path, name), pullDir())
        log(if (ok) "Copied $name to ${pullDir().path}" else "Could not copy $name")
    }

    fun pushFile(local: File) = withSource { src ->
        val ok = src.push(local, state().files.path)
        log(if (ok) "Copied ${local.name} to the device" else "Could not copy ${local.name}")
        refreshFiles()
    }

    fun deleteFile(name: String) = withSource { src ->
        if (!src.canDelete) return@withSource log("Deleting is not supported on this source")
        val ok = src.delete(IosFilePaths.join(state().files.path, name))
        if (!ok) log("Could not delete $name")
        refreshFiles()
    }

    val canDeleteFiles get() = state().files.mode.let { it == IosFileMode.SIM_DATA || it == IosFileMode.SIM_APP || it == IosFileMode.DEVICE_MEDIA }
}

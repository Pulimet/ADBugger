package store

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import model.DeviceProfile
import model.ios.IosDeviceInfo
import model.ios.IosDeviceInfoParser
import model.ios.IosState
import model.ios.IosTarget
import model.ios.IosTargetParser
import pref.ProfileStore
import terminal.ios.IdeviceCommands
import terminal.ios.IosTerminal

/** iOS targets: listing, selection and profiles. Everything here is used only in iOS mode. */
interface IosOps : StoreContext {
    val iosTerminal: IosTerminal?
    val iosProfileStore: ProfileStore
    var iosSelectedTargetsPref: List<String>

    private fun updateIos(update: IosState.() -> IosState) = setState { copy(ios = ios.update()) }

    /** Booted simulators and reachable real devices. */
    fun refreshIosTargets() {
        val terminal = iosTerminal ?: return
        if (state.ios.isLoadingTargets) return
        updateIos { copy(isLoadingTargets = true) }
        launch {
            val (sims, devices) = coroutineScope {
                val s = async { terminal.listSimulators() }
                val d = async { terminal.listDevices() }
                s.await() to d.await()
            }
            if (!sims.isSuccess) log("Could not list simulators (is Xcode installed?)")
            val targets = (if (sims.isSuccess) IosTargetParser.parseSimulators(sims.output).filter { it.isBooted } else emptyList()) +
                (if (devices.isSuccess) IosTargetParser.parseDevices(devices.output) else emptyList())
            val known = targets.map { it.udid }.toSet()
            val selected = (state.ios.selected.ifEmpty { iosSelectedTargetsPref }).filter { it in known }
            updateIos { copy(targets = targets, selected = selected, isLoadingTargets = false, profiles = iosProfileStore.loadAll()) }
        }
    }

    fun onIosTargetClick(udid: String?, isSelected: Boolean) {
        val selected = when {
            udid == null -> emptyList()
            isSelected -> (state.ios.selected + udid).distinct()
            else -> state.ios.selected - udid
        }
        updateIos { copy(selected = selected) }
        iosSelectedTargetsPref = selected
    }

    /** The selected targets, or every connected target when nothing is selected. */
    fun resolveIosTargets(): List<IosTarget> {
        val ios = state.ios
        return if (ios.selected.isEmpty()) ios.targets else ios.targets.filter { it.udid in ios.selected }
    }

    val activeIosProfile: DeviceProfile?
        get() = state.ios.profiles.firstOrNull { it.serials.isNotEmpty() && it.serials.toSet() == state.ios.selected.toSet() }

    fun saveIosProfile(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || state.ios.selected.isEmpty()) {
            log("Select at least one target and enter a profile name")
            return false
        }
        if (trimmed.contains(',') || !iosProfileStore.save(DeviceProfile(trimmed, state.ios.selected))) {
            log("Profile name or targets are not valid")
            return false
        }
        updateIos { copy(profiles = iosProfileStore.loadAll()) }
        return true
    }

    fun deleteIosProfile(name: String) {
        iosProfileStore.delete(name)
        updateIos { copy(profiles = iosProfileStore.loadAll()) }
    }

    fun applyIosProfile(name: String) {
        val profile = state.ios.profiles.firstOrNull { it.name == name } ?: return
        val connected = profile.serials.filter { udid -> state.ios.targets.any { it.udid == udid } }
        if (connected.isEmpty()) {
            log("Profile \"$name\": none of its targets is connected")
            return
        }
        updateIos { copy(selected = connected) }
        iosSelectedTargetsPref = connected
        val missing = profile.serials.size - connected.size
        log("Profile \"$name\": ${connected.size} target(s) selected" + if (missing > 0) ", $missing not connected" else "")
    }

    fun switchToNextIosProfile() {
        val next = DeviceProfile.next(state.ios.profiles, activeIosProfile)
        if (next == null) {
            log("No device profiles saved")
            return
        }
        applyIosProfile(next.name)
    }

    /** The target the Devices card and Properties page describe: the first selected one, else the first connected one. */
    val infoIosTarget: IosTarget? get() = resolveIosTargets().firstOrNull()

    fun loadIosInfo(target: IosTarget) {
        val terminal = iosTerminal ?: return
        launch {
            val loaded = if (target.isSimulator) {
                val env = IosDeviceInfoParser.keyValues(terminal.simulatorEnv(target.udid).output)
                    .filter { it.second.isNotEmpty() }
                val home = env.firstOrNull { it.first == "SIMULATOR_HOST_HOME" }?.second ?: System.getProperty("user.home")
                IosDeviceInfo(
                    summary = IosDeviceInfoParser.simulatorSummary(target, home),
                    properties = IosDeviceInfoParser.simulatorSummary(target, home) + env,
                )
            } else {
                val (general, battery, disk, details) = coroutineScope {
                    val g = async { terminal.ideviceInfo(target.udid) }
                    val b = async { terminal.ideviceInfo(target.udid, IdeviceCommands.BATTERY_DOMAIN) }
                    val d = async { terminal.ideviceInfo(target.udid, IdeviceCommands.DISK_DOMAIN) }
                    val c = async { terminal.deviceDetails(target.udid) }
                    listOf(g.await(), b.await(), d.await(), c.await())
                }
                val all = if (general.isSuccess) IosDeviceInfoParser.keyValues(general.output) else emptyList()
                IosDeviceInfo(
                    summary = IosDeviceInfoParser.deviceSummary(
                        target,
                        all.toMap(),
                        if (battery.isSuccess) IosDeviceInfoParser.keyValues(battery.output).toMap() else emptyMap(),
                        if (disk.isSuccess) IosDeviceInfoParser.keyValues(disk.output).toMap() else emptyMap(),
                    ),
                    properties = all.ifEmpty { IosDeviceInfoParser.detailProperties(details.output) },
                    features = IosDeviceInfoParser.capabilities(details.output),
                )
            }
            updateIos { copy(info = info + (target.udid to loaded)) }
        }
    }
}

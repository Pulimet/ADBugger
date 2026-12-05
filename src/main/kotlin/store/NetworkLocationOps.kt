package store

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import model.DefaultRole
import model.DeveloperOption
import model.MockLocation
import model.MockLocations
import terminal.commands.CmdCommands
import terminal.commands.EmulatorCommands
import terminal.commands.SettingsCommands

interface NetworkLocationOps : StoreContext {

    fun setProxy(proxyText: String) {
        launch { terminal.setProxy(proxyText, state.selectedTargetsList) }
    }

    fun removeProxy() {
        launch { terminal.removeProxy(state.selectedTargetsList) }
    }

    fun getProxy() {
        launch { terminal.getProxy(state.selectedTargetsList) }
    }

    fun onAirplaneOn() {
        launch { terminal.onAirplaneOn(state.selectedTargetsList) }
    }

    fun onAirplaneOff() {
        launch { terminal.onAirplaneOff(state.selectedTargetsList) }
    }

    fun onMobileDataOn() {
        launch { terminal.onMobileDataOn(state.selectedTargetsList) }
    }

    fun onMobileDataOff() {
        launch { terminal.onMobileDataOff(state.selectedTargetsList) }
    }

    /** Throttles the emulator network speed or delay with a console command; real devices are skipped. */
    fun setEmulatorNetwork(speed: String? = null, delay: String? = null) {
        launch {
            val emulators = terminal.resolveTargets(state.selectedTargetsList)
                .filter(EmulatorCommands::isEmulatorSerial)
            if (emulators.isEmpty()) {
                log("Network speed and delay only work on a running emulator")
                return@launch
            }
            speed?.let { terminal.runAdbParallel(emulators, EmulatorCommands.getNetworkSpeed(it)) }
            delay?.let { terminal.runAdbParallel(emulators, EmulatorCommands.getNetworkDelay(it)) }
        }
    }

    fun onWifiOn() {
        launch { terminal.onWifiOn(state.selectedTargetsList) }
    }

    fun onWifiOff() {
        launch { terminal.onWifiOff(state.selectedTargetsList) }
    }

    fun setDeveloperOption(option: DeveloperOption, enabled: Boolean) {
        launch { option.commands(enabled).forEach { terminal.runShell(state.selectedTargetsList, it) } }
    }


    fun refreshRoleHolder(role: DefaultRole, onResult: (String) -> Unit) {
        runShellShowing(CmdCommands.getRoleHolders(role.roleId)) { lines ->
            val holders = DefaultRole.parseHolders(lines)
            onResult(if (holders.isEmpty()) "Not available (needs API 29+)" else holders.joinToString(", "))
        }
    }

    fun setDefaultApp(role: DefaultRole, value: String) {
        val target = value.trim()
        if (target.isEmpty()) {
            log("Enter a package name for the default ${role.label} app")
            return
        }
        val command = if (role == DefaultRole.HOME && DefaultRole.isComponent(target)) {
            CmdCommands.setHomeActivity(target)
        } else {
            CmdCommands.addRoleHolder(role.roleId, target)
        }
        runShellShowing(command)
    }

    /** Sets the position on emulators with the console, and on real devices with the mock location broadcast. */
    fun setMockLocation(latText: String, lonText: String, action: String) {
        val lat = MockLocations.parseLat(latText)
        val lon = MockLocations.parseLon(lonText)
        if (lat == null || lon == null) {
            log("Invalid coordinates, latitude must be -90 to 90 and longitude -180 to 180")
            return
        }
        launch {
            val serials = terminal.resolveTargets(state.selectedTargetsList)
            val (emulators, devices) = serials.partition(EmulatorCommands::isEmulatorSerial)
            if (emulators.isNotEmpty()) terminal.runAdbParallel(emulators, SettingsCommands.getEmuGeoFix(lat, lon))
            if (devices.isNotEmpty()) {
                terminal.runShellWithOutput(devices, SettingsCommands.getMockBroadcast(lat, lon, action.trim().ifEmpty { SettingsCommands.DEFAULT_MOCK_ACTION }))
            }
        }
    }

    fun allowMockLocationForSelectedPackage() {
        val pkg = selectedPackageOrNull() ?: run {
            log("Select a package first")
            return
        }
        launch {
            listOf(
                SettingsCommands.getAllowMockLocation(pkg),
                SettingsCommands.getGrantFineLocation(pkg),
                SettingsCommands.getGrantCoarseLocation(pkg),
            ).forEach { terminal.runShellWithOutput(state.selectedTargetsList, it) }
        }
    }

    fun saveMockLocation(name: String, latText: String, lonText: String) {
        val lat = MockLocations.parseLat(latText)
        val lon = MockLocations.parseLon(lonText)
        if (lat == null || lon == null || !mockLocationStore.save(MockLocation(name.trim(), lat, lon))) {
            log("Could not save the spot, give it a name and valid coordinates")
            return
        }
        setState { copy(savedMockLocations = mockLocationStore.loadAll()) }
    }

    fun deleteMockLocation(name: String) {
        mockLocationStore.delete(name)
        setState { copy(savedMockLocations = mockLocationStore.loadAll()) }
    }

}

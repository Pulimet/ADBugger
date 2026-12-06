package store

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import model.MacroStep
import model.Package
import model.TargetInfo
import store.AppStore.Companion.ALL_DEVICES
import store.AppStore.Companion.PACKAGE_NONE
import terminal.commands.PmCommands

interface PackageOps : StoreContext {
    // User Actions
    fun onGetEnvironmentVariables() {
        launch {
            getEnvironmentVariables()
        }
    }

    fun getDevicesList(isLaunchedEffect: Boolean = false) = launch {
        setState {
            copy(
                isDevicesLoading = true,
                targetsList = emptyList(),
                selectedTargetsList = emptyList()
            )
        }
        terminal.devicesInfo()
        delay(200)
        setState { copy(isDevicesLoading = false) }

        addSelectedTargetsIfConnected(isLaunchedEffect)
    }

    fun addSelectedTargetsIfConnected(isLaunchedEffect: Boolean) {
        if (isLaunchedEffect) {
            val newSelectedList = arrayListOf<String>()
            state.targetsList.forEach {
                if (selectedTargetsPref.contains(it.serial)) {
                    newSelectedList.add(it.serial)
                }
            }
            setState { copy(selectedTargetsList = newSelectedList) }
        }
    }


    fun onTargetClick(device: TargetInfo, isSelected: Boolean) {
        if (device.serial == ALL_DEVICES) {
            setState { copy(selectedTargetsList = emptyList()) }
            selectedTargetsPref = emptyList()
            return
        }
        if (isSelected) {
            setState { copy(selectedTargetsList = selectedTargetsList + device.serial) }
        } else {
            setState { copy(selectedTargetsList = selectedTargetsList - device.serial) }
        }
        selectedTargetsPref = state.selectedTargetsList
    }

    fun onGetPackageListClick(selectedOption: String) {
        if (state.selectedTargetsList.isEmpty()) {
            log("Can't get packages. No target selected")
            return
        }
        if (state.selectedTargetsList.size > 1) {
            log("Multiple target selected. Getting packages from: ${state.selectedTargetsList[0]}")
        }
        launch {
            setState {
                copy(
                    isPackagesLoading = true,
                    packageList = emptyList(),
                    selectedPackage = PACKAGE_NONE
                )
            }
            val packagesList = terminal.packages(state.selectedTargetsList[0], selectedOption)
            delay(200)
            setState { copy(isPackagesLoading = false, packageList = packagesList) }
        }
    }


    fun onPackageClick(pckg: Package) {
        setState { copy(selectedPackage = pckg.name) }
        selectedPackagePref = pckg.name
    }

    fun onOpenClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        recordMacroStep(MacroStep.LaunchApp(state.selectedPackage))
        launch { terminal.openPackage(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onApkPath() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.getApkPath(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onCloseClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        recordMacroStep(MacroStep.StopApp(state.selectedPackage))
        launch { terminal.closePackage(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onRestartClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        recordMacroStep(MacroStep.StopApp(state.selectedPackage))
        recordMacroStep(MacroStep.LaunchApp(state.selectedPackage))
        launch {
            terminal.closePackage(state.selectedPackage, state.selectedTargetsList)
            delay(100)
            terminal.openPackage(state.selectedPackage, state.selectedTargetsList)
        }
    }

    fun onClearDataClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        recordMacroCommand(PmCommands.getClearDataCommand(state.selectedPackage))
        launch { terminal.clearData(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onClearAndRestartClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        recordMacroStep(MacroStep.StopApp(state.selectedPackage))
        recordMacroCommand(PmCommands.getClearDataCommand(state.selectedPackage))
        recordMacroStep(MacroStep.LaunchApp(state.selectedPackage))
        launch {
            terminal.closePackage(state.selectedPackage, state.selectedTargetsList)
            terminal.clearData(state.selectedPackage, state.selectedTargetsList)
            delay(100)
            terminal.openPackage(state.selectedPackage, state.selectedTargetsList)
        }
    }

    fun onUninstallClick() {
        if (state.selectedPackage == PACKAGE_NONE) return

        launch { terminal.uninstall(state.selectedPackage, state.selectedTargetsList) }
    }

    fun stopThirdPartyApps() {
        launch {
            val results = terminal.stopThirdPartyApps(
                state.selectedTargetsList,
                favoritePackagesPref,
                stopKeepListPref,
            )
            if (results.isEmpty()) log("No device to stop apps on")
            results.forEach { (serial, count) -> log("Stopped $count apps on $serial") }
        }
    }

    fun killBackgroundProcesses() {
        launch { terminal.killBackgroundProcesses(state.selectedTargetsList) }
    }

    fun toggleStopKeep(packageName: String) {
        stopKeepListPref = if (packageName in stopKeepListPref) stopKeepListPref - packageName else stopKeepListPref + packageName
        setState { copy(stopKeepList = stopKeepListPref) }
    }

    fun onDisablePackageClick(packageName: String = state.selectedPackage) {
        if (packageName == PACKAGE_NONE) return
        launch { terminal.disablePackage(packageName, state.selectedTargetsList) }
    }

    fun onEnablePackageClick(packageName: String = state.selectedPackage) {
        if (packageName == PACKAGE_NONE) return
        launch { terminal.enablePackage(packageName, state.selectedTargetsList) }
    }

    fun onUninstallForUserClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.uninstallPackageForUser(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onRestorePackageClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.restorePackage(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onPlayStoreUpdatesBlocked(blocked: Boolean) {
        if (blocked) onDisablePackageClick(PmCommands.PLAY_STORE_PACKAGE) else onEnablePackageClick(PmCommands.PLAY_STORE_PACKAGE)
    }
}

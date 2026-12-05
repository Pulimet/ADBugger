package store

import java.io.File
import kotlinx.coroutines.launch
import store.AppStore.Companion.PACKAGE_NONE

interface AdbMiscOps : StoreContext {
    fun onAdbReverse(portFrom: Int?, portTo: Int?) {
        if (portFrom != null && portTo != null) {
            launch { terminal.reversePort(portFrom, portTo) }
        }
    }

    fun onAdbForward(portFrom: Int?, portTo: Int?) {
        if (portFrom != null && portTo != null) {
            launch { terminal.forwardPort(portFrom, portTo) }
        }
    }

    fun onAdbReverseList() {
        launch { terminal.reverseList(state.selectedTargetsList) }
    }

    fun onAdbForwardList() {
        launch { terminal.forwardList(state.selectedTargetsList) }
    }

    fun onAdbReverseClear() {
        launch { terminal.reverseListClear(state.selectedTargetsList) }
    }

    fun onAdbForwardClear() {
        launch { terminal.forwardListClear(state.selectedTargetsList) }
    }

    fun onAddPermission(permission: String) {
        launch {
            terminal.addPermission(
                state.selectedTargetsList,
                permission,
                state.selectedPackage
            )
        }
    }

    fun onRemovePermission(permission: String) {
        launch {
            terminal.removePermission(
                state.selectedTargetsList,
                permission,
                state.selectedPackage
            )
        }
    }

    fun onRemoveAllPermissions() {
        launch { terminal.removeAllPermissions(state.selectedTargetsList, state.selectedPackage) }
    }

    fun onGetPermissions() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to get it permissions")
            return
        }
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select a package to get it permissions")
            return
        }
        launch {
            val permissions =
                terminal.getPermissions(state.selectedTargetsList, state.selectedPackage)
            setState { copy(permissions = permissions) }
        }
    }

    fun scaleFontTo(d: Double) {
        launch { terminal.changeFontSize(d, state.selectedTargetsList) }
    }

    fun setDensity(density: Int) {
        launch { terminal.changeDisplayDensity(density, state.selectedTargetsList) }
    }

    fun setSize(size: String) {
        launch { terminal.changeDisplaySize(size, state.selectedTargetsList) }
    }

    fun openFilePicker() {
        setState { copy(isFilePickerShown = true) }
    }

    fun onFilePickerResult(dir: String?, file: String?) {
        setState { copy(isFilePickerShown = false) }
        if (dir.isNullOrEmpty() || file.isNullOrEmpty()) {
            log("File not picked")
            return
        }
        val pathApk = dir + file
        log("File picked: $pathApk")
        launch { terminal.installApk(pathApk, state.selectedTargetsList) }
    }

    fun addPackageNameToFavorites(packageName: String) {
        favoritePackagesPref = favoritePackagesPref + packageName
        setState { copy(favoritePackages = convertToPackageList(favoritePackagesPref)) }
    }

    fun removePackageNamFromFavorites(packageName: String) {
        favoritePackagesPref = favoritePackagesPref - packageName
        setState { copy(favoritePackages = convertToPackageList(favoritePackagesPref)) }
    }
}

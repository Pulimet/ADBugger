package terminal

import terminal.commands.CmdCommands
import terminal.commands.ContentCommands
import terminal.commands.DumpsysCommands
import terminal.commands.EmulatorCommands
import terminal.commands.PmCommands
import terminal.commands.SettingsCommands
import terminal.commands.WmCommands

/** Permissions, display, proxy, connectivity and rotation commands, split out of [Terminal]. */
class DeviceSettingsTerminal(private val launcher: CommandLauncher) {
    suspend fun removeAllPermissions(selectedTarget: List<String>, selectedPackage: String) {
        launcher.runAdbShell(
            selectedTarget,
            PmCommands.getRevokeAllPermissions(selectedPackage)
        )
    }

    suspend fun addPermission(
        selectedTarget: List<String>,
        permission: String,
        selectedPackage: String
    ) {
        launcher.runAdbShell(
            selectedTarget,
            PmCommands.addSpecificPermission(selectedPackage, permission)
        )
    }

    suspend fun removePermission(
        selectedTarget: List<String>,
        permission: String,
        selectedPackage: String
    ) {
        launcher.runAdbShell(
            selectedTarget,
            PmCommands.revokeSpecificPermission(selectedPackage, permission)
        )
    }

    suspend fun getPermissions(selectedTargetsList: List<String>, selectedPackage: String) =
        launcher.runAdbShellCommand(
            selectedTargetsList[0],
            DumpsysCommands.getGrantedPermissions(selectedPackage)
        )

    suspend fun changeFontSize(d: Double, selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, SettingsCommands.getChangeFontSize(d))
    }

    suspend fun changeDisplayDensity(density: Int, selectedTarget: List<String>) {
        val d = if (density == 0) "reset" else "$density"
        launcher.runAdbShell(selectedTarget, WmCommands.getChangeDisplayDensity(d))
    }

    suspend fun changeDisplaySize(size: String, selectedTarget: List<String>) {
        val d = if (size == "0") "reset" else size
        launcher.runAdbShell(selectedTarget, WmCommands.getChangeDisplaySize(d))
    }

    suspend fun setProxy(proxyText: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, EmulatorCommands.getSetProxy(proxyText))
    }

    suspend fun removeProxy(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, EmulatorCommands.getRemoveProxy())
    }

    suspend fun getProxy(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, EmulatorCommands.getFetchProxy(), true)
    }

    suspend fun onAirplaneOn(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, CmdCommands.getAirplaneOn())
    }

    suspend fun onAirplaneOff(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, CmdCommands.getAirplaneOff())
    }

    suspend fun onMobileDataOn(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, CmdCommands.getMobileDataOn())
    }

    suspend fun onMobileDataOff(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, CmdCommands.getMobileDataOff())
    }

    suspend fun onWifiOn(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, CmdCommands.getWifiOn())
    }

    suspend fun onWifiOff(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, CmdCommands.getWifiOff())
    }

    suspend fun onGpsOn(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, SettingsCommands.getGpdOn())
    }

    suspend fun onGpsOff(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, SettingsCommands.getGpsOff())
    }

    suspend fun onRotationAutoTurnOn(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, ContentCommands.getRotationAutoTurnOn())
    }

    suspend fun onRotationAutoTurnOff(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, ContentCommands.getRotationAutoTurnOff())
    }

    suspend fun onRotationLandscape(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, ContentCommands.getRotationLandscape())
    }

    suspend fun onRotationPortrait(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, ContentCommands.getRotationPortrait())
    }

    suspend fun onRotationPortraitUpSideDown(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, ContentCommands.getRotationUpSideDown())
    }

    suspend fun onRotationLandscapeUpSideDow(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, ContentCommands.getRotationLandscape2())
    }
}

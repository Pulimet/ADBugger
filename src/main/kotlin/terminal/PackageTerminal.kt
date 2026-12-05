package terminal

import model.BackgroundApps
import model.Extras
import model.Package
import terminal.commands.AmCommands
import terminal.commands.ApkCommands
import terminal.commands.Commands
import terminal.commands.DumpsysCommands
import terminal.commands.FileCommands
import terminal.commands.PmCommands
import terminal.process.CommandResult
import terminal.process.ProcessCreation

class PackageTerminal(private val launcher: CommandLauncher) {
    // ========>>> launcher.runAdb
    suspend fun uninstall(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdb(selectedTargetsList, ApkCommands.getUninstallCommand(selectedPackage))
    }

    suspend fun installApk(pathApk: String, selectedTarget: List<String>) {
        launcher.runAdb(
            selectedTarget,
            ApkCommands.getAdbInstall(pathApk),
            printResults = true,
            timeoutSeconds = ProcessCreation.INSTALL_TIMEOUT_SECONDS
        )
    }

    // ========>>> launcher.runAdbShell
    suspend fun packages(serial: String, selectedOption: String): List<Package> {
        return launcher.runAdbShellCommand(serial, PmCommands.getPackageList(selectedOption))
            .map {
                val rowList = it.split(":").toMutableList()
                rowList.removeFirst()
                val result = rowList.joinToString(" - ")
                Package(result)
            }
            .filter { it.name.isNotEmpty() }
    }

    suspend fun openPackage(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(
            selectedTargetsList,
            Commands.getLaunchCommand(selectedPackage)
        )
    }

    suspend fun getApkPath(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(
            selectedTargetsList,
            PmCommands.getApkPathCommand(selectedPackage),
            true
        )
    }

    suspend fun closePackage(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, AmCommands.getCloseCommand(selectedPackage))
    }

    suspend fun clearData(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(
            selectedTargetsList,
            PmCommands.getClearDataCommand(selectedPackage)
        )
    }

    /** Force-stops every third-party app that is not in the favorites or keep list. Returns the number stopped per device. */
    suspend fun stopThirdPartyApps(
        selectedTargetsList: List<String>,
        favorites: List<String>,
        keep: List<String>,
    ): Map<String, Int> = launcher.resolveTargets(selectedTargetsList).associateWith { serial ->
        val toStop = BackgroundApps.packagesToStop(packages(serial, "-3").map { it.name }, favorites, keep)
        toStop.forEach { launcher.runAdbShellCommand(serial, AmCommands.getCloseCommand(it)) }
        toStop.size
    }

    suspend fun killBackgroundProcesses(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, AmCommands.getKillAll(), printResults = true)
    }

    suspend fun disablePackage(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, PmCommands.disableUser(selectedPackage), printResults = true)
    }

    suspend fun enablePackage(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, PmCommands.enable(selectedPackage), printResults = true)
    }

    suspend fun uninstallPackageForUser(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, PmCommands.uninstallForUser(selectedPackage), printResults = true)
    }

    suspend fun restorePackage(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, PmCommands.installExisting(selectedPackage), printResults = true)
    }

    /** Reads a text file from an app sandbox. */
    suspend fun readAppFile(serial: String, packageName: String, path: String): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, "run-as $packageName cat ${FileCommands.quote(path)}", FILE_TIMEOUT_SECONDS)

    /** Streams the app's whole data folder into the tar archive [local]. */
    suspend fun backupApp(serial: String, packageName: String, local: String): CommandResult =
        launcher.runWithStatus("adb -s $serial exec-out run-as $packageName tar -cf - . > \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)

    /** Extracts a tar archive made by [backupApp] into the app's data folder. */
    suspend fun restoreApp(serial: String, packageName: String, local: String): CommandResult =
        launcher.runWithStatus("adb -s $serial shell \"run-as $packageName tar -xf -\" < \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)

    suspend fun testLaunch(
        selectedTargetsList: List<String>,
        selectedActivity: String,
        extrasList: List<Extras> = emptyList()
    ) {
        launcher.runAdbShell(
            selectedTargetsList,
            AmCommands.getOpenPackageCommand(selectedActivity, extrasList)
        )
    }

    suspend fun getPackageActivities(selectedTargetsList: List<String>, selectedPackage: String) {
        launcher.runAdbShell(
            selectedTargetsList,
            DumpsysCommands.getPackageActivities(selectedPackage),
            printResults = true,
        )
    }

    /** Runs a full `am start`, `am broadcast` or `am startservice` command built by IntentSpec. */
    suspend fun sendIntent(selectedTargetsList: List<String>, command: String) {
        launcher.runAdbShell(selectedTargetsList, command, printResults = true)
    }

    suspend fun openDeepLink(selectedTargetsList: List<String>, url: String, packageName: String) {
        launcher.runAdbShell(selectedTargetsList, AmCommands.getOpenDeepLink(url, packageName))
    }

    private companion object {
        const val FILE_TIMEOUT_SECONDS = 30L
    }
}

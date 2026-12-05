package terminal

import model.RunEmulatorParams
import pref.preference
import terminal.commands.EmulatorCommands
import terminal.process.ProcessCreation

/** Emulator and AVD commands, split out of [Terminal]. */
class EmulatorTerminal(private val launcher: CommandLauncher) {
    private var emulatorPath: String by preference(
        "emulatorPath",
        DefaultPath.getEmulatorDefaultPath()
    )

    suspend fun emulators() =
        launcher.run(EmulatorCommands.getEmulatorList(), emulatorPath)
            .filter { !it.contains("crashdata", ignoreCase = true) }

    suspend fun launchEmulator(emulatorName: String, params: RunEmulatorParams) {
        launcher.runDetached(EmulatorCommands.getLaunchEmulator(emulatorName, params), emulatorPath)
    }

    suspend fun wipeAndLaunchEmulator(emulatorName: String) {
        launcher.runDetached(EmulatorCommands.getWipeDataEmulatorByName(emulatorName), emulatorPath)
    }

    fun systemImages() = DefaultPath.getInstalledSystemImages(emulatorPath)

    suspend fun installSystemImage(image: String, onLine: (String) -> Unit): Int =
        launcher.stream(
            EmulatorCommands.getInstallSystemImage(DefaultPath.getAvdManagerPath(emulatorPath), image),
            null,
            onLine
        )

    suspend fun avdDevices() =
        launcher.run(
            EmulatorCommands.getListDevices(),
            DefaultPath.getAvdManagerPath(emulatorPath),
            timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS
        ).map { it.trim() }.filter { it.isNotEmpty() && !it.contains(' ') }

    suspend fun createAvd(name: String, image: String, device: String) =
        launcher.run(
            EmulatorCommands.getCreateAvd(DefaultPath.getAvdManagerPath(emulatorPath), name, image, device),
            path = "",
            printResults = true,
            timeoutSeconds = ProcessCreation.INSTALL_TIMEOUT_SECONDS
        )

    suspend fun deleteAvd(name: String) =
        launcher.run(
            EmulatorCommands.getDeleteAvd(name),
            DefaultPath.getAvdManagerPath(emulatorPath),
            printResults = true,
            timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS
        )

    suspend fun checkEmulators() = launcher.run(
        "emulator -version | grep \"Android emulator version\"",
        path = emulatorPath,
        printResults = true
    )
}

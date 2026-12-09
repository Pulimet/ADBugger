package terminal.ios

import terminal.CommandLauncher
import terminal.process.CommandResult
import utils.PlatformX

/** Runs iOS tooling (simctl, devicectl and friends) on the host through the shared [CommandLauncher]. */
class IosTerminal(
    private val launcher: CommandLauncher,
    private val isMac: Boolean = PlatformX.isMac,
) {
    /** True when the Xcode command line tools respond. Always false off macOS. */
    suspend fun xcrunAvailable(): Boolean =
        isMac && launcher.runWithStatus(SimctlCommands.XCRUN_VERSION, TOOL_TIMEOUT_SECONDS).isSuccess

    suspend fun listSimulators(): CommandResult =
        launcher.runWithStatus(SimctlCommands.listDevices(), LIST_TIMEOUT_SECONDS)

    suspend fun listDevices(): CommandResult =
        launcher.runWithStatus(DevicectlCommands.listDevices(), LIST_TIMEOUT_SECONDS)

    private companion object {
        const val TOOL_TIMEOUT_SECONDS = 10L
        const val LIST_TIMEOUT_SECONDS = 30L
    }
}

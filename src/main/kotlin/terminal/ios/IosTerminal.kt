package terminal.ios

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import model.ios.IosTool
import model.ios.IosToolDetector
import model.ios.IosToolStatus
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

    /** Runs one prepared command, for example from [SimctlCommands]. */
    suspend fun run(command: String, timeoutSeconds: Long): CommandResult = launcher.runWithStatus(command, timeoutSeconds)

    /** Runs a long-lived command, forwarding its output lines until it exits. Returns the exit code. */
    suspend fun stream(command: String, onLine: (String) -> Unit): Int = launcher.stream(command, null, onLine)

    suspend fun listCatalog(): CommandResult = launcher.runWithStatus(SimctlCommands.LIST_CATALOG, LIST_TIMEOUT_SECONDS)

    /** Downloads the iOS simulator runtime, forwarding the progress lines. Returns the exit code. */
    suspend fun downloadRuntime(onLine: (String) -> Unit): Int = launcher.stream(SimctlCommands.DOWNLOAD_RUNTIME, null, onLine)

    suspend fun deviceDetails(udid: String): CommandResult =
        launcher.runWithStatus(DevicectlCommands.deviceDetails(udid), LIST_TIMEOUT_SECONDS)

    suspend fun simulatorEnv(udid: String): CommandResult =
        launcher.runWithStatus(SimctlCommands.getenvAll(udid), TOOL_TIMEOUT_SECONDS)

    suspend fun ideviceInfo(udid: String, domain: String? = null): CommandResult =
        launcher.runWithStatus(IdeviceCommands.info(udid, domain), TOOL_TIMEOUT_SECONDS)

    suspend fun detectTool(tool: IosTool): IosToolStatus {
        val result = launcher.runWithStatus(IosToolDetector.command(tool), TOOL_TIMEOUT_SECONDS)
        return IosToolDetector.parse(tool, result.exitCode, result.output)
    }

    suspend fun detectTools(): List<IosToolStatus> =
        coroutineScope { IosTool.entries.map { async { detectTool(it) } }.awaitAll() }

    companion object {
        const val TOOL_TIMEOUT_SECONDS = 10L
        const val LIST_TIMEOUT_SECONDS = 30L
        const val ACTION_TIMEOUT_SECONDS = 120L
    }
}

package terminal

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import terminal.process.CommandResult
import terminal.process.ProcessCreation
import terminal.process.ShellSession
import utils.PlatformX

class ShellTerminal(private val launcher: CommandLauncher, private val log: (String) -> Unit) {
    suspend fun runShell(selectedTarget: List<String>, command: String) {
        launcher.runAdbShell(selectedTarget, command)
    }

    /** Runs an adb shell command on every serial at the same time and returns each device's result. */
    suspend fun runShellParallel(serials: List<String>, command: String): Map<String, CommandResult> =
        runShellPerDevice(serials.associateWith { command })

    /** Runs each serial's own adb shell command, all at the same time, and returns each device's result. */
    suspend fun runShellPerDevice(commands: Map<String, String>): Map<String, CommandResult> =
        coroutineScope {
            commands.map { (serial, command) ->
                async { serial to launcher.runAdbShellCommandWithStatus(serial, command) }
            }.awaitAll().toMap()
        }

    /** Runs each serial's own device shell script at the same time; the scripts are quoted for the host shell. */
    suspend fun runScriptPerDevice(scripts: Map<String, String>, timeoutSeconds: Long): Map<String, CommandResult> =
        coroutineScope {
            scripts.map { (serial, script) ->
                async { serial to launcher.runAdbShellScriptWithStatus(serial, script, timeoutSeconds) }
            }.awaitAll().toMap()
        }

    /** Runs `adb -s <serial> <args>` (install, push, reverse...) on every serial at the same time. */
    suspend fun runAdbParallel(serials: List<String>, args: String): Map<String, CommandResult> =
        coroutineScope {
            serials.map { serial ->
                async {
                    serial to launcher.runAdbCommandWithStatus(serial, args, ProcessCreation.INSTALL_TIMEOUT_SECONDS)
                }
            }.awaitAll().toMap()
        }

    /** Runs a command on the computer and returns its result. */
    suspend fun runLocalWithStatus(command: String): CommandResult =
        launcher.runWithStatus(command, ProcessCreation.INSTALL_TIMEOUT_SECONDS)

    suspend fun runLocal(command: String): List<String> =
        launcher.run(command, path = "", timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS)
            .also { logResults(log, it) }

    /** Runs an adb shell command and returns its output, grouped by device when more than one runs it. */
    suspend fun runShellWithOutput(selectedTarget: List<String>, command: String): List<String> {
        val serials = selectedTarget.ifEmpty { launcher.devicesInfo().map { it.serial } }
        if (serials.isEmpty()) return listOf("No device connected")
        return serials.flatMap { serial ->
            val lines = launcher.runAdbShellCommand(serial, command).also { logResults(log, it) }
            if (serials.size == 1) lines else listOf("[$serial]") + lines
        }
    }

    private var shellSession: ShellSession? = null

    val usesPersistentShell get() = !PlatformX.isWindows

    /** Directory the persistent shell is currently in, null when there is no session. */
    val shellDir: String? get() = shellSession?.currentDir

    /** Runs a command in one long lived shell, so cd, exports, aliases and functions carry over. */
    suspend fun runShellStreaming(
        command: String,
        workDir: String?,
        loadZsh: Boolean,
        onLine: (String) -> Unit,
    ): Int {
        if (!usesPersistentShell) return launcher.stream(command, workDir, onLine)
        val session = shellSession?.takeIf { it.isAlive && it.loadsProfile == loadZsh }
            ?: withContext(Dispatchers.IO) { ShellSession(workDir ?: System.getProperty("user.home"), loadZsh) }.also {
                shellSession?.close()
                shellSession = it
            }
        return session.run(command, onLine)
    }

    fun closeShell() {
        shellSession?.close()
        shellSession = null
    }

    /** Streams an adb shell command from each serial in turn, returning the first non-zero exit code. */
    suspend fun runDeviceShellStreaming(serials: List<String>, command: String, onLine: (String) -> Unit): Int {
        var result = 0
        serials.forEach { serial ->
            if (serials.size > 1) onLine("[$serial]")
            val code = launcher.streamAdbShell(serial, command, onLine)
            if (result == 0) result = code
        }
        return result
    }

    suspend fun openInTerminal(command: String) {
        val os = System.getProperty("os.name").lowercase()
        val escaped = command.replace("\\", "\\\\").replace("\"", "\\\"")
        val launch = when {
            PlatformX.isWindows -> "start cmd /k \"$command\""
            os.contains("mac") ->
                "osascript -e 'tell application \"Terminal\" to activate' -e " +
                    utils.ShellQuote.single("tell application \"Terminal\" to do script \"$escaped\"")
            else -> "x-terminal-emulator -e sh -c " + utils.ShellQuote.single("$command; exec \$SHELL")
        }
        launcher.runDetached(launch, path = "")
    }
}

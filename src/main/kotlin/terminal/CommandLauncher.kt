package terminal

import model.TargetInfo
import pref.preference
import terminal.commands.Commands
import terminal.process.Cmd
import terminal.process.CommandResult
import terminal.process.ProcessCreation
import utils.PlatformX
import utils.ShellQuote

private val logger = System.getLogger("CommandLauncher")

class CommandLauncher(private val cmd: Cmd) {
    private var adbPath: String by preference("adbPath", DefaultPath.getPlatformToolsDefaultPath())

    private var log: (String) -> Unit = { logger.log(System.Logger.Level.INFO, it) }
    private var updateTargets: (List<TargetInfo>) -> Unit = {}

    fun setupCallBacks(logger: (String) -> Unit, updateTargetsList: (List<TargetInfo>) -> Unit) {
        log = logger
        updateTargets = updateTargetsList
    }

    suspend fun devicesInfo() =
        run(Commands.getDeviceList()).mapNotNull {
            // Skips headers, daemon messages and blank lines. Network serials look like 192.168.1.5:5555
            val serialAndType = it.trim().split("\\s+".toRegex())
            if (serialAndType.size >= 2 && ShellQuote.isSafeSerial(serialAndType[0]) && !it.startsWith("*") && !it.startsWith("List of devices")) {
                TargetInfo(serialAndType[0], serialAndType[1])
            } else {
                null
            }
        }.also { updateTargets(it) }


    // - Launch nonAdb commands
    suspend fun run(
        command: String,
        path: String = adbPath,
        printResults: Boolean = false,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS
    ): List<String> {
        return cmd.execute(command, log, path, timeoutSeconds).also { printResults(printResults, it) }
    }

    suspend fun stream(command: String, workDir: String?, onLine: (String) -> Unit) =
        cmd.stream(command, workDir, onLine)

    suspend fun streamAdbShell(serial: String, command: String, onLine: (String) -> Unit): Int {
        if (rejectSerial(serial)) return -1
        return cmd.stream(cmd.joinPath(adbPath, "adb -s $serial shell ${quoteForHost(command)}"), null, onLine)
    }

    private fun rejectSerial(serial: String): Boolean {
        val bad = !ShellQuote.isSafeSerial(serial)
        if (bad) log("Refusing to run a command for an invalid device serial")
        return bad
    }

    // Keeps pipes, && and quotes in the command for the device shell instead of the host shell
    private fun quoteForHost(command: String) =
        if (PlatformX.isWindows) ShellQuote.windows(command) else ShellQuote.single(command)

    suspend fun runDetached(command: String, path: String = adbPath) = cmd.launchDetached(command, log, path)

    // - Launch regular adb  commands
    suspend fun runAdb(
        selectedTargetsList: List<String>,
        command: String,
        path: String = adbPath,
        printResults: Boolean = false,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS
    ) {
        if (selectedTargetsList.isEmpty()) {
            runAdbOnAllDevices(command, path, printResults, timeoutSeconds)
        } else {
            selectedTargetsList.forEach {
                runAdbCommand(it, command, path, printResults, timeoutSeconds)
            }
        }
    }

    private suspend fun runAdbOnAllDevices(
        command: String,
        path: String = adbPath,
        printResults: Boolean = false,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS
    ) {
        devicesInfo().forEach {
            runAdbCommand(it.serial, command, path, printResults, timeoutSeconds)
        }
    }

    suspend fun runAdbCommand(
        serial: String,
        command: String,
        path: String = adbPath,
        printResults: Boolean = false,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS
    ): List<String> {
        if (rejectSerial(serial)) return emptyList()
        val commandToExecute = "adb -s $serial $command"
        // Long running commands log through Cmd so timeouts and partial output are visible
        val verbose = timeoutSeconds != ProcessCreation.DEFAULT_TIMEOUT_SECONDS
        if (!verbose) log(commandToExecute)
        return cmd.execute(commandToExecute, if (verbose) log else null, path, timeoutSeconds).also { printResults(printResults, it) }
    }

    // - Launch adb shell commands
    suspend fun runAdbShell(
        selectedTargetsList: List<String>,
        command: String,
        printResults: Boolean = false
    ) {
        if (selectedTargetsList.isEmpty()) {
            runAdbShellOnAllDevices(command, printResults)
        } else {
            selectedTargetsList.forEach {
                runAdbShellCommand(it, command, printResults)
            }
        }
    }

    private suspend fun runAdbShellOnAllDevices(command: String, printResults: Boolean = false) {
        devicesInfo().forEach {
            runAdbShellCommand(it.serial, command, printResults)
        }
    }

    suspend fun runAdbShellCommand(
        serial: String,
        command: String,
        printResults: Boolean = false
    ): List<String> {
        if (rejectSerial(serial)) return emptyList()
        val commandToExecute = "adb -s $serial shell $command"
        log(commandToExecute)
        return cmd.execute(commandToExecute, null, adbPath).also { printResults(printResults, it) }
    }

    /** Like [runAdbShellCommand] but keeps the exit code and error output, so failures can be detected. */
    suspend fun runAdbShellCommandWithStatus(
        serial: String,
        command: String,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS,
    ): CommandResult = runAdbCommandWithStatus(serial, "shell $command", timeoutSeconds)

    /** Runs a device shell script (pipes, quotes, loops) with [runAdbShellCommandWithStatus]. */
    suspend fun runAdbShellScriptWithStatus(serial: String, script: String, timeoutSeconds: Long): CommandResult =
        runAdbShellCommandWithStatus(serial, quoteForHost(script), timeoutSeconds)

    /** Runs `adb -s <serial> <command>` and keeps the exit code and error output. */
    suspend fun runAdbCommandWithStatus(
        serial: String,
        command: String,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS,
    ): CommandResult {
        if (rejectSerial(serial)) return CommandResult(-1, emptyList(), listOf("Invalid device serial"))
        val commandToExecute = "adb -s $serial $command"
        log(commandToExecute)
        return cmd.executeWithStatus(commandToExecute, adbPath, timeoutSeconds)
    }

    /** Runs a command on the computer (not through adb) and keeps the exit code and error output. */
    suspend fun runWithStatus(command: String, timeoutSeconds: Long): CommandResult {
        log(command)
        return cmd.executeWithStatus(command, "", timeoutSeconds)
    }

    private fun printResults(printResults: Boolean, resultsList: List<String>) {
        if (resultsList.isEmpty()
            || (resultsList.size == 1 && resultsList[0].trim().isEmpty())
        ) {
            return
        }
        if (printResults) {
            resultsList.forEach { line ->
                line.trim().let {
                    if (it.isNotEmpty()) {
                        log(">>> ${it.trim()}")
                    }
                }
            }
        }
    }

    suspend fun executeAndGetData(
        command: String,
        log: (String) -> Unit,
        commandRunCallBack: (String) -> Unit,
        path: String = adbPath
    ) {
        cmd.executeAndGetData(command, path, log, commandRunCallBack)
    }

    suspend fun getEnvironmentVariables() = cmd.getEnvironmentVariables()
}

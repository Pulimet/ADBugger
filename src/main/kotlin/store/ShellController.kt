package store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import model.Platform
import model.ios.IosTarget
import terminal.Terminal
import terminal.ios.IosTerminal
import terminal.ios.SimctlCommands
import java.io.File

/** The on-device and local shell page, split out of [AppStore]. */
class ShellController(
    private val terminal: Terminal,
    private val scope: CoroutineScope,
    private val state: () -> AppStore.AppState,
    private val update: (AppStore.AppState.() -> AppStore.AppState) -> Unit,
    private val setLoadZshPref: (Boolean) -> Unit,
    private val iosTerminal: IosTerminal? = null,
    private val iosTargets: () -> List<IosTarget> = { emptyList() },
) {
    private var shellJob: Job? = null

    fun appendShellLines(lines: List<String>, onDevice: Boolean = state().isShellOnDevice) {
        update {
            if (onDevice) copy(deviceShellOutput = (deviceShellOutput + lines).takeLast(AppStore.MAX_SHELL_LINES))
            else copy(computerShellOutput = (computerShellOutput + lines).takeLast(AppStore.MAX_SHELL_LINES))
        }
    }

    fun clearShellOutput() {
        update { if (isShellOnDevice) copy(deviceShellOutput = listOf()) else copy(computerShellOutput = listOf()) }
    }

    fun runShellCommand(input: String) {
        val command = input.trim()
        if (command.isEmpty() || state().isShellRunning) return
        update {
            if (isShellOnDevice) copy(deviceShellHistory = (deviceShellHistory - command + command).takeLast(AppStore.MAX_SHELL_HISTORY))
            else copy(computerShellHistory = (computerShellHistory - command + command).takeLast(AppStore.MAX_SHELL_HISTORY))
        }
        if (command == "clear") {
            clearShellOutput()
            return
        }
        appendShellLines(listOf("$ $command"))

        val onDevice = state().isShellOnDevice
        if (onDevice && state().platform == Platform.IOS) {
            runIosShell(command)
            return
        }
        val serials = state().selectedTargetsList
        if (onDevice && serials.isEmpty()) {
            appendShellLines(listOf("Error: select a target first (Devices page)"))
            return
        }
        val isCd = command == "cd" || command.startsWith("cd ")
        if (!onDevice && isCd && !terminal.usesPersistentShell) {
            changeShellDir(command.removePrefix("cd").trim())
            return
        }

        update { copy(isShellRunning = true) }
        shellJob = scope.launch {
            try {
                val onLine = { line: String -> appendShellLines(listOf(line), onDevice) }
                val exitCode = if (onDevice && isCd) {
                    val arg = command.removePrefix("cd").trim().ifEmpty { "/sdcard" }
                    val lines = mutableListOf<String>()
                    val code = terminal.runDeviceShellStreaming(
                        serials.take(1),
                        "cd '${state().shellDeviceDir}' && cd $arg && pwd",
                    ) { lines.add(it) }
                    if (code == 0 && lines.isNotEmpty()) {
                        update { copy(shellDeviceDir = lines.last().trim()) }
                    } else {
                        lines.forEach(onLine)
                    }
                    code
                } else if (onDevice) {
                    terminal.runDeviceShellStreaming(serials, "cd '${state().shellDeviceDir}' && $command", onLine)
                } else {
                    terminal.runShellStreaming(command, state().shellWorkDir, state().isShellLoadingZsh, onLine)
                        .also { terminal.shellDir?.let { dir -> update { copy(shellWorkDir = dir) } } }
                }
                if (exitCode != 0) appendShellLines(listOf("[exit code $exitCode]"), onDevice)
            } catch (e: CancellationException) {
                appendShellLines(listOf("[stopped]"), onDevice)
                throw e
            } catch (e: Exception) {
                appendShellLines(listOf("Error: ${e.message}"), onDevice)
            } finally {
                update { copy(isShellRunning = false) }
            }
        }
    }

    /** Runs [command] inside every selected simulator (simctl spawn). A real device has no shell. */
    private fun runIosShell(command: String) {
        val terminal = iosTerminal
        val targets = iosTargets()
        if (terminal == null || targets.isEmpty()) {
            appendShellLines(listOf("Error: select a target first (Devices page)"))
            return
        }
        update { copy(isShellRunning = true) }
        shellJob = scope.launch {
            try {
                targets.forEach { target ->
                    val prefix = if (targets.size > 1) "${target.name}: " else ""
                    if (!target.isSimulator) {
                        appendShellLines(listOf("${prefix}A real device has no shell, run the command on a simulator"), true)
                        return@forEach
                    }
                    val code = terminal.stream(SimctlCommands.spawn(target.udid, command)) { appendShellLines(listOf(prefix + it), true) }
                    if (code != 0) appendShellLines(listOf("$prefix[exit code $code]"), true)
                }
            } catch (e: CancellationException) {
                appendShellLines(listOf("[stopped]"), true)
                throw e
            } catch (e: Exception) {
                appendShellLines(listOf("Error: ${e.message}"), true)
            } finally {
                update { copy(isShellRunning = false) }
            }
        }
    }

    fun setShellLoadingZsh(enabled: Boolean) {
        setLoadZshPref(enabled)
        update { copy(isShellLoadingZsh = enabled) }
    }

    fun setShellOnDevice(onDevice: Boolean) {
        if (state().isShellRunning) return
        update { copy(isShellOnDevice = onDevice) }
    }

    fun stopShellCommand() {
        shellJob?.cancel()
    }

    private fun changeShellDir(arg: String) {
        val home = System.getProperty("user.home")
        val raw = arg.trim('"', '\'')
        val target = when {
            raw.isEmpty() || raw == "~" -> File(home)
            raw.startsWith("~/") -> File(home, raw.removePrefix("~/"))
            File(raw).isAbsolute -> File(raw)
            else -> File(state().shellWorkDir, raw)
        }.let { runCatching { it.canonicalFile }.getOrDefault(it) }
        if (target.isDirectory) {
            update { copy(shellWorkDir = target.path) }
        } else {
            appendShellLines(listOf("cd: no such directory: $raw"))
        }
    }
}

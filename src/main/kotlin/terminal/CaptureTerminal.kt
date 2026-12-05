package terminal

import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import model.Gallery
import model.ScreenSize
import model.TouchDevice
import pref.preference
import terminal.commands.Commands
import terminal.commands.ScrcpyCommands
import terminal.commands.WmCommands
import terminal.process.CommandResult
import terminal.process.ProcessCreation
import utils.PlatformX

class CaptureTerminal(private val launcher: CommandLauncher) {
    // Empty means scrcpy is found on the PATH
    private var scrcpyPath: String by preference("scrcpyPath", "")

    /** Saves a screenshot of each target to the gallery folder ([Gallery.SHELL_DIR]). */
    suspend fun takeSnapshot(selectedTargetsList: List<String>, stamp: Long = System.currentTimeMillis()) {
        val list = selectedTargetsList.ifEmpty { launcher.devicesInfo().map { it.serial } }
        utils.SafeFiles.privateDir(Gallery.dir())
        list.forEach {
            val remote = Gallery.fileName(it, stamp)
            launcher.runAdbShellCommand(it, "screencap -p /sdcard/$remote")
            launcher.runAdbCommand(it, "pull /sdcard/$remote ${Gallery.SHELL_DIR}/$remote")
            launcher.runAdbShellCommand(it, "rm /sdcard/$remote")
        }
    }

    /** Grabs one screenshot of [serial] into a temp file so a UI can show where taps will land. */
    suspend fun capturePreview(serial: String): java.io.File? {
        val remote = "adbugger_preview_${java.util.UUID.randomUUID().toString().take(8)}.png"
        val local = java.io.File.createTempFile("adbugger_preview", ".png")
        try {
            launcher.runAdbShellCommand(serial, "screencap -p /sdcard/$remote")
            launcher.runAdbCommand(serial, "pull /sdcard/$remote ${utils.ShellQuote.host(local.absolutePath)}")
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) { launcher.runAdbShellCommand(serial, "rm /sdcard/$remote") }
        }
        return local.takeIf { it.length() > 0 } ?: run { local.delete(); null }
    }

    // Blocks until screenrecord exits (stopRecording or the 180s Android limit), then pulls the file to the Desktop
    suspend fun startRecording(selectedTargetsList: List<String>) {
        val list = selectedTargetsList.ifEmpty { launcher.devicesInfo().map { it.serial } }
        val stamp = System.currentTimeMillis()
        coroutineScope {
            list.forEach {
                launch {
                    val target = it.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(15)
                    val filename = "rec_${target}_$stamp.mp4"
                    launcher.runAdbCommand(
                        it,
                        "shell screenrecord /sdcard/$filename",
                        timeoutSeconds = RECORDING_TIMEOUT_SECONDS
                    )
                    launcher.runAdbCommand(it, Commands.getAdbPull(filename))
                    launcher.runAdbShellCommand(it, "rm /sdcard/$filename")
                }
            }
        }
    }

    suspend fun stopRecording(selectedTargetsList: List<String>) {
        val list = selectedTargetsList.ifEmpty { launcher.devicesInfo().map { it.serial } }
        list.forEach { launcher.runAdbShellCommand(it, "pkill -2 screenrecord") }
    }

    // scrcpy can be installed with "brew install scrcpy"
    suspend fun checkScrcpy() = launcher.run("scrcpy --version", path = scrcpyPath, printResults = true)

    /** The scrcpy binary the PATH resolves to, or an empty string when it can't be located. */
    suspend fun locateScrcpy(): String {
        val lookup = if (PlatformX.isWindows) "where scrcpy" else "command -v scrcpy"
        return launcher.run(lookup, path = scrcpyPath).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    /** Opens a scrcpy window for every serial. Windows stay open until closed by the user. */
    suspend fun mirrorScreens(serials: List<String>) {
        serials.forEach { launcher.runDetached(ScrcpyCommands.mirror(it), scrcpyPath) }
    }

    /** Saves a screenshot of each serial to the Desktop, in parallel; [fileName] names the file per serial. */
    suspend fun screenshots(serials: List<String>, fileName: (String) -> String): Map<String, CommandResult> =
        coroutineScope {
            serials.map { serial ->
                async {
                    val file = fileName(serial)
                    val capture = launcher.runAdbShellCommandWithStatus(serial, "screencap -p /sdcard/$file")
                    val result = if (capture.isSuccess) {
                        launcher.runAdbCommandWithStatus(serial, Commands.getAdbPull(file), ProcessCreation.NETWORK_TIMEOUT_SECONDS)
                    } else {
                        capture
                    }
                    launcher.runAdbShellCommand(serial, "rm /sdcard/$file")
                    serial to result
                }
            }.awaitAll().toMap()
        }

    /** The touchscreen of [serial] from `getevent -lp`, or null when none reports multi-touch positions. */
    suspend fun touchDevice(serial: String): TouchDevice? =
        TouchDevice.parse(launcher.runAdbShellCommand(serial, TouchDevice.LIST_COMMAND))

    /** Streams raw touch events from [device] on [serial] until the calling coroutine is cancelled. */
    suspend fun streamTouches(serial: String, device: TouchDevice, onLine: (String) -> Unit) {
        launcher.streamAdbShell(serial, device.streamCommand(), onLine)
    }

    /** Reads each device's screen size with `wm size`, in parallel; null when it cannot be read. */
    suspend fun screenSizes(serials: List<String>): Map<String, ScreenSize?> =
        coroutineScope {
            serials.map { serial ->
                async { serial to ScreenSize.parse(launcher.runAdbShellCommand(serial, WmCommands.getSize())) }
            }.awaitAll().toMap()
        }
}

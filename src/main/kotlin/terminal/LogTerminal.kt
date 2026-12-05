package terminal

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import model.BugReport
import terminal.commands.Commands
import terminal.commands.LogcatCommands
import terminal.process.CommandResult
import terminal.process.ProcessCreation

class LogTerminal(private val launcher: CommandLauncher, private val log: (String) -> Unit) {
    suspend fun logcat(
        selectedTarget: String,
        buffer: String,
        format: String,
        priorityLevel: String,
        tag: String,
        logcatCallback: (String) -> Unit
    ) {
        val command =
            LogcatCommands.getLogCatCommand(selectedTarget, buffer, format, priorityLevel, tag)
        launcher.executeAndGetData(command, log, logcatCallback)
    }

    suspend fun listenForActivities(selectedTarget: String, logcatCallback: (String) -> Unit) {
        val command = LogcatCommands.getListenForActivities(selectedTarget)
        // Set path to "", with path command with pipe doesn't work
        launcher.executeAndGetData(command, log, logcatCallback, "")
    }

    suspend fun clearLogcat(selectedTarget: String) {
        launcher.runAdbCommand(selectedTarget, "logcat -c")
    }

    suspend fun saveLogcatToDesktop(selectedTarget: String, dir: File = utils.ExportDir.resolve()): File? {
        val result = launcher.runAdbCommandWithStatus(selectedTarget, "logcat -d")
        if (!result.isSuccess) return null
        val file = utils.ExportDir.uniqueFile(dir, "logs_${BugReport.safeName(selectedTarget)}.txt")
        return withContext(Dispatchers.IO) { file.apply { writeText(result.output.joinToString("\n")) } }
    }

    suspend fun saveBugReport(selectedTarget: String) {
        val file = utils.ExportDir.uniqueFile(utils.ExportDir.resolve(), "bugreport_${BugReport.safeName(selectedTarget)}.zip")
        launcher.runAdbCommand(selectedTarget, "bugreport ${utils.ShellQuote.host(file.absolutePath)}")
    }

    /** Collects a screenshot, logcat, properties, app version and an optional recording, and zips them to the Desktop. */
    suspend fun createBugReport(
        serial: String,
        packageName: String?,
        includeRecording: Boolean,
        desktop: File = utils.ExportDir.resolve(),
    ): CommandResult {
        val stamp = System.currentTimeMillis()
        val entries = linkedMapOf<String, ByteArray>()
        val files = linkedMapOf<String, File>()
        val temp = File.createTempFile("bugreport", "").apply { delete(); mkdirs() }
        try {
            val shot = "bug_${BugReport.safeName(serial)}_$stamp.png"
            if (launcher.runAdbShellCommandWithStatus(serial, "screencap -p /sdcard/$shot").isSuccess) {
                val pulled = launcher.runAdbCommandWithStatus(
                    serial, "pull /sdcard/$shot ${temp.absolutePath}/$shot", ProcessCreation.NETWORK_TIMEOUT_SECONDS
                )
                val local = File(temp, shot)
                if (pulled.isSuccess && local.exists()) files["screenshot.png"] = local
                launcher.runAdbShellCommand(serial, "rm /sdcard/$shot")
            }
            if (includeRecording) {
                val rec = "bug_${BugReport.safeName(serial)}_$stamp.mp4"
                launcher.runAdbCommandWithStatus(
                    serial, "shell screenrecord --time-limit ${BugReport.RECORD_SECONDS} /sdcard/$rec",
                    RECORDING_TIMEOUT_SECONDS
                )
                launcher.runAdbCommandWithStatus(
                    serial, "pull /sdcard/$rec ${temp.absolutePath}/$rec", ProcessCreation.NETWORK_TIMEOUT_SECONDS
                )
                val local = File(temp, rec)
                if (local.exists()) files["recording.mp4"] = local
                launcher.runAdbShellCommand(serial, "rm /sdcard/$rec")
            }
            val logcat = launcher.runAdbCommandWithStatus(serial, "logcat -d -t ${BugReport.LOG_LINES}")
            entries["logcat.txt"] = BugReport.text(BugReport.lastLines(logcat.output))
            entries["getprop.txt"] = BugReport.text(launcher.runAdbShellCommand(serial, Commands.getDeviceProps()))
            if (packageName != null) {
                val dump = launcher.runAdbShellCommand(serial, "dumpsys package $packageName")
                entries["app_version.txt"] = BugReport.text(listOf(packageName) + BugReport.versionInfo(dump))
            }
            desktop.mkdirs()
            val zip = File(desktop, BugReport.fileName(serial, stamp))
            BugReport.write(zip, entries, files)
            return CommandResult(0, listOf(zip.absolutePath))
        } catch (e: Exception) {
            return CommandResult(-1, emptyList(), listOf(e.message ?: e.toString()))
        } finally {
            temp.deleteRecursively()
        }
    }
}

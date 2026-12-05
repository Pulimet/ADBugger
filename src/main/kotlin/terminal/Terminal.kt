package terminal

import model.BugReport
import model.Extras
import model.Gallery
import model.BackgroundApps
import model.Package
import model.RunEmulatorParams
import model.ScreenSize
import model.TouchDevice
import model.TargetInfo
import pref.preference
import terminal.commands.AmCommands
import terminal.commands.ApkCommands
import terminal.commands.CmdCommands
import terminal.commands.Commands
import terminal.commands.ContentCommands
import terminal.commands.DumpsysCommands
import terminal.commands.EmulatorCommands
import terminal.commands.FileCommands
import terminal.commands.ScrcpyCommands
import terminal.process.CommandResult
import terminal.process.ProcessCreation
import terminal.process.ShellSession
import terminal.commands.ForwardReverseCommands
import terminal.commands.InputCommands
import terminal.commands.LogcatCommands
import terminal.commands.PmCommands
import terminal.commands.SettingsCommands
import terminal.commands.WmCommands
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import utils.Escaping
import utils.PlatformX
import java.io.File

private const val RECORDING_TIMEOUT_SECONDS = 200L

private val logger = System.getLogger("Terminal")

class Terminal(private val launcher: CommandLauncher) {
    private var emulatorPath: String by preference(
        "emulatorPath",
        DefaultPath.getEmulatorDefaultPath()
    )

    // Empty means scrcpy is found on the PATH
    private var scrcpyPath: String by preference("scrcpyPath", "")

    private var log: (String) -> Unit = { logger.log(System.Logger.Level.INFO, it) }

    // Public
    fun setupCallBacks(logger: (String) -> Unit, updateTargetsList: (List<TargetInfo>) -> Unit) {
        log = logger
        launcher.setupCallBacks(logger, updateTargetsList)
    }

    suspend fun devicesInfo() {
        launcher.devicesInfo()
    }

    suspend fun killAllEmulators() {
        launcher.devicesInfo().forEach {
            killEmulatorBySerial(it.serial)
        }
    }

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
        val local = java.io.File.createTempFile("adbugger_preview", ".png").apply { deleteOnExit() }
        launcher.runAdbShellCommand(serial, "screencap -p /sdcard/$remote")
        launcher.runAdbCommand(serial, "pull /sdcard/$remote ${utils.ShellQuote.host(local.absolutePath)}")
        launcher.runAdbShellCommand(serial, "rm /sdcard/$remote")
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


    suspend fun getEnvironmentVariables() = launcher.getEnvironmentVariables()


    // ========>>> launcher.runAdbCommand
    suspend fun reversePort(portFrom: Int, portTo: Int) {
        launcher.devicesInfo().forEach { device ->
            val resultList =
                launcher.runAdbCommand(
                    device.serial,
                    ForwardReverseCommands.adbReverse(portFrom, portTo)
                )
            logResults(resultList)
        }
    }

    suspend fun forwardPort(portFrom: Int, portTo: Int) {
        launcher.devicesInfo().forEach { device ->
            val resultList =
                launcher.runAdbCommand(
                    device.serial,
                    ForwardReverseCommands.adbForward(portFrom, portTo)
                )
            logResults(resultList)
        }
    }

    suspend fun clearLogcat(selectedTarget: String) {
        launcher.runAdbCommand(selectedTarget, "logcat -c")
    }

    suspend fun saveLogcatToDesktop(selectedTarget: String) {
        launcher.runAdbCommand(selectedTarget, "logcat -d > ~/Desktop/logs_$selectedTarget.txt")
    }

    suspend fun saveBugReport(selectedTarget: String) {
        val fileName = "bugreport_$selectedTarget"
        launcher.runAdbCommand(selectedTarget, "bugreport ~/Desktop/$fileName.zip")
    }

    /** Collects a screenshot, logcat, properties, app version and an optional recording, and zips them to the Desktop. */
    suspend fun createBugReport(
        serial: String,
        packageName: String?,
        includeRecording: Boolean,
        desktop: File = File(System.getProperty("user.home"), "Desktop"),
    ): CommandResult {
        val stamp = System.currentTimeMillis()
        val entries = linkedMapOf<String, ByteArray>()
        val temp = File.createTempFile("bugreport", "").apply { delete(); mkdirs() }
        try {
            val shot = "bug_${BugReport.safeName(serial)}_$stamp.png"
            if (launcher.runAdbShellCommandWithStatus(serial, "screencap -p /sdcard/$shot").isSuccess) {
                val pulled = launcher.runAdbCommandWithStatus(
                    serial, "pull /sdcard/$shot ${temp.absolutePath}/$shot", ProcessCreation.NETWORK_TIMEOUT_SECONDS
                )
                val local = File(temp, shot)
                if (pulled.isSuccess && local.exists()) entries["screenshot.png"] = local.readBytes()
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
                if (local.exists()) entries["recording.mp4"] = local.readBytes()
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
            BugReport.write(zip, entries)
            return CommandResult(0, listOf(zip.absolutePath))
        } catch (e: Exception) {
            return CommandResult(-1, emptyList(), listOf(e.message ?: e.toString()))
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun logResults(resultList: List<String>) {
        resultList.forEach {
            if (it.isNotEmpty()) {
                log(it)
            }
        }
    }


    // ========>>> launcher.run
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

    suspend fun checkPlatformTools() =
        launcher.run("adb version | grep \"Android Debug Bridge version\"", printResults = true)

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

    suspend fun checkEmulators() = launcher.run(
        "emulator -version | grep \"Android emulator version\"",
        path = emulatorPath,
        printResults = true
    )

    // ========>>> launcher.runAdb
    suspend fun uninstall(selectedPackage: String, selectedTargetsList: List<String>) {
        launcher.runAdb(selectedTargetsList, ApkCommands.getUninstallCommand(selectedPackage))
    }

    suspend fun killEmulatorBySerial(serial: String) {
        launcher.runAdb(listOf(serial), EmulatorCommands.getKillEmulatorBySerial())
    }

    suspend fun installApk(pathApk: String, selectedTarget: List<String>) {
        launcher.runAdb(
            selectedTarget,
            ApkCommands.getAdbInstall(pathApk),
            printResults = true,
            timeoutSeconds = ProcessCreation.INSTALL_TIMEOUT_SECONDS
        )
    }

    suspend fun reverseList(selectedTarget: List<String>) {
        launcher.runAdb(
            selectedTarget,
            ForwardReverseCommands.adbReverseList(),
            printResults = true
        )
    }

    suspend fun forwardList(selectedTarget: List<String>) {
        launcher.runAdb(
            selectedTarget,
            ForwardReverseCommands.adbForwardList(),
            printResults = true
        )
    }

    suspend fun forwardListClear(selectedTarget: List<String>) {
        launcher.runAdb(selectedTarget, ForwardReverseCommands.adbForwardListClear())
    }

    suspend fun reverseListClear(selectedTarget: List<String>) {
        launcher.runAdb(selectedTarget, ForwardReverseCommands.adbReverseListClear())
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
    ): Map<String, Int> = resolveTargets(selectedTargetsList).associateWith { serial ->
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

    suspend fun showHome(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, AmCommands.getShowHome())
    }

    suspend fun showSettings(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, AmCommands.getShowSettings())
    }

    suspend fun showRecentApps(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, InputCommands.getShowRecentApps())
    }

    suspend fun pressBack(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, InputCommands.getPressBack())
    }

    suspend fun pressTab(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, InputCommands.getPressTab())
    }

    suspend fun pressEnter(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, InputCommands.getPressEnter())
    }

    suspend fun pressPower(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, InputCommands.getPressPower())
    }

    suspend fun setDarkModeOff(selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, CmdCommands.getDarkModeOff())
    }

    suspend fun setDarkModeOn(selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, CmdCommands.getDarkModeOn())
    }

    suspend fun pressUp(selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, InputCommands.getUp())
    }

    suspend fun pressDown(selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, InputCommands.getDown())
    }

    suspend fun pressLeft(selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, InputCommands.getLeft())
    }

    suspend fun pressRight(selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, InputCommands.getRight())
    }

    suspend fun pressDelete(selectedTarget: List<String>) {
        launcher.runAdbShell(selectedTarget, InputCommands.getDelete())
    }

    suspend fun sendText(selectedTarget: List<String>, value: String) {
        launcher.runAdbShell(selectedTarget, InputCommands.sendTextCommand(Escaping.inputTextArgument(value)))
    }

    suspend fun sendInput(selectedTarget: List<String>, value: Int) {
        launcher.runAdbShell(selectedTarget, InputCommands.sendInputCommand(value))
    }

    /** The selected serials, or every connected device when none is selected. */
    suspend fun resolveTargets(selectedTarget: List<String>): List<String> =
        selectedTarget.ifEmpty { launcher.devicesInfo().map { it.serial } }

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

    suspend fun listFiles(serial: String, path: String, runAs: String?): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, FileCommands.list(path, runAs), FILE_TIMEOUT_SECONDS)

    suspend fun deleteFile(serial: String, path: String, runAs: String?): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, FileCommands.delete(path, runAs), FILE_TIMEOUT_SECONDS)

    /** Copies a device file to [local]. App sandbox files go through a temporary copy the shell user can read. */
    suspend fun pullFile(serial: String, remote: String, local: String, runAs: String?): CommandResult {
        if (runAs.isNullOrBlank()) return launcher.runAdbCommandWithStatus(serial, "pull \"$remote\" \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)
        val temp = FileCommands.tempName(remote.substringAfterLast('/'), System.currentTimeMillis())
        val copied = launcher.runAdbShellScriptWithStatus(serial, FileCommands.copyOut(remote, temp, runAs), FILE_TIMEOUT_SECONDS)
        if (!copied.isSuccess) return copied
        return launcher.runAdbCommandWithStatus(serial, "pull \"$temp\" \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS).also {
            launcher.runAdbShellScriptWithStatus(serial, FileCommands.removeTemp(temp), FILE_TIMEOUT_SECONDS)
        }
    }

    /** Copies [local] into the device folder [remoteDir]. */
    suspend fun pushFile(serial: String, local: String, remoteDir: String, runAs: String?): CommandResult {
        val name = local.substringAfterLast('/').substringAfterLast('\\')
        if (runAs.isNullOrBlank()) {
            return launcher.runAdbCommandWithStatus(serial, "push \"$local\" \"${model.FileEntry.join(remoteDir, name)}\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)
        }
        val temp = FileCommands.tempName(name, System.currentTimeMillis())
        val pushed = launcher.runAdbCommandWithStatus(serial, "push \"$local\" \"$temp\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)
        if (!pushed.isSuccess) return pushed
        return launcher.runAdbShellScriptWithStatus(
            serial, FileCommands.copyIn(temp, model.FileEntry.join(remoteDir, name), runAs), FILE_TIMEOUT_SECONDS
        ).also { launcher.runAdbShellScriptWithStatus(serial, FileCommands.removeTemp(temp), FILE_TIMEOUT_SECONDS) }
    }

    /** Reads every performance metric of [serial] in one shell call. */
    suspend fun perfSample(serial: String, packageName: String?): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, model.PerfSample.script(packageName), FILE_TIMEOUT_SECONDS)

    /** Reads a text file from an app sandbox. */
    suspend fun readAppFile(serial: String, packageName: String, path: String): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, "run-as $packageName cat ${FileCommands.quote(path)}", FILE_TIMEOUT_SECONDS)

    /** Streams the app's whole data folder into the tar archive [local]. */
    suspend fun backupApp(serial: String, packageName: String, local: String): CommandResult =
        launcher.runWithStatus("adb -s $serial exec-out run-as $packageName tar -cf - . > \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)

    /** Extracts a tar archive made by [backupApp] into the app's data folder. */
    suspend fun restoreApp(serial: String, packageName: String, local: String): CommandResult =
        launcher.runWithStatus("adb -s $serial shell \"run-as $packageName tar -xf -\" < \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)

    /** Runs a command on the computer and returns its result. */
    suspend fun runLocalWithStatus(command: String): CommandResult =
        launcher.runWithStatus(command, ProcessCreation.INSTALL_TIMEOUT_SECONDS)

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

    suspend fun runLocal(command: String): List<String> =
        launcher.run(command, path = "", timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS)
            .also(::logResults)

    /** Runs an adb shell command and returns its output, grouped by device when more than one runs it. */
    suspend fun runShellWithOutput(selectedTarget: List<String>, command: String): List<String> {
        val serials = selectedTarget.ifEmpty { launcher.devicesInfo().map { it.serial } }
        if (serials.isEmpty()) return listOf("No device connected")
        return serials.flatMap { serial ->
            val lines = launcher.runAdbShellCommand(serial, command).also(::logResults)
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
            ?: ShellSession(workDir ?: System.getProperty("user.home"), loadZsh).also {
                shellSession?.close()
                shellSession = it
            }
        return session.run(command, onLine)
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

    suspend fun sendTap(selectedTarget: List<String>, x: Int, y: Int) {
        launcher.runAdbShell(selectedTarget, InputCommands.getTap(x, y))
    }

    suspend fun sendSwipe(selectedTarget: List<String>, x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) {
        launcher.runAdbShell(selectedTarget, InputCommands.getSwipe(x1, y1, x2, y2, durationMs))
    }

    suspend fun sendInputNum(selectedTarget: List<String>, num: Int) {
        launcher.runAdbShell(selectedTarget, InputCommands.sendInputCommand((num + 7)))
    }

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

    suspend fun getDeviceProps(selectedTarget: String) =
        launcher.runAdbShellCommand(selectedTarget, Commands.getDeviceProps())

    suspend fun getDeviceFeatures(selectedTarget: String) =
        launcher.runAdbShellCommand(selectedTarget, Commands.getDeviceFeatures())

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

    suspend fun startAdbServer() {
        launcher.run(Commands.getAdbStartServer(), printResults = true)
    }

    suspend fun killAdbServer() {
        launcher.run(Commands.getAdbKillServer(), printResults = true)
    }

    suspend fun adbUsb(selectedTargetsList: List<String>) {
        launcher.runAdb(selectedTargetsList, Commands.getAdbUsb(), printResults = true)
    }

    suspend fun adbTcpIp(port: String, selectedTargetsList: List<String>) {
        launcher.runAdb(selectedTargetsList, Commands.getAdbTcpIp(port), printResults = true)
    }

    suspend fun disconnectAll() {
        launcher.run(Commands.getAdbDisconnectAll(), printResults = true)
    }

    suspend fun adbConnect(ip: String, port: String) {
        launcher.run(
            Commands.getAdbConnect(ip, port),
            printResults = true,
            timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS
        )
    }

    suspend fun adbDisconnect(ip: String, port: String) {
        launcher.run(Commands.getAdbDisconnect(ip, port), printResults = true)
    }

    suspend fun adbPair(ip: String, port: String, code: String) {
        launcher.run(
            Commands.getAdbPair(ip, port, code),
            printResults = true,
            timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS
        )
    }

    suspend fun getDeviceIp(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, Commands.getDeviceIp(), printResults = true)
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

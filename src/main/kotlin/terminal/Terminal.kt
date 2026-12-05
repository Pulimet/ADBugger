package terminal

import java.io.File
import model.Extras
import model.Package
import model.RunEmulatorParams
import model.ScreenSize
import model.TargetInfo
import model.TouchDevice
import terminal.commands.Commands
import terminal.commands.EmulatorCommands
import terminal.process.CommandResult

private val logger = System.getLogger("Terminal")

class Terminal(private val launcher: CommandLauncher) {
    private var log: (String) -> Unit = { logger.log(System.Logger.Level.INFO, it) }

    private val capture = CaptureTerminal(launcher)
    private val logs = LogTerminal(launcher) { log(it) }
    private val packages = PackageTerminal(launcher)
    private val input = InputTerminal(launcher)
    private val network = NetworkTerminal(launcher) { log(it) }
    private val shell = ShellTerminal(launcher) { log(it) }
    private val files = FileTerminal(launcher)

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

    suspend fun takeSnapshot(selectedTargetsList: List<String>, stamp: Long = System.currentTimeMillis()) = capture.takeSnapshot(selectedTargetsList, stamp)

    suspend fun capturePreview(serial: String): java.io.File? = capture.capturePreview(serial)

    suspend fun startRecording(selectedTargetsList: List<String>) = capture.startRecording(selectedTargetsList)

    suspend fun stopRecording(selectedTargetsList: List<String>) = capture.stopRecording(selectedTargetsList)

    suspend fun logcat(selectedTarget: String, buffer: String, format: String, priorityLevel: String, tag: String, logcatCallback: (String) -> Unit) = logs.logcat(selectedTarget, buffer, format, priorityLevel, tag, logcatCallback)

    suspend fun listenForActivities(selectedTarget: String, logcatCallback: (String) -> Unit) = logs.listenForActivities(selectedTarget, logcatCallback)

    suspend fun getEnvironmentVariables() = launcher.getEnvironmentVariables()

    suspend fun reversePort(portFrom: Int, portTo: Int) = network.reversePort(portFrom, portTo)

    suspend fun forwardPort(portFrom: Int, portTo: Int) = network.forwardPort(portFrom, portTo)

    suspend fun clearLogcat(selectedTarget: String) = logs.clearLogcat(selectedTarget)

    suspend fun saveLogcatToDesktop(selectedTarget: String, dir: File = utils.ExportDir.resolve()): File? = logs.saveLogcatToDesktop(selectedTarget, dir)

    suspend fun saveBugReport(selectedTarget: String) = logs.saveBugReport(selectedTarget)

    suspend fun createBugReport(serial: String, packageName: String?, includeRecording: Boolean, desktop: File = utils.ExportDir.resolve()): CommandResult = logs.createBugReport(serial, packageName, includeRecording, desktop)

    // ========>>> launcher.run
    private val emulator = EmulatorTerminal(launcher)

    suspend fun emulators() = emulator.emulators()

    suspend fun launchEmulator(emulatorName: String, params: RunEmulatorParams) = emulator.launchEmulator(emulatorName, params)

    suspend fun wipeAndLaunchEmulator(emulatorName: String) = emulator.wipeAndLaunchEmulator(emulatorName)

    fun systemImages() = emulator.systemImages()

    suspend fun installSystemImage(image: String, onLine: (String) -> Unit): Int = emulator.installSystemImage(image, onLine)

    suspend fun avdDevices() = emulator.avdDevices()

    suspend fun createAvd(name: String, image: String, device: String) = emulator.createAvd(name, image, device)

    suspend fun deleteAvd(name: String) = emulator.deleteAvd(name)

    suspend fun checkEmulators() = emulator.checkEmulators()

    suspend fun checkPlatformTools() =
        launcher.run("adb version | grep \"Android Debug Bridge version\"", printResults = true)

    suspend fun checkScrcpy() = capture.checkScrcpy()

    suspend fun locateScrcpy(): String = capture.locateScrcpy()

    suspend fun mirrorScreens(serials: List<String>) = capture.mirrorScreens(serials)

    suspend fun uninstall(selectedPackage: String, selectedTargetsList: List<String>) = packages.uninstall(selectedPackage, selectedTargetsList)

    suspend fun killEmulatorBySerial(serial: String) {
        launcher.runAdb(listOf(serial), EmulatorCommands.getKillEmulatorBySerial())
    }

    suspend fun installApk(pathApk: String, selectedTarget: List<String>) = packages.installApk(pathApk, selectedTarget)

    suspend fun reverseList(selectedTarget: List<String>) = network.reverseList(selectedTarget)

    suspend fun forwardList(selectedTarget: List<String>) = network.forwardList(selectedTarget)

    suspend fun forwardListClear(selectedTarget: List<String>) = network.forwardListClear(selectedTarget)

    suspend fun reverseListClear(selectedTarget: List<String>) = network.reverseListClear(selectedTarget)

    suspend fun packages(serial: String, selectedOption: String): List<Package> = packages.packages(serial, selectedOption)

    suspend fun openPackage(selectedPackage: String, selectedTargetsList: List<String>) = packages.openPackage(selectedPackage, selectedTargetsList)

    suspend fun getApkPath(selectedPackage: String, selectedTargetsList: List<String>) = packages.getApkPath(selectedPackage, selectedTargetsList)

    suspend fun closePackage(selectedPackage: String, selectedTargetsList: List<String>) = packages.closePackage(selectedPackage, selectedTargetsList)

    suspend fun clearData(selectedPackage: String, selectedTargetsList: List<String>) = packages.clearData(selectedPackage, selectedTargetsList)

    suspend fun stopThirdPartyApps(selectedTargetsList: List<String>, favorites: List<String>, keep: List<String>): Map<String, Int> = packages.stopThirdPartyApps(selectedTargetsList, favorites, keep)

    suspend fun killBackgroundProcesses(selectedTargetsList: List<String>) = packages.killBackgroundProcesses(selectedTargetsList)

    suspend fun disablePackage(selectedPackage: String, selectedTargetsList: List<String>) = packages.disablePackage(selectedPackage, selectedTargetsList)

    suspend fun enablePackage(selectedPackage: String, selectedTargetsList: List<String>) = packages.enablePackage(selectedPackage, selectedTargetsList)

    suspend fun uninstallPackageForUser(selectedPackage: String, selectedTargetsList: List<String>) = packages.uninstallPackageForUser(selectedPackage, selectedTargetsList)

    suspend fun restorePackage(selectedPackage: String, selectedTargetsList: List<String>) = packages.restorePackage(selectedPackage, selectedTargetsList)

    suspend fun showHome(selectedTargetsList: List<String>) = input.showHome(selectedTargetsList)

    suspend fun showSettings(selectedTargetsList: List<String>) = input.showSettings(selectedTargetsList)

    suspend fun showRecentApps(selectedTargetsList: List<String>) = input.showRecentApps(selectedTargetsList)

    suspend fun pressBack(selectedTargetsList: List<String>) = input.pressBack(selectedTargetsList)

    suspend fun pressTab(selectedTargetsList: List<String>) = input.pressTab(selectedTargetsList)

    suspend fun pressEnter(selectedTargetsList: List<String>) = input.pressEnter(selectedTargetsList)

    suspend fun pressPower(selectedTargetsList: List<String>) = input.pressPower(selectedTargetsList)

    suspend fun setDarkModeOff(selectedTarget: List<String>) = input.setDarkModeOff(selectedTarget)

    suspend fun setDarkModeOn(selectedTarget: List<String>) = input.setDarkModeOn(selectedTarget)

    suspend fun pressUp(selectedTarget: List<String>) = input.pressUp(selectedTarget)

    suspend fun pressDown(selectedTarget: List<String>) = input.pressDown(selectedTarget)

    suspend fun pressLeft(selectedTarget: List<String>) = input.pressLeft(selectedTarget)

    suspend fun pressRight(selectedTarget: List<String>) = input.pressRight(selectedTarget)

    suspend fun pressDelete(selectedTarget: List<String>) = input.pressDelete(selectedTarget)

    suspend fun sendText(selectedTarget: List<String>, value: String) = input.sendText(selectedTarget, value)

    suspend fun sendInput(selectedTarget: List<String>, value: Int) = input.sendInput(selectedTarget, value)

    /** The selected serials, or every connected device when none is selected. */
    suspend fun resolveTargets(selectedTarget: List<String>) = launcher.resolveTargets(selectedTarget)

    suspend fun runShell(selectedTarget: List<String>, command: String) = shell.runShell(selectedTarget, command)

    suspend fun runShellParallel(serials: List<String>, command: String): Map<String, CommandResult> = shell.runShellParallel(serials, command)

    suspend fun runShellPerDevice(commands: Map<String, String>): Map<String, CommandResult> = shell.runShellPerDevice(commands)

    suspend fun runScriptPerDevice(scripts: Map<String, String>, timeoutSeconds: Long): Map<String, CommandResult> = shell.runScriptPerDevice(scripts, timeoutSeconds)

    suspend fun runAdbParallel(serials: List<String>, args: String): Map<String, CommandResult> = shell.runAdbParallel(serials, args)

    suspend fun listFiles(serial: String, path: String, runAs: String?): CommandResult = files.listFiles(serial, path, runAs)

    suspend fun deleteFile(serial: String, path: String, runAs: String?): CommandResult = files.deleteFile(serial, path, runAs)

    suspend fun pullFile(serial: String, remote: String, local: String, runAs: String?): CommandResult = files.pullFile(serial, remote, local, runAs)

    suspend fun pushFile(serial: String, local: String, remoteDir: String, runAs: String?): CommandResult = files.pushFile(serial, local, remoteDir, runAs)

    suspend fun perfSample(serial: String, packageName: String?): CommandResult = files.perfSample(serial, packageName)

    suspend fun readAppFile(serial: String, packageName: String, path: String): CommandResult = packages.readAppFile(serial, packageName, path)

    suspend fun backupApp(serial: String, packageName: String, local: String): CommandResult = packages.backupApp(serial, packageName, local)

    suspend fun restoreApp(serial: String, packageName: String, local: String): CommandResult = packages.restoreApp(serial, packageName, local)

    suspend fun runLocalWithStatus(command: String): CommandResult = shell.runLocalWithStatus(command)

    suspend fun screenshots(serials: List<String>, fileName: (String) -> String): Map<String, CommandResult> = capture.screenshots(serials, fileName)

    suspend fun touchDevice(serial: String): TouchDevice? = capture.touchDevice(serial)

    suspend fun streamTouches(serial: String, device: TouchDevice, onLine: (String) -> Unit) = capture.streamTouches(serial, device, onLine)

    suspend fun screenSizes(serials: List<String>): Map<String, ScreenSize?> = capture.screenSizes(serials)

    suspend fun runLocal(command: String): List<String> = shell.runLocal(command)

    suspend fun runShellWithOutput(selectedTarget: List<String>, command: String): List<String> = shell.runShellWithOutput(selectedTarget, command)

    val usesPersistentShell get() = shell.usesPersistentShell

    val shellDir get() = shell.shellDir

    suspend fun runShellStreaming(command: String, workDir: String?, loadZsh: Boolean, onLine: (String) -> Unit): Int = shell.runShellStreaming(command, workDir, loadZsh, onLine)

    fun closeShell() = shell.closeShell()

    suspend fun runDeviceShellStreaming(serials: List<String>, command: String, onLine: (String) -> Unit): Int = shell.runDeviceShellStreaming(serials, command, onLine)

    suspend fun openInTerminal(command: String) = shell.openInTerminal(command)

    suspend fun sendTap(selectedTarget: List<String>, x: Int, y: Int) = input.sendTap(selectedTarget, x, y)

    suspend fun sendSwipe(selectedTarget: List<String>, x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) = input.sendSwipe(selectedTarget, x1, y1, x2, y2, durationMs)

    suspend fun sendInputNum(selectedTarget: List<String>, num: Int) = input.sendInputNum(selectedTarget, num)

    private val settings = DeviceSettingsTerminal(launcher)

    suspend fun removeAllPermissions(selectedTarget: List<String>, selectedPackage: String) = settings.removeAllPermissions(selectedTarget, selectedPackage)

    suspend fun addPermission(selectedTarget: List<String>,
        permission: String,
        selectedPackage: String) = settings.addPermission(selectedTarget, permission, selectedPackage)

    suspend fun removePermission(selectedTarget: List<String>,
        permission: String,
        selectedPackage: String) = settings.removePermission(selectedTarget, permission, selectedPackage)

    suspend fun getPermissions(selectedTargetsList: List<String>, selectedPackage: String) = settings.getPermissions(selectedTargetsList, selectedPackage)

    suspend fun changeFontSize(d: Double, selectedTarget: List<String>) = settings.changeFontSize(d, selectedTarget)

    suspend fun changeDisplayDensity(density: Int, selectedTarget: List<String>) = settings.changeDisplayDensity(density, selectedTarget)

    suspend fun changeDisplaySize(size: String, selectedTarget: List<String>) = settings.changeDisplaySize(size, selectedTarget)

    suspend fun setProxy(proxyText: String, selectedTargetsList: List<String>) = settings.setProxy(proxyText, selectedTargetsList)

    suspend fun removeProxy(selectedTargetsList: List<String>) = settings.removeProxy(selectedTargetsList)

    suspend fun getProxy(selectedTargetsList: List<String>) = settings.getProxy(selectedTargetsList)

    suspend fun onAirplaneOn(selectedTargetsList: List<String>) = settings.onAirplaneOn(selectedTargetsList)

    suspend fun onAirplaneOff(selectedTargetsList: List<String>) = settings.onAirplaneOff(selectedTargetsList)

    suspend fun onMobileDataOn(selectedTargetsList: List<String>) = settings.onMobileDataOn(selectedTargetsList)

    suspend fun onMobileDataOff(selectedTargetsList: List<String>) = settings.onMobileDataOff(selectedTargetsList)

    suspend fun onWifiOn(selectedTargetsList: List<String>) = settings.onWifiOn(selectedTargetsList)

    suspend fun onWifiOff(selectedTargetsList: List<String>) = settings.onWifiOff(selectedTargetsList)

    suspend fun onGpsOn(selectedTargetsList: List<String>) = settings.onGpsOn(selectedTargetsList)

    suspend fun onGpsOff(selectedTargetsList: List<String>) = settings.onGpsOff(selectedTargetsList)

    suspend fun onRotationAutoTurnOn(selectedTargetsList: List<String>) = settings.onRotationAutoTurnOn(selectedTargetsList)

    suspend fun onRotationAutoTurnOff(selectedTargetsList: List<String>) = settings.onRotationAutoTurnOff(selectedTargetsList)

    suspend fun onRotationLandscape(selectedTargetsList: List<String>) = settings.onRotationLandscape(selectedTargetsList)

    suspend fun onRotationPortrait(selectedTargetsList: List<String>) = settings.onRotationPortrait(selectedTargetsList)

    suspend fun onRotationPortraitUpSideDown(selectedTargetsList: List<String>) = settings.onRotationPortraitUpSideDown(selectedTargetsList)

    suspend fun onRotationLandscapeUpSideDow(selectedTargetsList: List<String>) = settings.onRotationLandscapeUpSideDow(selectedTargetsList)

    suspend fun getDeviceProps(selectedTarget: String) =
        launcher.runAdbShellCommand(selectedTarget, Commands.getDeviceProps())

    suspend fun getDeviceFeatures(selectedTarget: String) =
        launcher.runAdbShellCommand(selectedTarget, Commands.getDeviceFeatures())

    suspend fun testLaunch(selectedTargetsList: List<String>, selectedActivity: String, extrasList: List<Extras> = emptyList()) = packages.testLaunch(selectedTargetsList, selectedActivity, extrasList)

    suspend fun getPackageActivities(selectedTargetsList: List<String>, selectedPackage: String) = packages.getPackageActivities(selectedTargetsList, selectedPackage)

    suspend fun startAdbServer() = network.startAdbServer()

    suspend fun killAdbServer() = network.killAdbServer()

    suspend fun adbUsb(selectedTargetsList: List<String>) = network.adbUsb(selectedTargetsList)

    suspend fun adbTcpIp(port: String, selectedTargetsList: List<String>) = network.adbTcpIp(port, selectedTargetsList)

    suspend fun disconnectAll() = network.disconnectAll()

    suspend fun adbConnect(ip: String, port: String) = network.adbConnect(ip, port)

    suspend fun adbDisconnect(ip: String, port: String) = network.adbDisconnect(ip, port)

    suspend fun adbPair(ip: String, port: String, code: String) = network.adbPair(ip, port, code)

    suspend fun getDeviceIp(selectedTargetsList: List<String>) = network.getDeviceIp(selectedTargetsList)

    suspend fun sendIntent(selectedTargetsList: List<String>, command: String) = packages.sendIntent(selectedTargetsList, command)

    suspend fun openDeepLink(selectedTargetsList: List<String>, url: String, packageName: String) = packages.openDeepLink(selectedTargetsList, url, packageName)
}

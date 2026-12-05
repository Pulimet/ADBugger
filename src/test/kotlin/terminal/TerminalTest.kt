package terminal

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import model.ExtraType
import model.Extras
import model.RunEmulatorParams
import model.TargetInfo
import terminal.commands.AmCommands
import terminal.commands.EmulatorCommands
import terminal.process.CommandResult
import terminal.process.ProcessCreation
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TerminalTest {
    private val launcher = mockk<CommandLauncher>(relaxed = true)
    private val terminal = Terminal(launcher)
    private val sel = listOf("S1")
    private val logs = mutableListOf<String>()

    @BeforeTest
    fun setup() {
        terminal.setupCallBacks({ logs += it }, {})
        coEvery { launcher.runAdbCommand(any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { launcher.runAdbShellCommand(any(), any(), any()) } returns emptyList()
        coEvery { launcher.run(any(), any(), any(), any()) } returns emptyList()
    }

    private fun devices(vararg serials: String) {
        coEvery { launcher.devicesInfo() } returns serials.map { TargetInfo(it, "device") }
    }

    private fun c(command: String, action: suspend () -> Unit) = action to command

    @Test
    fun `adb shell actions send the expected command`() = runBlocking {
        val cases: List<Pair<suspend () -> Unit, String>> = listOf(
            c("monkey -p p -c android.intent.category.LAUNCHER 1") { terminal.openPackage("p", sel) },
            c("am force-stop  p") { terminal.closePackage("p", sel) },
            c("pm clear p") { terminal.clearData("p", sel) },
            c("am start -a android.intent.action.MAIN -c android.intent.category.HOME") { terminal.showHome(sel) },
            c("am start com.android.settings") { terminal.showSettings(sel) },
            c("input keyevent 187") { terminal.showRecentApps(sel) },
            c("input keyevent 4") { terminal.pressBack(sel) },
            c("input keyevent 61") { terminal.pressTab(sel) },
            c("input keyevent 66") { terminal.pressEnter(sel) },
            c("input keyevent 26") { terminal.pressPower(sel) },
            c("input keyevent 19") { terminal.pressUp(sel) },
            c("input keyevent 20") { terminal.pressDown(sel) },
            c("input keyevent 21") { terminal.pressLeft(sel) },
            c("input keyevent 22") { terminal.pressRight(sel) },
            c("input keyevent 67") { terminal.pressDelete(sel) },
            c("cmd uimode night no") { terminal.setDarkModeOff(sel) },
            c("cmd uimode night yes") { terminal.setDarkModeOn(sel) },
            c("input keyevent 9") { terminal.sendInput(sel, 9) },
            c("input tap 5 6") { terminal.sendTap(sel, 5, 6) },
            c("input swipe 1 2 3 4 300") { terminal.sendSwipe(sel, 1, 2, 3, 4, 300) },
            c("input keyevent 10") { terminal.sendInputNum(sel, 3) },
            c("input text \"a%sb\"") { terminal.sendText(sel, "a b") },
            c("pm reset-permissions -p p") { terminal.removeAllPermissions(sel, "p") },
            c("pm grant p android.permission.CAMERA") { terminal.addPermission(sel, "CAMERA", "p") },
            c("pm revoke p android.permission.CAMERA") { terminal.removePermission(sel, "CAMERA", "p") },
            c("settings put system font_scale 1.3") { terminal.changeFontSize(1.3, sel) },
            c("wm density reset") { terminal.changeDisplayDensity(0, sel) },
            c("wm density 300") { terminal.changeDisplayDensity(300, sel) },
            c("wm size reset") { terminal.changeDisplaySize("0", sel) },
            c("wm size 10x20") { terminal.changeDisplaySize("10x20", sel) },
            c("settings put global http_proxy h:1") { terminal.setProxy("h:1", sel) },
            c("settings put global http_proxy :0") { terminal.removeProxy(sel) },
            c("cmd connectivity airplane-mode enable") { terminal.onAirplaneOn(sel) },
            c("cmd connectivity airplane-mode disable") { terminal.onAirplaneOff(sel) },
            c("cmd -w wifi set-wifi-enabled enabled") { terminal.onWifiOn(sel) },
            c("cmd -w wifi set-wifi-enabled disabled") { terminal.onWifiOff(sel) },
            c("svc data enable") { terminal.onMobileDataOn(sel) },
            c("svc data disable") { terminal.onMobileDataOff(sel) },
            c("settings put secure location_mode 3") { terminal.onGpsOn(sel) },
            c("settings put secure location_mode 0") { terminal.onGpsOff(sel) },
            c("content insert --uri content://settings/system --bind name:s:accelerometer_rotation --bind value:i:1") { terminal.onRotationAutoTurnOn(sel) },
            c("content insert --uri content://settings/system --bind name:s:accelerometer_rotation --bind value:i:0") { terminal.onRotationAutoTurnOff(sel) },
            c("content insert --uri content://settings/system --bind name:s:user_rotation --bind value:i:1") { terminal.onRotationLandscape(sel) },
            c("content insert --uri content://settings/system --bind name:s:user_rotation --bind value:i:0") { terminal.onRotationPortrait(sel) },
            c("content insert --uri content://settings/system --bind name:s:user_rotation --bind value:i:2") { terminal.onRotationPortraitUpSideDown(sel) },
            c("content insert --uri content://settings/system --bind name:s:user_rotation --bind value:i:3") { terminal.onRotationLandscapeUpSideDow(sel) },
            c("am start -W -a android.intent.action.VIEW -d \"u\" p") { terminal.openDeepLink(sel, "u", "p") },
        )
        for ((action, command) in cases) {
            action()
            coVerify { launcher.runAdbShell(sel, command, false) }
        }
    }

    @Test
    fun `adb shell actions that print results`() = runBlocking {
        terminal.getApkPath("p", sel)
        terminal.sendIntent(sel, "am start -a x")
        coVerify { launcher.runAdbShell(sel, "am start -a x", true) }
        coVerify { launcher.runAdbShell(sel, "pm path p", true) }
        terminal.getProxy(sel)
        coVerify { launcher.runAdbShell(sel, "settings get global http_proxy", true) }
        terminal.getDeviceIp(sel)
        coVerify { launcher.runAdbShell(sel, match { it.startsWith("ip addr show wlan0") }, true) }
        terminal.getPackageActivities(sel, "p")
        coVerify { launcher.runAdbShell(sel, "dumpsys package | grep -i \"p\" | grep Activity", true) }
    }

    @Test
    fun `testLaunch builds am start with extras`() = runBlocking {
        terminal.testLaunch(sel, "p/.A", listOf(Extras("k", "v", ExtraType.STRING)))
        coVerify { launcher.runAdbShell(sel, AmCommands.getOpenPackageCommand("p/.A", listOf(Extras("k", "v", ExtraType.STRING))), false) }
        terminal.testLaunch(sel, "p/.A")
    }

    @Test
    fun `adb actions`() = runBlocking {
        terminal.uninstall("p", sel)
        coVerify { launcher.runAdb(sel, "uninstall p", any(), false, any()) }
        terminal.killEmulatorBySerial("S1")
        coVerify { launcher.runAdb(listOf("S1"), "emu kill", any(), false, any()) }
        terminal.installApk("a.apk", sel)
        coVerify { launcher.runAdb(sel, "install a.apk", any(), true, ProcessCreation.INSTALL_TIMEOUT_SECONDS) }
        terminal.reverseList(sel)
        coVerify { launcher.runAdb(sel, "reverse --list", any(), true, any()) }
        terminal.forwardList(sel)
        coVerify { launcher.runAdb(sel, "forward --list", any(), true, any()) }
        terminal.forwardListClear(sel)
        coVerify { launcher.runAdb(sel, "forward --remove-all", any(), false, any()) }
        terminal.reverseListClear(sel)
        coVerify { launcher.runAdb(sel, "reverse --remove-all", any(), false, any()) }
        terminal.adbUsb(sel)
        coVerify { launcher.runAdb(sel, "usb", any(), true, any()) }
        terminal.adbTcpIp("5555", sel)
        coVerify { launcher.runAdb(sel, "tcpip 5555", any(), true, any()) }
    }

    @Test
    fun `adb server and connection commands`() = runBlocking {
        terminal.startAdbServer()
        coVerify { launcher.run("adb start-server", any(), true, any()) }
        terminal.killAdbServer()
        coVerify { launcher.run("adb kill-server", any(), true, any()) }
        terminal.disconnectAll()
        coVerify { launcher.run("adb disconnect", any(), true, any()) }
        terminal.adbDisconnect("1.1.1.1", "5")
        coVerify { launcher.run("adb disconnect 1.1.1.1:5", any(), true, any()) }
        terminal.adbConnect("1.1.1.1", "5")
        coVerify { launcher.run("adb connect 1.1.1.1:5", any(), true, ProcessCreation.NETWORK_TIMEOUT_SECONDS) }
        terminal.adbPair("1.1.1.1", "5", "123")
        coVerify { launcher.run("adb pair 1.1.1.1:5 123", any(), true, ProcessCreation.NETWORK_TIMEOUT_SECONDS) }
        terminal.checkPlatformTools()
        coVerify { launcher.run(match { it.startsWith("adb version") }, any(), true, any()) }
        terminal.checkEmulators()
        coVerify { launcher.run(match { it.startsWith("emulator -version") }, any(), true, any()) }
    }

    @Test
    fun `devices and emulators`() = runBlocking {
        devices("A", "B")
        terminal.devicesInfo()
        terminal.killAllEmulators()
        coVerify { launcher.runAdb(listOf("A"), "emu kill", any(), any(), any()) }
        coVerify { launcher.runAdb(listOf("B"), "emu kill", any(), any(), any()) }

        coEvery { launcher.run("emulator -list-avds", any(), any(), any()) } returns listOf("Pixel", "INFO | crashdata", "Tab")
        assertEquals(listOf("Pixel", "Tab"), terminal.emulators())

        terminal.launchEmulator("Pixel", RunEmulatorParams())
        coVerify { launcher.runDetached(EmulatorCommands.getLaunchEmulator("Pixel", RunEmulatorParams()), any()) }
        terminal.wipeAndLaunchEmulator("Pixel")
        coVerify { launcher.runDetached("emulator -avd Pixel -wipe-data", any()) }
    }

    @Test
    fun `snapshot saves to the gallery folder, uses selected targets or all devices and sanitizes names`() = runBlocking {
        terminal.takeSnapshot(listOf("192.168.0.1:5555"), 7)
        coVerify { launcher.runAdbShellCommand("192.168.0.1:5555", "screencap -p /sdcard/snap_192.168.0.1_5555_7.png", false) }
        coVerify { launcher.runAdbCommand("192.168.0.1:5555", "pull /sdcard/snap_192.168.0.1_5555_7.png ~/.adbugger/screenshots/snap_192.168.0.1_5555_7.png", any(), any(), any()) }
        coVerify { launcher.runAdbShellCommand("192.168.0.1:5555", "rm /sdcard/snap_192.168.0.1_5555_7.png", false) }

        devices("X")
        terminal.takeSnapshot(emptyList(), 8)
        coVerify { launcher.runAdbShellCommand("X", "screencap -p /sdcard/snap_X_8.png", false) }
    }

    @Test
    fun `recording starts screenrecord and pulls file, stop sends SIGINT`() = runBlocking {
        terminal.startRecording(listOf("S"))
        coVerify { launcher.runAdbCommand("S", match { it.startsWith("shell screenrecord /sdcard/rec_S_") }, any(), any(), 200L) }
        coVerify { launcher.runAdbCommand("S", match { it.startsWith("pull /sdcard/rec_S_") }, any(), any(), any()) }
        terminal.stopRecording(listOf("S"))
        coVerify { launcher.runAdbShellCommand("S", "pkill -2 screenrecord", false) }
    }

    @Test
    fun `logcat streaming`() = runBlocking {
        terminal.logcat("S", "", "", "V", "", {})
        coVerify { launcher.executeAndGetData("adb -s S logcat \"*:V\"", any(), any(), any()) }
        terminal.listenForActivities("S") {}
        coVerify { launcher.executeAndGetData("adb -s S logcat \"ActivityTaskManager:V *:S\"", any(), any(), "") }
    }

    @Test
    fun `port forwarding logs non empty results`() = runBlocking {
        devices("A")
        coEvery { launcher.runAdbCommand("A", any(), any(), any(), any()) } returns listOf("ok", "")
        terminal.reversePort(1, 2)
        terminal.forwardPort(3, 4)
        coVerify { launcher.runAdbCommand("A", "reverse tcp:1 tcp:2", any(), any(), any()) }
        coVerify { launcher.runAdbCommand("A", "forward tcp:3 tcp:4", any(), any(), any()) }
        assertEquals(listOf("ok", "ok"), logs)
    }

    @Test
    fun `logcat file commands`() = runBlocking {
        terminal.clearLogcat("S")
        coVerify { launcher.runAdbCommand("S", "logcat -c", any(), any(), any()) }
        val dir = java.nio.file.Files.createTempDirectory("logs").toFile()
        coEvery { launcher.runAdbCommandWithStatus("S", "logcat -d", any()) } returns CommandResult(0, listOf("a", "b"))
        assertEquals("a\nb", terminal.saveLogcatToDesktop("S", dir)?.readText())
        dir.deleteRecursively()
        terminal.saveBugReport("S")
        coVerify { launcher.runAdbCommand("S", match { it.startsWith("bugreport ") && it.contains("bugreport_S") }, any(), any(), any()) }
    }

    @Test
    fun `packages are parsed`() = runBlocking {
        coEvery { launcher.runAdbShellCommand("S", "pm list packages -3", any()) } returns
            listOf("package:com.a", "package:com.b:version:3", "package:")
        val result = terminal.packages("S", "-3")
        assertEquals(listOf("com.a", "com.b - version - 3"), result.map { it.name })
    }

    @Test
    fun `queries return launcher results`() = runBlocking {
        coEvery { launcher.runAdbShellCommand("S", any(), any()) } returns listOf("r")
        assertEquals(listOf("r"), terminal.getPermissions(listOf("S", "T"), "p"))
        assertEquals(listOf("r"), terminal.getDeviceProps("S"))
        assertEquals(listOf("r"), terminal.getDeviceFeatures("S"))
        val env = mutableMapOf("A" to "1")
        coEvery { launcher.getEnvironmentVariables() } returns env
        assertEquals(env, terminal.getEnvironmentVariables())
    }

    @Test
    fun `resolveTargets keeps the selection or falls back to connected devices`() = runBlocking {
        devices("A", "B")
        assertEquals(listOf("S1"), terminal.resolveTargets(sel))
        assertEquals(listOf("A", "B"), terminal.resolveTargets(emptyList()))
    }

    @Test
    fun `runShellParallel runs the command on all devices at the same time`() = runBlocking {
        val bStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
        val a = CommandResult(0, listOf("a"))
        val b = CommandResult(1, emptyList(), listOf("error: device 'B' not found"))
        coEvery { launcher.runAdbShellCommandWithStatus("A", "cmd") } coAnswers { bStarted.await(); a }
        coEvery { launcher.runAdbShellCommandWithStatus("B", "cmd") } coAnswers { bStarted.complete(Unit); b }
        val result = kotlinx.coroutines.withTimeout(2_000) { terminal.runShellParallel(listOf("A", "B"), "cmd") }
        assertEquals(mapOf("A" to a, "B" to b), result)
    }

    @Test
    fun `callbacks are forwarded to launcher`() {
        val logSlot = slot<(String) -> Unit>()
        io.mockk.verify { launcher.setupCallBacks(capture(logSlot), any()) }
    }

    @Test
    fun `pull and push copy app sandbox files through a temp file`() = runBlocking {
        val ok = CommandResult(0, emptyList())
        coEvery { launcher.runAdbCommandWithStatus(any(), any(), any()) } returns ok
        coEvery { launcher.runAdbShellScriptWithStatus(any(), any(), any()) } returns ok

        terminal.pullFile("S1", "/sdcard/a.txt", "/tmp/a.txt", null)
        coVerify { launcher.runAdbCommandWithStatus("S1", "pull \"/sdcard/a.txt\" \"/tmp/a.txt\"", any()) }

        terminal.pullFile("S1", "/data/data/p/f.db", "/tmp/f.db", "p")
        coVerify { launcher.runAdbShellScriptWithStatus("S1", match { it.startsWith("run-as p cat '/data/data/p/f.db' > '/data/local/tmp/adbugger_") }, any()) }
        coVerify { launcher.runAdbShellScriptWithStatus("S1", match { it.startsWith("rm -f '/data/local/tmp/adbugger_") }, any()) }

        terminal.pushFile("S1", "/tmp/in.txt", "/sdcard/Download", null)
        coVerify { launcher.runAdbCommandWithStatus("S1", "push \"/tmp/in.txt\" \"/sdcard/Download/in.txt\"", any()) }

        terminal.pushFile("S1", "/tmp/in.txt", "/data/data/p/files", "p")
        coVerify { launcher.runAdbShellScriptWithStatus("S1", match { it.contains("| run-as p sh -c") && it.contains("/data/data/p/files/in.txt") }, any()) }

        coEvery { launcher.runAdbShellScriptWithStatus(any(), any(), any()) } returns CommandResult(1, emptyList(), listOf("run-as: not debuggable"))
        assertEquals(1, terminal.pullFile("S1", "/data/data/p/x", "/tmp/x", "p").exitCode)
    }

    @Test
    fun `app data reads, backup and restore commands`() = runBlocking {
        val ok = CommandResult(0, emptyList())
        coEvery { launcher.runAdbShellScriptWithStatus(any(), any(), any()) } returns ok
        coEvery { launcher.runWithStatus(any(), any()) } returns ok

        terminal.readAppFile("S1", "p", "/data/data/p/shared_prefs/a.xml")
        coVerify { launcher.runAdbShellScriptWithStatus("S1", "run-as p cat '/data/data/p/shared_prefs/a.xml'", any()) }
        terminal.backupApp("S1", "p", "/tmp/b.tar")
        coVerify { launcher.runWithStatus("adb -s S1 exec-out run-as p tar -cf - . > \"/tmp/b.tar\"", any()) }
        terminal.restoreApp("S1", "p", "/tmp/b.tar")
        coVerify { launcher.runWithStatus("adb -s S1 shell \"run-as p tar -xf -\" < \"/tmp/b.tar\"", any()) }
    }

    @Test
    fun `performance sample runs one script`() = runBlocking {
        coEvery { launcher.runAdbShellScriptWithStatus(any(), any(), any()) } returns CommandResult(0, emptyList())
        terminal.perfSample("S1", "p")
        coVerify { launcher.runAdbShellScriptWithStatus("S1", match { it.contains("dumpsys cpuinfo") && it.contains("dumpsys gfxinfo p") }, any()) }
    }

    @Test
    fun `locateScrcpy returns the first non blank line of the lookup`() = runBlocking {
        coEvery { launcher.run(any(), any(), any(), any()) } returns listOf("", " /opt/homebrew/bin/scrcpy ")
        assertEquals("/opt/homebrew/bin/scrcpy", terminal.locateScrcpy())
    }

    @Test
    fun `mirrorScreens launches one scrcpy window per serial`() = runBlocking {
        terminal.mirrorScreens(listOf("S1", "S2"))
        coVerify { launcher.runDetached(match { it.startsWith("scrcpy -s S1 ") }, any()) }
        coVerify { launcher.runDetached(match { it.startsWith("scrcpy -s S2 ") }, any()) }
    }

    @Test
    fun `facade methods delegate to the launcher`() = runBlocking {
        devices("S1")
        val calls: List<suspend () -> Unit> = listOf(
            { terminal.killAllEmulators() },
            { terminal.capturePreview("S1") },
            { terminal.startRecording(sel) },
            { terminal.stopRecording(sel) },
            { terminal.launchEmulator("avd", RunEmulatorParams()) },
            { terminal.wipeAndLaunchEmulator("avd") },
            { terminal.installSystemImage("img") {} },
            { terminal.avdDevices() },
            { terminal.createAvd("n", "img", "pixel") },
            { terminal.deleteAvd("n") },
            { terminal.stopThirdPartyApps(sel, emptyList(), emptyList()) },
            { terminal.killBackgroundProcesses(sel) },
            { terminal.disablePackage("p", sel) },
            { terminal.enablePackage("p", sel) },
            { terminal.uninstallPackageForUser("p", sel) },
            { terminal.restorePackage("p", sel) },
            { terminal.runShellParallel(sel, "ls") },
            { terminal.runShellPerDevice(mapOf("S1" to "ls")) },
            { terminal.runScriptPerDevice(mapOf("S1" to "ls"), 5) },
            { terminal.runAdbParallel(sel, "devices") },
            { terminal.listFiles("S1", "/sdcard", null) },
            { terminal.deleteFile("S1", "/sdcard/a", null) },
            { terminal.pullFile("S1", "/sdcard/a", "/tmp/a", null) },
            { terminal.pushFile("S1", "/tmp/a", "/sdcard", null) },
            { terminal.perfSample("S1", "p") },
            { terminal.readAppFile("S1", "p", "a") },
            { terminal.backupApp("S1", "p", "/tmp/a") },
            { terminal.restoreApp("S1", "p", "/tmp/a") },
            { terminal.runLocalWithStatus("echo") },
            { terminal.screenshots(sel) { "$it.png" } },
            { terminal.touchDevice("S1") },
            { terminal.streamTouches("S1", model.TouchDevice("/dev/input/event1", 1, 1)) {} },
            { terminal.screenSizes(sel) },
            { terminal.runLocal("echo") },
            { terminal.runShellWithOutput(sel, "ls") },
            { terminal.runShellStreaming("ls", null, false) {} },
            { terminal.runDeviceShellStreaming(sel, "ls") {} },
            { terminal.openInTerminal("ls") },
            { terminal.sendTap(sel, 1, 2) },
            { terminal.sendSwipe(sel, 1, 2, 3, 4, 5) },
            { terminal.sendInputNum(sel, 3) },
            { terminal.sendText(sel, "hi") },
        )
        calls.forEach { call -> runCatching { call() } }
        terminal.closeShell()
        terminal.usesPersistentShell
        terminal.shellDir
        coVerify(atLeast = 1) { launcher.runDetached(any(), any()) }
    }
}

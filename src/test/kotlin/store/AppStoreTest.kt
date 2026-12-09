package store

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import model.ExtraType
import model.Extras
import model.MacroRunStatus
import model.MacroStep
import model.Package
import model.RunEmulatorParams
import model.TargetInfo
import pref.Pref
import terminal.Terminal
import terminal.process.CommandResult
import ui.navigation.sidebar.MenuItemId
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class, InternalComposeUiApi::class)
class AppStoreTest {
    private val terminal = mockk<Terminal>(relaxed = true)
    private val scope = TestScope()
    private lateinit var store: AppStore
    private val target = TargetInfo("S1", "device")
    private val hotkeys = mockk<utils.GlobalHotkeys>(relaxed = true)
    private var onHotkey: (model.Shortcut) -> Unit = {}

    // Never registers a real native keyboard hook
    private fun newStore(isMac: Boolean = true) =
        AppStore(terminal, scope, isMacHost = isMac, logBatchMs = 0) { onHotkey = it; hotkeys }

    @BeforeTest
    fun setup() {
        Pref.prefs.clear()
        Pref.prefs.node("macros").clear()
        Pref.prefs.node("macroShortcuts").clear()
        Pref.prefs.node("shortcuts").clear()
        Pref.prefs.node("customButtons").clear()
        Pref.prefs.node("intents").clear()
        Pref.prefs.node("profiles").clear()
        store = newStore()
    }

    private fun run(block: suspend TestScope.() -> Unit) = scope.runTest {
        block()
        advanceUntilIdle()
    }

    private fun selectTarget() = store.onTargetClick(target, true)
    private fun selectPackage(name: String = "com.p") = store.onPackageClick(Package(name))
    private val selected get() = store.state.selectedTargetsList
    private val logsList get() = store.state.adbLogs

    private fun key(key: Key, type: KeyEventType = KeyEventType.KeyDown, shift: Boolean = false) =
        KeyEvent(key = key, type = type, isShiftPressed = shift)

    @Test
    fun `install system image refreshes options only after success`() = run {
        val image = "system-images;android-35;google_apis;arm64-v8a"
        coEvery { terminal.installSystemImage(image, any()) } returns 0
        coEvery { terminal.systemImages() } returns listOf(image)
        store.onInstallSystemImage("35", "google_apis", "arm64-v8a")
        advanceUntilIdle()
        assertEquals(listOf(image), store.state.systemImages)
        assertFalse(store.state.isSystemImageInstalling)
        assertTrue(store.state.systemImageInstallStatus.startsWith("Installed"))

        coEvery { terminal.installSystemImage(image, any()) } returns 1
        store.onInstallSystemImage("35", "google_apis", "arm64-v8a")
        advanceUntilIdle()
        assertTrue(store.state.systemImageInstallStatus.contains("failed"))
        coVerify(exactly = 1) { terminal.systemImages() }
    }

    // State and navigation
    @Test
    fun `initial state and simple setters`() {
        assertEquals(MenuItemId.DEVICES, store.state.menuItemSelected)
        store.showPage(MenuItemId.DEVICE_CONTROLS)
        assertEquals(MenuItemId.DEVICE_CONTROLS, store.state.menuItemSelected)
        store.onForwardUserInputToggle(true)
        assertTrue(store.state.isUserForwardInputEnabled)
        store.onChangeAlwaysShowLog(true)
        assertTrue(store.isBottomLogsShown())
        store.showPage(MenuItemId.LOGS)
        assertFalse(store.isBottomLogsShown())
        store.openFilePicker()
        assertTrue(store.state.isFilePickerShown)
    }

    @Test
    fun `launched effect wires callbacks and restores preferences`() = run {
        val logger = slot<(String) -> Unit>()
        val update = slot<(List<TargetInfo>) -> Unit>()
        coEvery { terminal.setupCallBacks(capture(logger), capture(update)) } returns Unit
        coEvery { terminal.devicesInfo() } coAnswers { update.captured(listOf(target, TargetInfo("S2", "device"))) }
        coEvery { terminal.emulators() } returns listOf("Pixel")
        coEvery { terminal.getEnvironmentVariables() } returns mutableMapOf("A" to "1")

        selectTarget()
        selectPackage("com.fav")
        store.addPackageNameToFavorites("com.fav")
        store = newStore()
        store.onLaunchedEffect()
        advanceUntilIdle()

        logger.captured("hello")
        assertEquals(listOf("hello"), logsList)
        assertEquals(listOf("S1"), selected)
        assertEquals(listOf("Pixel"), store.state.emulatorsList)
        assertEquals(mapOf("A" to "1"), store.state.environmentVariables)
        assertEquals(listOf(Package("com.fav")), store.state.favoritePackages)
        assertEquals("com.fav", store.state.selectedPackage)
        assertFalse(store.state.isDevicesLoading)
        store.clearAdbLogs()
        assertEquals(emptyList(), logsList)
        store.onGetEnvironmentVariables()
    }

    @Test
    fun `refreshing devices clears selection when not launched effect`() = run {
        selectTarget()
        store.getDevicesList()
        advanceUntilIdle()
        assertEquals(emptyList(), selected)
    }

    // Targets and packages
    @Test
    fun `target selection`() {
        selectTarget()
        store.onTargetClick(TargetInfo("S2", "device"), true)
        assertEquals(listOf("S1", "S2"), selected)
        store.onTargetClick(target, false)
        assertEquals(listOf("S2"), selected)
        store.onTargetClick(TargetInfo(AppStore.ALL_DEVICES, ""), true)
        assertEquals(emptyList(), selected)
    }

    @Test
    fun `package list requires a target`() = run {
        store.onGetPackageListClick("-3")
        assertEquals(listOf("Can't get packages. No target selected"), logsList)
        coVerify(exactly = 0) { terminal.packages(any(), any()) }
    }

    @Test
    fun `package list loads from first target`() = run {
        coEvery { terminal.packages("S1", "-3") } returns listOf(Package("a"))
        selectTarget()
        store.onTargetClick(TargetInfo("S2", "device"), true)
        store.onGetPackageListClick("-3")
        advanceUntilIdle()
        assertEquals(listOf(Package("a")), store.state.packageList)
        assertFalse(store.state.isPackagesLoading)
        assertEquals(AppStore.PACKAGE_NONE, store.state.selectedPackage)
        assertTrue(logsList.single().startsWith("Multiple target selected"))
    }

    @Test
    fun `favorites add and remove`() {
        store.addPackageNameToFavorites("a")
        store.addPackageNameToFavorites("b")
        assertEquals(listOf(Package("a"), Package("b")), store.state.favoritePackages)
        store.removePackageNamFromFavorites("a")
        assertEquals(listOf(Package("b")), store.state.favoritePackages)
    }

    @Test
    fun `emulators list`() = run {
        coEvery { terminal.emulators() } returns listOf("E")
        store.getEmulatorsListClick()
        advanceUntilIdle()
        assertEquals(listOf("E"), store.state.emulatorsList)
        assertFalse(store.state.isEmulatorsLoading)
    }

    // Package actions
    @Test
    fun `package actions are ignored without a package`() = run {
        store.onOpenClick(); store.onApkPath(); store.onCloseClick(); store.onRestartClick()
        store.onClearDataClick(); store.onClearAndRestartClick(); store.onUninstallClick()
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.openPackage(any(), any()) }
        coVerify(exactly = 0) { terminal.closePackage(any(), any()) }
        coVerify(exactly = 0) { terminal.uninstall(any(), any()) }
    }

    @Test
    fun `package actions call terminal`() = run {
        selectTarget(); selectPackage()
        val t = listOf("S1")
        store.onOpenClick(); store.onApkPath(); store.onCloseClick(); store.onClearDataClick(); store.onUninstallClick()
        advanceUntilIdle()
        coVerify { terminal.openPackage("com.p", t) }
        coVerify { terminal.getApkPath("com.p", t) }
        coVerify { terminal.closePackage("com.p", t) }
        coVerify { terminal.clearData("com.p", t) }
        coVerify { terminal.uninstall("com.p", t) }
    }

    @Test
    fun `restart and clear and restart sequences`() = run {
        selectTarget(); selectPackage()
        val t = listOf("S1")
        store.onRestartClick()
        advanceUntilIdle()
        coVerifyOrder { terminal.closePackage("com.p", t); terminal.openPackage("com.p", t) }
        store.onClearAndRestartClick()
        advanceUntilIdle()
        coVerifyOrder { terminal.closePackage("com.p", t); terminal.clearData("com.p", t); terminal.openPackage("com.p", t) }
    }

    @Test
    fun `emulator actions`() = run {
        store.onLaunchEmulatorClick("E", RunEmulatorParams())
        store.onWipeAndLaunch("E")
        store.onKillEmulatorClick("S1")
        store.onKillAllEmulatorClick()
        advanceUntilIdle()
        coVerify { terminal.launchEmulator("E", RunEmulatorParams()) }
        coVerify { terminal.wipeAndLaunchEmulator("E") }
        coVerify { terminal.killEmulatorBySerial("S1") }
        coVerify { terminal.killAllEmulators() }
    }

    // Input and navigation buttons
    @Test
    fun `button actions call terminal with selected targets`() = run {
        selectTarget()
        val t = listOf("S1")
        store.onHomeClick(); store.onSettingsClick(); store.onRecentClick(); store.onBackClick()
        store.onTabClick(); store.onEnterClick(); store.onPowerClick(); store.onSnapClick()
        store.onDayClick(); store.onNightClick(); store.onUpClick(); store.onDownClick()
        store.onLeftClick(); store.onRightClick(); store.onBackSpaceClick()
        store.onSendTextClick("hi"); store.onSendInputClick(5); store.onNumberClick(2); store.onLetterClick("B")
        advanceUntilIdle()
        coVerify {
            terminal.showHome(t); terminal.showSettings(t); terminal.showRecentApps(t); terminal.pressBack(t)
            terminal.pressTab(t); terminal.pressEnter(t); terminal.pressPower(t); terminal.takeSnapshot(t, any())
            terminal.setDarkModeOff(t); terminal.setDarkModeOn(t); terminal.pressUp(t); terminal.pressDown(t)
            terminal.pressLeft(t); terminal.pressRight(t); terminal.pressDelete(t)
            terminal.sendText(t, "hi"); terminal.sendInput(t, 5); terminal.sendInputNum(t, 2); terminal.sendInput(t, 30)
        }
    }

    @Test
    fun `settings buttons call terminal`() = run {
        selectTarget()
        val t = listOf("S1")
        store.setProxy("h:1"); store.removeProxy(); store.getProxy()
        store.onAirplaneOn(); store.onAirplaneOff(); store.onWifiOn(); store.onWifiOff()
        store.onGpsOn(); store.onGpsOff()
        store.onRotationAutoTurnOn(); store.onRotationAutoTurnOff(); store.onRotationLandscape()
        store.onRotationPortrait(); store.onRotationPortraitUpSideDown(); store.onRotationLandscapeUpSideDow()
        store.scaleFontTo(1.5); store.setDensity(300); store.setSize("1x1")
        store.onGetDeviceIp()
        advanceUntilIdle()
        coVerify {
            terminal.setProxy("h:1", t); terminal.removeProxy(t); terminal.getProxy(t)
            terminal.onAirplaneOn(t); terminal.onAirplaneOff(t); terminal.onWifiOn(t); terminal.onWifiOff(t)
            terminal.onGpsOn(t); terminal.onGpsOff(t)
            terminal.onRotationAutoTurnOn(t); terminal.onRotationAutoTurnOff(t); terminal.onRotationLandscape(t)
            terminal.onRotationPortrait(t); terminal.onRotationPortraitUpSideDown(t); terminal.onRotationLandscapeUpSideDow(t)
            terminal.changeFontSize(1.5, t); terminal.changeDisplayDensity(300, t); terminal.changeDisplaySize("1x1", t)
            terminal.getDeviceIp(t)
        }
    }

    @Test
    fun `adb connection buttons call terminal`() = run {
        selectTarget()
        val t = listOf("S1")
        store.onStartServer(); store.onKillServer(); store.onAdbUsb(); store.onAdbTcpIp("5555")
        store.onDisconnectAll(); store.onAdbConnect("i", "p"); store.onAdbDisconnect("i", "p"); store.onAdbPair("i", "p", "c")
        advanceUntilIdle()
        coVerify {
            terminal.startAdbServer(); terminal.killAdbServer(); terminal.adbUsb(t); terminal.adbTcpIp("5555", t)
            terminal.disconnectAll(); terminal.adbConnect("i", "p"); terminal.adbDisconnect("i", "p"); terminal.adbPair("i", "p", "c")
        }
    }

    // Key events
    @Test
    fun `key events are ignored unless forwarding is enabled and key is down`() {
        assertFalse(store.onKeyEvent(key(Key.A)))
        store.onForwardUserInputToggle(true)
        assertFalse(store.onKeyEvent(key(Key.A, KeyEventType.KeyUp)))
    }

    @Test
    fun `key events forward key codes text or are unhandled`() = run {
        selectTarget()
        store.onForwardUserInputToggle(true)
        assertTrue(store.onKeyEvent(key(Key.Enter)))
        assertTrue(store.onKeyEvent(key(Key.A, shift = true)))
        assertFalse(store.onKeyEvent(key(Key.Escape)))
        advanceUntilIdle()
        coVerify { terminal.sendInput(listOf("S1"), 66) }
        coVerify { terminal.sendText(listOf("S1"), "A") }
        assertTrue(logsList.single().startsWith("Ket not handled"))
    }

    // Ports and permissions
    @Test
    fun `port actions`() = run {
        selectTarget()
        store.onAdbReverse(1, 2); store.onAdbForward(3, 4)
        store.onAdbReverse(null, 2); store.onAdbForward(3, null)
        store.onAdbReverseList(); store.onAdbForwardList(); store.onAdbReverseClear(); store.onAdbForwardClear()
        advanceUntilIdle()
        coVerify(exactly = 1) { terminal.reversePort(any(), any()) }
        coVerify(exactly = 1) { terminal.forwardPort(any(), any()) }
        coVerify { terminal.reversePort(1, 2); terminal.forwardPort(3, 4) }
        val t = listOf("S1")
        coVerify { terminal.reverseList(t); terminal.forwardList(t); terminal.reverseListClear(t); terminal.forwardListClear(t) }
    }

    @Test
    fun `permission actions`() = run {
        selectTarget(); selectPackage()
        store.onAddPermission("CAMERA"); store.onRemovePermission("CAMERA"); store.onRemoveAllPermissions()
        advanceUntilIdle()
        val t = listOf("S1")
        coVerify { terminal.addPermission(t, "CAMERA", "com.p"); terminal.removePermission(t, "CAMERA", "com.p") }
        coVerify { terminal.removeAllPermissions(t, "com.p") }
    }

    @Test
    fun `get permissions validates selection`() = run {
        store.onGetPermissions()
        selectTarget()
        store.onGetPermissions()
        assertEquals(
            listOf("Please select only one target to get it permissions", "Please select a package to get it permissions"),
            logsList
        )
    }

    @Test
    fun `get permissions stores result`() = run {
        selectTarget(); selectPackage()
        coEvery { terminal.getPermissions(listOf("S1"), "com.p") } returns listOf("perm")
        store.onGetPermissions()
        advanceUntilIdle()
        assertEquals(listOf("perm"), store.state.permissions)
    }

    // File picker
    @Test
    fun `file picker result`() = run {
        selectTarget()
        store.openFilePicker()
        store.onFilePickerResult(null, "a.apk")
        assertFalse(store.state.isFilePickerShown)
        store.onFilePickerResult("/d/", "")
        assertEquals(listOf("File not picked", "File not picked"), logsList)
        store.onFilePickerResult("/d/", "a.apk")
        advanceUntilIdle()
        coVerify { terminal.installApk("/d/a.apk", listOf("S1")) }
        assertEquals("File picked: /d/a.apk", logsList.last())
    }

    // Logcat
    @Test
    fun `logcat requires a single target`() {
        store.startStopLogcat("b", "f", "V", "")
        store.onListenForActivities()
        store.clearTargetLogcatLogs()
        store.saveLogcatLogsToDesktop()
        store.saveBugreport()
        store.onGetDeviceProps()
        store.onGetDeviceFeatures()
        assertEquals(7, logsList.size)
        assertFalse(store.state.isLogcatRunning)
    }

    @Test
    fun `logcat start collect and stop`() = run {
        selectTarget()
        coEvery { terminal.logcat("S1", "b", "f", "V", "t", any()) } coAnswers {
            arg<(String) -> Unit>(5).invoke("line1")
            arg<(String) -> Unit>(5).invoke("line2")
        }
        store.startStopLogcat("b", "f", "V", "t")
        advanceUntilIdle()
        assertTrue(store.state.isLogcatRunning)
        assertEquals(listOf("line1", "line2"), store.state.logcatLogs)
        store.startStopLogcat("b", "f", "V", "t")
        assertFalse(store.state.isLogcatRunning)
        assertEquals("Stopping logcat", logsList.last())
        store.clearLocalLogcatLogs()
        assertEquals(emptyList(), store.state.logcatLogs)
    }

    @Test
    fun `listen for activities converts matching lines`() = run {
        selectTarget()
        coEvery { terminal.listenForActivities("S1", any()) } coAnswers {
            secondArg<(String) -> Unit>().invoke("START {act=a.MAIN flg=0x1 cmp=com.a/.B x}")
            secondArg<(String) -> Unit>().invoke("unrelated")
        }
        store.onListenForActivities()
        advanceUntilIdle()
        assertTrue(store.state.isLogcatActivitiesRunning)
        assertEquals(listOf("adb shell am start -a 'a.MAIN' -n 'com.a/.B'"), store.state.logcatLogs)
        store.onListenForActivities()
        assertEquals("Logcat activities already running", logsList.last())
        store.stopLogcatActivities()
        assertFalse(store.state.isLogcatActivitiesRunning)
    }

    @Test
    fun `logcat device actions`() = run {
        selectTarget()
        store.clearTargetLogcatLogs(); store.saveLogcatLogsToDesktop(); store.saveBugreport()
        advanceUntilIdle()
        coVerify { terminal.clearLogcat("S1"); terminal.saveLogcatToDesktop("S1"); terminal.saveBugReport("S1") }
    }

    // Device info
    @Test
    fun `device props and features`() = run {
        selectTarget()
        coEvery { terminal.getDeviceProps("S1") } returns listOf("p1")
        coEvery { terminal.getDeviceFeatures("S1") } returns listOf("feature:b", " feature:a ", "")
        store.onGetDeviceProps()
        store.onGetDeviceFeatures()
        advanceUntilIdle()
        assertEquals(listOf("p1"), store.state.deviceProps)
        assertEquals(listOf("a", "b"), store.state.deviceFeatures)
    }

    @Test
    fun `access checks`() = run {
        coEvery { terminal.checkPlatformTools() } returns listOf("Android Debug Bridge version 1")
        coEvery { terminal.checkEmulators() } returns emptyList()
        store.checkPlatformTools(); store.checkEmulators()
        advanceUntilIdle()
        assertEquals(Status.OK, store.state.isAdbAccessOk)
        assertEquals(Status.FAIL, store.state.isEmulatorAccessOk)
        coEvery { terminal.checkEmulators() } returns listOf("Android emulator version 1")
        store.checkEmulators()
        advanceUntilIdle()
        assertEquals(Status.OK, store.state.isEmulatorAccessOk)
    }

    // Launch with extras and deep links
    @Test
    fun `extras add validate and delete`() {
        store.addExtra(" ", "v", "string")
        store.addExtra("k", "", "string")
        assertEquals(2, logsList.size)
        store.addExtra("k", "v", "int")
        store.addExtra("k2", "v2", "boolean")
        assertEquals(listOf(Extras("k", "v", ExtraType.INT), Extras("k2", "v2", ExtraType.BOOLEAN)), store.state.launchExtras)
        store.onExtraDeleteClick("k")
        assertEquals(listOf(Extras("k2", "v2", ExtraType.BOOLEAN)), store.state.launchExtras)
    }

    @Test
    fun `test launch and activities need a package`() = run {
        store.testLaunch("a")
        store.onGetPackageActivities()
        store.onOpenDeepLink("u")
        assertEquals(3, logsList.size)
        selectTarget(); selectPackage()
        store.addExtra("k", "v", "string")
        store.testLaunch("p/.A")
        store.onGetPackageActivities()
        store.onOpenDeepLink("http://x")
        advanceUntilIdle()
        coVerify { terminal.testLaunch(listOf("S1"), "p/.A", listOf(Extras("k", "v", ExtraType.STRING))) }
        coVerify { terminal.getPackageActivities(listOf("S1"), "com.p") }
        coVerify { terminal.openDeepLink(listOf("S1"), "http://x", "com.p") }
    }

    @Test
    fun `macro records commands and delays, saves and plays`() = run {
        selectTarget()
        store.onMacroRecordToggle()
        store.onBackClick()
        store.addMacroDelay(250)
        store.onTapClick(1, 2)
        store.onMacroRecordToggle()
        assertEquals(
            listOf(
                model.MacroStep.Command("input keyevent 4"),
                model.MacroStep.Delay(250),
                model.MacroStep.Command("input tap 1 2"),
            ),
            store.state.macroSteps
        )
        store.saveMacro("m1")
        assertEquals(listOf("m1"), store.state.macros.map { it.name })
        coEvery { terminal.resolveTargets(listOf("S1")) } returns listOf("S1")
        store.playMacro(store.state.macroSteps)
        advanceUntilIdle()
        // Once when recording starts (screen size) and once for the run, not once per step
        coVerify(exactly = 2) { terminal.resolveTargets(any()) }
        coVerify { terminal.runShellParallel(listOf("S1"), "input tap 1 2") }
        assertFalse(store.state.isMacroPlaying)
        store.deleteMacro("m1")
        assertTrue(store.state.macros.isEmpty())
    }

    @Test
    fun `macro with independent timelines replays steps per device`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        store.setMacroIndependentTimelines(true)
        store.playMacro(listOf(model.MacroStep.Command("input keyevent 4"), model.MacroStep.Delay(100)))
        advanceUntilIdle()
        coVerify { terminal.runShellParallel(listOf("A"), "input keyevent 4") }
        coVerify { terminal.runShellParallel(listOf("B"), "input keyevent 4") }
        coVerify(exactly = 0) { terminal.runShellParallel(listOf("A", "B"), any()) }
        assertFalse(store.state.isMacroPlaying)
        assertTrue(newStore().state.isMacroIndependentTimelines)
    }

    private fun macroResults(vararg results: Pair<String, Int>) =
        results.associate { (serial, code) -> serial to CommandResult(code, listOf("out $serial")) }

    @Test
    fun `macro run reports per device results and keeps going without stop on error`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.runShellParallel(listOf("A", "B"), "first") } returns macroResults("A" to 0, "B" to 1)
        coEvery { terminal.runShellParallel(listOf("A", "B"), "second") } returns
            mapOf("A" to CommandResult(0, listOf("later A")), "B" to CommandResult(0, listOf("later B")))
        store.playMacro(listOf(model.MacroStep.Command("first"), model.MacroStep.Command("second")))
        advanceUntilIdle()
        val results = store.state.macroRunResults.associateBy { it.serial }
        assertEquals(model.MacroRunStatus.PASSED, results.getValue("A").status)
        assertEquals(model.MacroRunStatus.FAILED, results.getValue("B").status)
        assertEquals(0, results.getValue("B").failedStepIndex)
        assertEquals(listOf("out B"), results.getValue("B").lastOutput)
        assertEquals(listOf("later A"), results.getValue("A").lastOutput)
        assertTrue(store.state.adbLogs.any { "step 1 failed on B" in it })
    }

    @Test
    fun `macro records package actions`() = run {
        selectTarget()
        store.onPackageClick(model.Package("com.example.app"))
        store.onMacroRecordToggle()
        store.onOpenClick()
        store.onCloseClick()
        store.onMacroRecordToggle()
        assertEquals(
            listOf(model.MacroStep.LaunchApp("com.example.app"), model.MacroStep.StopApp("com.example.app")),
            store.state.macroSteps
        )
    }

    @Test
    fun `recorded taps are saved as screen fractions and replayed per device resolution`() = run {
        store.onMacroRecordToggle()
        store.onTapClick(540, 1200, model.ScreenSize(1080, 2400))
        store.onMacroRecordToggle()
        val tap = store.state.macroSteps.single() as model.MacroStep.Tap
        assertEquals("input tap 540 1200", tap.shellCommand(model.ScreenSize(1080, 2400)))

        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.screenSizes(listOf("A", "B")) } returns
            mapOf("A" to model.ScreenSize(2160, 4800), "B" to null)
        coEvery { terminal.runShellPerDevice(mapOf("A" to "input tap 1081 2400")) } returns
            mapOf("A" to CommandResult(0, emptyList()))
        store.playMacro(listOf(tap))
        advanceUntilIdle()
        coVerify { terminal.runShellPerDevice(mapOf("A" to "input tap 1081 2400")) }
        val results = store.state.macroRunResults.associateBy { it.serial }
        assertEquals(model.MacroRunStatus.PASSED, results.getValue("A").status)
        assertEquals(model.MacroRunStatus.FAILED, results.getValue("B").status)
    }

    @Test
    fun `macro with stop on error skips the remaining steps on the failing device only`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.runShellParallel(listOf("A", "B"), "first") } returns macroResults("A" to 0, "B" to 1)
        coEvery { terminal.runShellParallel(listOf("A"), "second") } returns macroResults("A" to 0)
        store.setMacroStopOnError(true)
        store.playMacro(listOf(model.MacroStep.Command("first"), model.MacroStep.Command("second")))
        advanceUntilIdle()
        coVerify { terminal.runShellParallel(listOf("A"), "second") }
        coVerify(exactly = 0) { terminal.runShellParallel(listOf("A", "B"), "second") }
        assertEquals(
            listOf(model.MacroRunStatus.PASSED, model.MacroRunStatus.FAILED),
            store.state.macroRunResults.map { it.status }
        )
    }

    @Test
    fun `stopping a macro marks unfinished devices as stopped`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A")
        store.playMacro(listOf(model.MacroStep.Delay(10_000), model.MacroStep.Command("x")))
        runCurrent()
        store.stopMacro()
        advanceUntilIdle()
        assertEquals(listOf(model.MacroRunStatus.STOPPED), store.state.macroRunResults.map { it.status })
        assertFalse(store.state.isMacroPlaying)
    }

    @Test
    fun `macro is not played when no device is connected`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns emptyList()
        store.playMacro(listOf(model.MacroStep.Command("input keyevent 4")))
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.runShellParallel(any(), any()) }
        assertFalse(store.state.isMacroPlaying)
        assertTrue(store.state.adbLogs.any { "no device connected" in it })
    }

    @Test
    fun `macro steps can be added, edited and reordered after recording`() = run {
        selectTarget()
        store.addMacroCommand("  input keyevent 4 ")
        store.addMacroCommand(" ")
        store.addMacroDelay(100)
        store.updateMacroStep(1, model.MacroStep.Delay(300))
        store.updateMacroStep(0, model.MacroStep.Command(" "))
        store.moveMacroStep(1, 0)
        assertEquals(
            listOf(model.MacroStep.Delay(300), model.MacroStep.Command("input keyevent 4")),
            store.state.macroSteps
        )
        assertEquals(
            "sleep 0.3; adb -s S1 shell input keyevent 4",
            store.macroCliCommand(store.state.macroSteps)
        )
    }

    @Test
    fun `macro runs host adb, computer, app and screenshot steps on every device`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.runAdbParallel(listOf("A", "B"), "install a.apk") } returns macroResults("A" to 0, "B" to 0)
        coEvery { terminal.runLocalWithStatus("make") } returns CommandResult(1, emptyList(), listOf("boom"))
        coEvery { terminal.runShellParallel(listOf("A", "B"), any()) } returns macroResults("A" to 0, "B" to 0)
        coEvery { terminal.screenshots(listOf("A", "B"), any()) } returns macroResults("A" to 0, "B" to 0)
        assertFalse(store.addMacroStep(model.MacroStepType.LAUNCH_APP, " "))
        assertTrue(store.addMacroStep(model.MacroStepType.ADB, "install a.apk"))
        store.addMacroStep(model.MacroStepType.LOCAL, "make")
        store.addMacroStep(model.MacroStepType.LAUNCH_APP, "com.p")
        store.addMacroStep(model.MacroStepType.SCREENSHOT, "")
        store.playMacro(store.state.macroSteps)
        advanceUntilIdle()
        coVerify { terminal.runShellParallel(listOf("A", "B"), "monkey -p com.p -c android.intent.category.LAUNCHER 1") }
        coVerify { terminal.screenshots(listOf("A", "B"), any()) }
        // The computer command fails once, which fails the step on every device
        assertEquals(listOf(1, 1), store.state.macroRunResults.map { it.failedStepIndex })
        assertEquals(listOf("boom"), store.state.macroRunResults.first().lastOutput)
    }

    @Test
    fun `macro variables ask for text, need a package and run serial steps per device`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.runShellParallel(any(), any()) } answers { macroResults(*firstArg<List<String>>().map { it to 0 }.toTypedArray()) }
        val steps = listOf(MacroStep.Command("am start \${package} \${serial} \${text:Msg}"))
        store.playMacro(steps)
        assertEquals(listOf("Msg"), store.state.macroPrompt?.labels)
        assertFalse(store.state.isMacroPlaying)
        store.answerMacroPrompt(mapOf("Msg" to "hi"))
        advanceUntilIdle()
        // No package selected: the run does not start
        assertTrue(logsList.any { "select a package" in it })
        coVerify(exactly = 0) { terminal.resolveTargets(any()) }

        selectPackage("com.p")
        store.playMacro(steps)
        store.answerMacroPrompt(mapOf("Msg" to "hi"))
        advanceUntilIdle()
        coVerify { terminal.runShellParallel(listOf("A"), "am start com.p A hi") }
        coVerify { terminal.runShellParallel(listOf("B"), "am start com.p B hi") }
        assertEquals(listOf(MacroRunStatus.PASSED, MacroRunStatus.PASSED), store.state.macroRunResults.map { it.status })

        store.playMacro(steps)
        store.answerMacroPrompt(null)
        assertEquals(null, store.state.macroPrompt)
    }

    @Test
    fun `macro wait runs a device script with a host timeout and fails on timeout`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.runScriptPerDevice(any(), 25) } returns mapOf(
            "A" to CommandResult(0, emptyList(), emptyList()),
            "B" to CommandResult(1, listOf("No \"Home\" on screen within 10 s"), emptyList()),
        )
        val wait = MacroStep.Wait(MacroStep.Condition.UI, "Home")
        store.playMacro(listOf(wait))
        advanceUntilIdle()
        val script = model.MacroChecks.script(wait)!!
        coVerify { terminal.runScriptPerDevice(mapOf("A" to script, "B" to script), 25) }
        assertEquals(listOf(MacroRunStatus.PASSED, MacroRunStatus.FAILED), store.state.macroRunResults.map { it.status })
        assertEquals(listOf("No \"Home\" on screen within 10 s"), store.state.macroRunResults[1].lastOutput)
    }

    @Test
    fun `macro log assertion marks the run start on each device first`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A")
        coEvery { terminal.runScriptPerDevice(any(), any()) } returns mapOf("A" to CommandResult(0, emptyList(), emptyList()))
        val check = MacroStep.Assert(MacroStep.Condition.LOG, "FATAL")
        store.playMacro(listOf(check))
        advanceUntilIdle()
        coVerifyOrder {
            terminal.runScriptPerDevice(mapOf("A" to model.MacroChecks.MARK_START), 30)
            terminal.runScriptPerDevice(mapOf("A" to model.MacroChecks.script(check)!!), 30)
        }
        assertEquals(MacroRunStatus.PASSED, store.state.macroRunResults.single().status)
    }

    @Test
    fun `macro repeats the given number of runs with waits scaled by speed`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.runShellParallel(any(), "x") } returns macroResults("A" to 0, "B" to 0)
        store.setMacroPlayOptions(model.MacroPlayOptions(repeat = 3, speed = 2f))
        val start = currentTime
        store.playMacro(listOf(model.MacroStep.Command("x"), model.MacroStep.Delay(1000)))
        advanceUntilIdle()
        coVerify(exactly = 3) { terminal.runShellParallel(listOf("A", "B"), "x") }
        assertEquals(1500, currentTime - start)
        assertEquals(listOf(3, 3), store.state.macroRunResults.map { it.runs })
        assertEquals(listOf(model.MacroRunStatus.PASSED, model.MacroRunStatus.PASSED), store.state.macroRunResults.map { it.status })
        assertEquals(model.MacroPlayOptions(3, 2f), newStore().state.macroPlayOptions)
    }

    @Test
    fun `macro repeat stops a failing device with stop on error and records the failing run`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.runShellParallel(listOf("A", "B"), "x") } returns macroResults("A" to 0, "B" to 0) andThen
            macroResults("A" to 0, "B" to 1)
        coEvery { terminal.runShellParallel(listOf("A"), "x") } returns macroResults("A" to 0)
        store.setMacroStopOnError(true)
        store.setMacroPlayOptions(model.MacroPlayOptions(repeat = 3))
        store.playMacro(listOf(model.MacroStep.Command("x")))
        advanceUntilIdle()
        val results = store.state.macroRunResults.associateBy { it.serial }
        assertEquals(3, results.getValue("A").runs)
        assertEquals(model.MacroRunStatus.FAILED, results.getValue("B").status)
        assertEquals(1, results.getValue("B").runs)
        assertEquals(2, results.getValue("B").failedRun)
    }

    @Test
    fun `macro loop runs until stopped`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A")
        coEvery { terminal.runShellParallel(listOf("A"), "x") } returns macroResults("A" to 0)
        store.setMacroPlayOptions(model.MacroPlayOptions(repeat = 0))
        store.playMacro(listOf(model.MacroStep.Command("x"), model.MacroStep.Delay(1000)))
        advanceTimeBy(4500)
        store.stopMacro()
        advanceUntilIdle()
        assertEquals(4, store.state.macroRunResults.single().runs)
        assertEquals(model.MacroRunStatus.STOPPED, store.state.macroRunResults.single().status)
        assertFalse(store.state.isMacroPlaying)
    }

    @Test
    fun `macro step plays a saved macro inline and reports failures at the calling step`() = run {
        store.addMacroStep(model.MacroStepType.SHELL, "inner")
        store.saveMacro("login")
        store.clearMacroSteps()
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A")
        coEvery { terminal.runShellParallel(listOf("A"), "first") } returns macroResults("A" to 0)
        coEvery { terminal.runShellParallel(listOf("A"), "inner") } returns macroResults("A" to 1)
        store.playMacro(listOf(MacroStep.Command("first"), MacroStep.RunMacro("login")))
        advanceUntilIdle()
        coVerify { terminal.runShellParallel(listOf("A"), "inner") }
        assertEquals(1, store.state.macroRunResults.single().failedStepIndex)
        selectTarget()
        assertEquals(
            "adb -s S1 shell first; adb -s S1 shell inner",
            store.macroCliCommand(listOf(MacroStep.Command("first"), MacroStep.RunMacro("login")))
        )
    }

    @Test
    fun `macro calling itself or a missing macro is not played`() = run {
        store.addMacroStep(model.MacroStepType.RUN_MACRO, "b")
        store.saveMacro("a")
        store.clearMacroSteps()
        store.addMacroStep(model.MacroStepType.RUN_MACRO, "a")
        store.saveMacro("b")
        store.playMacro(store.state.macros.first { it.name == "a" }.steps)
        store.playMacro(listOf(MacroStep.RunMacro("nope")))
        advanceUntilIdle()
        assertFalse(store.state.isMacroPlaying)
        coVerify(exactly = 0) { terminal.resolveTargets(any()) }
        assertTrue(store.state.adbLogs.any { "Macro cycle: b > a > b" in it })
        assertTrue(store.state.adbLogs.any { "Macro \"nope\" not found" in it })
        assertNull(store.macroCliCommand(listOf(MacroStep.RunMacro("nope"))))
    }

    @Test
    fun `recording with device touches streams getevent from the first target`() = run {
        val device = model.TouchDevice("/dev/input/event3", 1079, 2399)
        store.setMacroRecordTouches(true)
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A", "B")
        coEvery { terminal.touchDevice("A") } returns device
        coEvery { terminal.streamTouches("A", device, any()) } answers {
            val onLine = thirdArg<(String) -> Unit>()
            listOf(
                "[  1.000000] EV_ABS ABS_MT_TRACKING_ID 00000001",
                "[  1.000000] EV_ABS ABS_MT_POSITION_X 0000021b",
                "[  1.000000] EV_ABS ABS_MT_POSITION_Y 000004af",
                "[  1.050000] EV_ABS ABS_MT_TRACKING_ID ffffffff",
            ).forEach(onLine)
        }
        store.onMacroRecordToggle()
        advanceUntilIdle()
        assertEquals(listOf(MacroStep.Tap(4995, 4998)), store.state.macroSteps)
        store.onMacroRecordToggle()
        assertTrue(newStore().state.isMacroRecordTouches)

        store.setMacroRecordTouches(false)
        store.onMacroRecordToggle()
        advanceUntilIdle()
        store.onMacroRecordToggle()
        coVerify(exactly = 1) { terminal.streamTouches(any(), any(), any()) }
    }

    @Test
    fun `macro shortcut is saved, kept on resave, checked for clashes and plays the macro`() = run {
        val ctrlM = model.Shortcut(ctrl = true, key = "M")
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("A")
        store.addMacroStep(model.MacroStepType.SHELL, "input keyevent 4")
        store.saveMacro("one")
        store.saveMacro("two")
        store.setMacroShortcut("one", ctrlM)
        store.saveMacro("one")
        assertEquals(ctrlM, pref.ShortcutStore().loadAll().entries.first { it.value == model.ShortcutAction.Macro("one") }.key)
        io.mockk.verify { hotkeys.update(match { ctrlM in it }, any()) }

        store.setMacroShortcut("two", ctrlM)
        assertNull(store.state.macros.first { it.name == "two" }.shortcut)
        assertTrue(logsList.any { "already used by macro 'one'" in it })
        store.saveCustomButton(model.CustomButton("b", model.CustomButtonType.ADB_SHELL, "true", ctrlM))
        assertTrue(store.state.customButtons.none { it.name == "b" })

        onHotkey(ctrlM)
        advanceUntilIdle()
        coVerify { terminal.runShellParallel(listOf("A"), "input keyevent 4") }

        store.deleteMacro("one")
        store.saveMacro("one")
        assertNull(store.state.macros.first { it.name == "one" }.shortcut)
    }

    @Test
    fun `legacy shortcuts are migrated and a renamed button keeps its shortcut`() = run {
        val f5 = model.Shortcut(alt = true, key = "F5")
        val f6 = model.Shortcut(alt = true, key = "F6")
        Pref.prefs.node("customButtons").put("old", "ADB_SHELL|Ctrl+B|true")
        Pref.prefs.node("macroShortcuts").put("mac", "Alt+F5")
        pref.MacroStore().save(model.Macro("mac", listOf(MacroStep.Command("true"))))
        store = newStore()
        store.onLaunchedEffect()
        assertEquals(model.ShortcutAction.CustomButton("old"), store.state.shortcuts[model.Shortcut(ctrl = true, key = "B")])
        assertEquals(f5, store.state.macros.single { it.name == "mac" }.shortcut)
        assertEquals(0, Pref.prefs.node("macroShortcuts").keys().size)
        assertTrue(Pref.prefs.node("customButtons").get("old", "").startsWith("ADB_SHELL||"))

        val renamed = store.state.customButtons.first { it.name == "old" }.copy(name = "new", shortcut = model.Shortcut(ctrl = true, key = "B"))
        store.saveCustomButton(renamed, replacedName = "old")
        assertEquals(model.ShortcutAction.CustomButton("new"), store.state.shortcuts[model.Shortcut(ctrl = true, key = "B")])
        assertTrue(store.assignShortcut(model.ShortcutAction.BuiltIn("X"), f6))
        assertFalse(store.assignShortcut(model.ShortcutAction.Macro("mac"), f6))
        store.deleteMacro("mac"); store.deleteCustomButton("new")
        assertEquals(setOf(f6), store.state.shortcuts.keys)
    }

    @Test
    fun `built in actions run from shortcuts, toggles alternate and the clipboard is used`() = run {
        selectTarget()
        val ctrlB = model.Shortcut(ctrl = true, key = "B")
        assertTrue(store.assignShortcut(model.BuiltInAction.BACK.action(), ctrlB))
        onHotkey(ctrlB)
        advanceUntilIdle()
        coVerify { terminal.pressBack(listOf("S1")) }

        store.clipboardReader = { "hello" }
        store.runBuiltInAction(model.BuiltInAction.TYPE_CLIPBOARD_TEXT)
        advanceUntilIdle()
        coVerify { terminal.sendText(listOf("S1"), "hello") }

        store.runBuiltInAction(model.BuiltInAction.TOGGLE_DARK_MODE)
        store.runBuiltInAction(model.BuiltInAction.TOGGLE_DARK_MODE)
        advanceUntilIdle()
        coVerifyOrder {
            terminal.setDarkModeOn(listOf("S1"))
            terminal.setDarkModeOff(listOf("S1"))
        }

        store.clipboardReader = { null }
        store.runBuiltInAction(model.BuiltInAction.TYPE_CLIPBOARD_TEXT)
        assertTrue(logsList.any { "clipboard has no text" in it })

        coEvery { terminal.resolveTargets(listOf("S1")) } returns listOf("S1")
        coEvery { terminal.createBugReport("S1", null, false, any()) } returns CommandResult(0, listOf("/d/b.zip"))
        store.runBuiltInAction(model.BuiltInAction.BUG_REPORT_BUNDLE)
        advanceUntilIdle()
        assertTrue(logsList.any { "Bug report saved to /d/b.zip" in it })

        store.runBuiltInAction(model.BuiltInAction.TOGGLE_WINDOW)
        assertEquals(1, store.state.windowToggleCount)
        store.assignShortcut(model.BuiltInAction.BACK.action(), null)
    }

    @Test
    fun `shortcuts export, clear all and import skip taken or unknown entries`() = run {
        val f7 = model.Shortcut(alt = true, key = "F7")
        val f8 = model.Shortcut(alt = true, key = "F8")
        store.assignShortcut(model.BuiltInAction.HOME.action(), f7)
        val file = kotlin.io.path.createTempFile().toFile()
        store.exportShortcuts(file.path)
        store.resetShortcuts()
        assertTrue(store.state.shortcuts.isEmpty())
        store.assignShortcut(model.BuiltInAction.BACK.action(), f7)
        file.appendText("macro:ghost\tAlt+F8\n")
        store.importShortcuts(file.path)
        assertEquals(mapOf<model.Shortcut, model.ShortcutAction>(f7 to model.BuiltInAction.BACK.action()), store.state.shortcuts)
        assertTrue(logsList.any { "used by action 'BACK'" in it })
        assertTrue(logsList.any { "macro 'ghost'" in it })
        store.resetShortcuts()
        file.delete()
    }

    @Test
    fun `shortcuts notify through the tray only while the window is not active`() = run {
        selectTarget()
        val ctrlB = model.Shortcut(ctrl = true, key = "B")
        store.assignShortcut(model.BuiltInAction.BACK.action(), ctrlB)
        onHotkey(ctrlB)
        assertNull(store.state.trayNotice)

        store.setWindowActive(false)
        onHotkey(ctrlB)
        assertEquals("Back", store.state.trayNotice?.title)
        assertFalse(store.state.trayNotice!!.isError)
        store.clearTrayNotice()

        store.assignShortcut(model.BuiltInAction.OPEN_DEEP_LINK_FROM_CLIPBOARD.action(), model.Shortcut(ctrl = true, key = "L"))
        store.clipboardReader = { "" }
        onHotkey(model.Shortcut(ctrl = true, key = "L"))
        assertTrue(store.state.trayNotice!!.isError)
        store.setWindowActive(true)
        store.resetShortcuts()
    }

    @Test
    fun `macros export selected and import`() = run {
        store.onMacroRecordToggle(); store.onBackClick(); store.onMacroRecordToggle()
        store.saveMacro("one")
        store.onTapClick(1, 2); store.onMacroRecordToggle(); store.onHomeClick(); store.onMacroRecordToggle()
        store.saveMacro("two")
        val file = kotlin.io.path.createTempFile().toFile()
        store.exportMacros(setOf("two"), file.path)
        store.deleteMacro("one"); store.deleteMacro("two")
        store.importMacros(file.path)
        assertEquals(listOf("two"), store.state.macros.map { it.name })
        store.deleteMacro("two")
        file.delete()
    }

    @Test
    fun `importing a macro with local steps waits for approval`() {
        val file = kotlin.io.path.createTempFile().toFile()
        file.writeText(model.MacroFile.encode(listOf(model.Macro("risky", listOf(model.MacroStep.Local("echo hi"))))))
        store.importMacros(file.path)
        assertTrue(store.state.macros.none { it.name == "risky" })
        assertEquals(1, store.state.macroImportReview?.hostSteps?.size)
        store.confirmMacroImport(true)
        assertEquals(null, store.state.macroImportReview)
        assertTrue(store.state.macros.any { it.name == "risky" })
        store.deleteMacro("risky")
        file.delete()
    }

    @Test
    fun `cancelling a macro import saves nothing`() {
        val file = kotlin.io.path.createTempFile().toFile()
        file.writeText(model.MacroFile.encode(listOf(model.Macro("risky2", listOf(model.MacroStep.Local("echo hi"))))))
        store.importMacros(file.path)
        store.confirmMacroImport(false)
        assertTrue(store.state.macros.none { it.name == "risky2" })
        file.delete()
    }

    @Test
    fun `empty deep link is logged`() = run {
        selectTarget(); selectPackage()
        store.onOpenDeepLink("  ")
        assertEquals("Please enter deep link url", logsList.single())
        coVerify(exactly = 0) { terminal.openDeepLink(any(), any(), any()) }
    }

    @Test
    fun `deep links are saved, renamed and deleted`() {
        assertFalse(store.saveDeepLink(model.DeepLink(" ", "app://x")))
        assertTrue(store.saveDeepLink(model.DeepLink(" zz test home ", " app://home ")))
        assertTrue(store.state.savedDeepLinks.contains(model.DeepLink("zz test home", "app://home")))
        assertTrue(store.saveDeepLink(model.DeepLink("zz test main", "app://main"), replacedTitle = "zz test home"))
        val titles = store.state.savedDeepLinks.map { it.title }
        assertTrue("zz test main" in titles && "zz test home" !in titles)
        store.deleteDeepLink("zz test main")
        assertTrue(store.state.savedDeepLinks.none { it.title.startsWith("zz test") })
    }

    @Test
    fun `custom button run keeps its output for the page`() = run {
        coEvery { terminal.runShellWithOutput(any(), "getprop x") } returns listOf("Pixel", "")
        coEvery { terminal.runLocal("true") } returns emptyList()
        val adb = model.CustomButton("Model", model.CustomButtonType.ADB_SHELL, "getprop x")
        store.runCustomButton(adb)
        assertTrue(store.state.customButtonResult!!.isRunning)
        advanceUntilIdle()
        assertEquals(listOf("Pixel"), store.state.customButtonResult!!.lines)
        assertFalse(store.state.customButtonResult!!.isRunning)

        store.runCustomButton(model.CustomButton("Silent", model.CustomButtonType.LOCAL_SHELL, "true"))
        advanceUntilIdle()
        assertEquals(listOf("Done, the command printed nothing"), store.state.customButtonResult!!.lines)

        store.clearCustomButtonResult()
        assertEquals(null, store.state.customButtonResult)
    }

    @Test
    fun `gallery lists copies and deletes screenshots and saves annotated copies`() = run {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        store.galleryDir = dir
        val file = java.io.File(dir, "snap_a_1.png")
        javax.imageio.ImageIO.write(java.awt.image.BufferedImage(20, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB), "png", file)
        store.refreshGallery()
        assertEquals(listOf(file), store.state.galleryFiles)

        var copied: java.awt.Image? = null
        store.imageCopier = { copied = it }
        store.copyGalleryImage(file)
        assertEquals(20, (copied as java.awt.image.BufferedImage).width)

        val saved = store.saveAnnotatedImage(file, listOf(model.Annotation.Rectangle(0f, 0f, 1f, 1f)))!!
        assertEquals(setOf(file, saved), store.state.galleryFiles.toSet())

        store.deleteGalleryImage(file)
        assertEquals(listOf(saved), store.state.galleryFiles)

        var opened: java.io.File? = null
        store.folderOpener = { opened = it }
        store.openGalleryFolder()
        assertEquals(dir, opened)
    }

    @Test
    fun `loads the device info of a serial`() = run {
        coEvery { terminal.runScriptPerDevice(mapOf("A" to model.DeviceInfo.SCRIPT), any()) } returns mapOf(
            "A" to CommandResult(0, listOf("model=Acme X", "android=14|34"))
        )
        store.loadDeviceInfo("A")
        advanceUntilIdle()
        assertEquals("14 (API 34)", store.state.deviceInfo["A"]?.androidVersion)
    }

    @Test
    fun `developer options and animation scale run on the selected targets`() = run {
        selectTarget()
        store.setDeveloperOption(model.DeveloperOption.LAYOUT_BOUNDS, true)
        store.setAnimationScale("0")
        advanceUntilIdle()
        coVerify {
            terminal.runShell(listOf(target.serial), "setprop debug.layout true")
            terminal.runShell(listOf(target.serial), "service call activity 1599295570")
            terminal.runShell(listOf(target.serial), "settings put global animator_duration_scale 0")
        }
    }

    @Test
    fun `emulator network throttling skips real devices and explains when no emulator runs`() = run {
        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("emulator-5554", "R5CT123")
        coEvery { terminal.runAdbParallel(any(), any()) } returns emptyMap()
        store.setEmulatorNetwork(speed = "lte", delay = "gprs")
        advanceUntilIdle()
        coVerify {
            terminal.runAdbParallel(listOf("emulator-5554"), "emu network speed lte")
            terminal.runAdbParallel(listOf("emulator-5554"), "emu network delay gprs")
        }

        coEvery { terminal.resolveTargets(emptyList()) } returns listOf("R5CT123")
        store.setEmulatorNetwork(speed = "gsm")
        advanceUntilIdle()
        assertTrue(logsList.any { it.contains("running emulator") })
    }

    @Test
    fun `simulation commands run on the selected targets and invalid input is only logged`() = run {
        selectTarget()
        store.setLocale("fr-FR")
        store.setTimeZone("Europe/Paris")
        store.setBatteryLevel("20")
        store.batteryUnplug()
        store.batteryReset()
        store.restoreAutoTime()
        store.setLocale("x; reboot")
        store.setBatteryLevel("500")
        store.setDateTime("soon")
        advanceUntilIdle()
        val t = listOf(target.serial)
        coVerify {
            terminal.runShell(t, "settings put system system_locales fr-FR")
            terminal.runShell(t, "cmd alarm set-timezone Europe/Paris")
            terminal.runShell(t, "dumpsys battery set level 20")
            terminal.runShell(t, "dumpsys battery unplug")
            terminal.runShell(t, "dumpsys battery reset")
            terminal.runShell(t, "settings put global auto_time 1")
        }
        coVerify(exactly = 0) { terminal.runShell(t, match { it.contains("reboot") || it.contains("level 500") }) }
        assertEquals(3, logsList.count { it.startsWith("Invalid") })
    }

    @Test
    fun `logcat crash and ANR lines send tray notices`() = run {
        selectTarget()
        coEvery { terminal.logcat("S1", "b", "f", "V", "t", any()) } coAnswers {
            val onLine = arg<(String) -> Unit>(5)
            onLine("E AndroidRuntime: FATAL EXCEPTION: main")
            onLine("E AndroidRuntime: Process: com.example.app, PID: 1")
        }
        store.startStopLogcat("b", "f", "V", "t")
        advanceUntilIdle()
        assertEquals("com.example.app crashed", store.state.trayNotice?.message)
        assertTrue(store.state.trayNotice!!.isError)

        store.startStopLogcat("b", "f", "V", "t")
        coEvery { terminal.logcat("S1", "b", "f", "V", "t", any()) } coAnswers {
            arg<(String) -> Unit>(5).invoke("E ActivityManager: ANR in com.example.app (x)")
        }
        store.clearTrayNotice()
        store.startStopLogcat("b", "f", "V", "t")
        advanceUntilIdle()
        assertEquals("App not responding", store.state.trayNotice?.title)
    }

    @Test
    fun `intents are validated sent and saved`() = run {
        selectTarget()
        store.sendIntent(model.IntentSpec())
        assertEquals("Enter an action, data or component", logsList.last())
        coVerify(exactly = 0) { terminal.sendIntent(any(), any()) }
        val spec = model.IntentSpec(action = "com.example.app.PING")
        store.sendIntent(spec)
        advanceUntilIdle()
        coVerify { terminal.sendIntent(listOf("S1"), "am start -a com.example.app.PING") }

        assertFalse(store.saveIntent(" ", spec))
        assertTrue(store.saveIntent(" ping ", spec))
        assertEquals(listOf(model.SavedIntent("ping", spec)), store.state.savedIntents)
        assertTrue(store.saveIntent("pong", spec, "ping"))
        assertEquals(listOf("pong"), store.state.savedIntents.map { it.title })
        store.deleteIntent("pong")
        assertEquals(emptyList(), store.state.savedIntents)
    }

    @Test
    fun `device profiles save apply and switch`() = run {
        val update = slot<(List<TargetInfo>) -> Unit>()
        coEvery { terminal.setupCallBacks(any(), capture(update)) } returns Unit
        coEvery { terminal.devicesInfo() } coAnswers { update.captured(listOf(target)) }
        store.onLaunchedEffect()
        advanceUntilIdle()
        assertFalse(store.saveProfile("empty"))
        selectTarget()
        assertFalse(store.saveProfile("a,b"))
        assertTrue(store.saveProfile(" one "))
        assertEquals(listOf(model.DeviceProfile("one", listOf("S1"))), store.state.profiles)
        assertEquals("one", store.activeProfile?.name)

        store.onTargetClick(target, false)
        assertNull(store.activeProfile)
        store.switchToNextProfile()
        assertEquals(listOf("S1"), selected)

        pref.ProfileStore().save(model.DeviceProfile("ghost", listOf("NOPE")))
        store.deleteProfile("none")
        store.applyProfile("ghost")
        assertEquals("Profile \"ghost\": none of its targets is connected", logsList.last())
        assertEquals(listOf("S1"), selected)

        store.runBuiltInAction(model.BuiltInAction.SWITCH_PROFILE)
        store.deleteProfile("one")
        store.deleteProfile("ghost")
        store.switchToNextProfile()
        assertEquals("No device profiles saved", logsList.last())
    }

    @Test
    fun `file explorer lists opens deletes pulls and pushes`() = run {
        selectTarget()
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles("S1", any(), null) } returns CommandResult(
            0, listOf("drwxrwx--- 2 u u 4096 2023-02-03 04:05 Download", "-rw-rw---- 1 u u 10 2023-02-03 04:05 a.txt")
        )
        val ok = CommandResult(0, emptyList())
        coEvery { terminal.deleteFile(any(), any(), any()) } returns ok
        coEvery { terminal.pullFile(any(), any(), any(), any()) } returns ok
        coEvery { terminal.pushFile(any(), any(), any(), any()) } returns ok
        store.filesDir = java.nio.file.Files.createTempDirectory("files").toFile()

        store.listFiles()
        advanceUntilIdle()
        assertEquals(listOf("Download", "a.txt"), store.state.files.entries.map { it.name })

        store.openFileEntry(store.state.files.entries[0])
        advanceUntilIdle()
        assertEquals("/sdcard/Download", store.state.files.path)
        store.filesUp()
        advanceUntilIdle()
        assertEquals("/sdcard", store.state.files.path)

        val file = store.state.files.entries[1]
        store.pullFileEntry(file)
        store.deleteFileEntry(file)
        advanceUntilIdle()
        coVerify { terminal.pullFile("S1", "/sdcard/a.txt", match { it.endsWith("S1/a.txt") }, null) }
        coVerify { terminal.deleteFile("S1", "/sdcard/a.txt", null) }

        val local = java.io.File.createTempFile("push", ".txt")
        store.pushFileToCurrentFolder(local)
        advanceUntilIdle()
        coVerify { terminal.pushFile("S1", local.absolutePath, "/sdcard", null) }

        coEvery { terminal.listFiles("S1", "/nope", null) } returns CommandResult(1, emptyList(), listOf("ls: /nope/: No such file or directory"))
        store.listFiles("/nope")
        advanceUntilIdle()
        assertEquals("/sdcard", store.state.files.path)
        assertEquals("ls: /nope/: No such file or directory", store.state.files.error)
    }

    @Test
    fun `sandbox browsing needs a selected package and runs as it`() = run {
        selectTarget()
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles(any(), any(), any()) } returns CommandResult(0, emptyList())
        selectPackage("com.example.app")
        store.setFilesSandbox(true)
        advanceUntilIdle()
        coVerify { terminal.listFiles("S1", "/data/data/com.example.app", "com.example.app") }
        assertEquals("/data/data/com.example.app", store.state.files.path)
    }

    @Test
    fun `app data loads prefs, pulls databases and backs up`() = run {
        selectTarget()
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        store.filesDir = java.nio.file.Files.createTempDirectory("appdata").toFile()
        selectPackage("com.example.app")
        coEvery { terminal.listFiles("S1", "/data/data/com.example.app/shared_prefs", "com.example.app") } returns
            CommandResult(0, listOf("-rw------- 1 u u 10 2024-05-01 10:00 main.xml"))
        coEvery { terminal.listFiles("S1", "/data/data/com.example.app/databases", "com.example.app") } returns
            CommandResult(0, listOf("-rw------- 1 u u 10 2024-05-01 10:00 app.db", "-rw------- 1 u u 10 2024-05-01 10:00 app.db-journal"))
        coEvery { terminal.readAppFile("S1", "com.example.app", "/data/data/com.example.app/shared_prefs/main.xml") } returns
            CommandResult(0, listOf("<map>", "<int name=\"n\" value=\"1\" />", "</map>"))
        coEvery { terminal.pullFile(any(), any(), any(), any()) } returns CommandResult(0, emptyList())
        coEvery { terminal.backupApp(any(), any(), any()) } coAnswers {
            java.io.File(thirdArg<String>()).writeText("tar")
            CommandResult(0, emptyList())
        }

        store.loadAppData()
        advanceUntilIdle()
        assertEquals(listOf("main.xml"), store.state.appData.prefsFiles)
        assertEquals(listOf("app.db"), store.state.appData.databases)

        store.openPrefsFile("main.xml")
        advanceUntilIdle()
        assertEquals(listOf(model.PrefEntry("n", "int", "1")), store.state.appData.prefs)

        store.pullDatabase("app.db")
        store.backupAppData()
        advanceUntilIdle()
        coVerify { terminal.pullFile("S1", "/data/data/com.example.app/databases/app.db", any(), "com.example.app") }
        coVerify { terminal.pullFile("S1", "/data/data/com.example.app/databases/app.db-wal", any(), "com.example.app") }
        coVerify { terminal.backupApp("S1", "com.example.app", match { it.endsWith(".tar") }) }
    }

    @Test
    fun `performance monitor polls until stopped and exports csv`() = run {
        selectTarget()
        selectPackage("com.example.app")
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.perfSample("S1", "com.example.app") } returns CommandResult(0, listOf("#cpu", "40% TOTAL: 1% user", "#bat", "  level: 90"))
        store.filesDir = java.nio.file.Files.createTempDirectory("perf").toFile()
        var opened: java.io.File? = null
        store.folderOpener = { opened = it }

        store.startPerf()
        advanceTimeBy(4500)
        assertTrue(store.state.perfRunning)
        assertEquals(3, store.state.perfSamples.size)
        assertEquals(40.0, store.state.perfSamples.first().cpuTotal)

        store.stopPerf()
        advanceTimeBy(10_000)
        assertFalse(store.state.perfRunning)
        assertEquals(3, store.state.perfSamples.size)

        store.exportPerfCsv()
        assertEquals(4, opened!!.listFiles()!!.single().readLines().size)
    }

    @Test
    fun `command palette lists macros and buttons and runs the chosen item`() = run {
        selectTarget()
        store.addMacroStep(model.MacroStepType.SHELL, "inner")
        store.saveMacro("login")
        assertFalse(store.state.paletteOpen)
        store.togglePalette()
        assertTrue(store.state.paletteOpen)
        val items = store.paletteItems()
        assertTrue(items.any { it.title == "Play macro login" && it.action == model.ShortcutAction.Macro("login") })

        store.runPaletteItem(items.first { it.page == ui.navigation.sidebar.MenuItemId.DEVICE_CONTROLS })
        assertEquals(ui.navigation.sidebar.MenuItemId.DEVICE_CONTROLS, store.state.menuItemSelected)
        assertFalse(store.state.paletteOpen)

        store.runPaletteItem(items.first { it.action == model.BuiltInAction.BACK.action() })
        advanceUntilIdle()
        coVerify { terminal.pressBack(listOf("S1")) }
    }

    @Test
    fun `mirrorScreen does nothing without devices`() = run {
        coEvery { terminal.resolveTargets(any()) } returns emptyList()
        store.mirrorScreen()
        coVerify(exactly = 0) { terminal.mirrorScreens(any()) }
    }

    @Test
    fun `mirror built-in action opens scrcpy for the resolved devices`() = run {
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.locateScrcpy() } returns "/usr/local/bin/scrcpy"
        store.runBuiltInAction(model.BuiltInAction.MIRROR_SCREEN)
        advanceUntilIdle()
        coVerify { terminal.mirrorScreens(listOf("S1")) }
    }

    @Test
    fun `mirrorScreen reports a missing scrcpy instead of launching`() = run {
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.locateScrcpy() } returns ""
        store.mirrorScreen()
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.mirrorScreens(any()) }
        assertEquals(Status.FAIL, store.state.isScrcpyAccessOk)
    }

    @Test
    fun `ctrl plus and minus change the ui scale within limits and zero resets it`() {
        val store = newStore()
        val ctrl = { k: Key -> KeyEvent(key = k, type = KeyEventType.KeyDown, isCtrlPressed = true) }
        assertTrue(store.onPreviewKeyEvent(ctrl(Key.Equals)))
        assertEquals(1.1f, store.state.uiScale, 0.001f)
        repeat(20) { store.onPreviewKeyEvent(ctrl(Key.Minus)) }
        assertEquals(AppStore.MIN_UI_SCALE, store.state.uiScale, 0.001f)
        store.onPreviewKeyEvent(ctrl(Key.Zero))
        assertEquals(1f, store.state.uiScale, 0.001f)
    }

    @Test
    fun `app version matches the gradle packaging version`() {
        val gradleVersion = Regex("""val appVersion = "([^"]+)"""")
            .find(java.io.File("build.gradle.kts").readText())?.groupValues?.get(1)
        assertEquals(gradleVersion, store.version)
    }

    @Test
    fun `platform mode persists and is restored on the next start`() {
        store.setPlatform(model.Platform.IOS)
        assertEquals(model.Platform.IOS, store.state.platform)
        assertEquals(model.Platform.IOS, newStore().state.platform)
        store.togglePlatform()
        assertEquals(model.Platform.ANDROID, store.state.platform)
        assertEquals(model.Platform.ANDROID, newStore().state.platform)
    }

    @Test
    fun `iOS mode is refused when the host is not a Mac`() {
        store = newStore(isMac = false)
        assertFalse(store.isPlatformSwitchAvailable)
        store.setPlatform(model.Platform.IOS)
        assertEquals(model.Platform.ANDROID, store.state.platform)
    }

    @Test
    fun `switch platform built-in action toggles the mode`() {
        store.runBuiltInAction(model.BuiltInAction.SWITCH_PLATFORM)
        assertEquals(model.Platform.IOS, store.state.platform)
    }

    @Test
    fun `switching to iOS redirects unsupported pages to Devices`() {
        store.showPage(MenuItemId.PACKAGES)
        store.setPlatform(model.Platform.IOS)
        assertEquals(MenuItemId.DEVICES, store.state.menuItemSelected)
        store.showPage(MenuItemId.PERMISSIONS)
        assertEquals(MenuItemId.DEVICES, store.state.menuItemSelected)
        store.showPage(MenuItemId.SETTINGS)
        assertEquals(MenuItemId.SETTINGS, store.state.menuItemSelected)
        store.setPlatform(model.Platform.ANDROID)
        assertEquals(MenuItemId.SETTINGS, store.state.menuItemSelected)
        store.showPage(MenuItemId.PACKAGES)
        assertEquals(MenuItemId.PACKAGES, store.state.menuItemSelected)
    }

    @Test
    fun `palette lists only pages of the current platform`() {
        fun pages() = store.paletteItems().mapNotNull { it.page }.toSet()
        assertEquals(MenuItemId.entries.toSet(), pages())
        store.setPlatform(model.Platform.IOS)
        assertEquals(ui.navigation.sidebar.IosPages.enabled, pages())
    }
}

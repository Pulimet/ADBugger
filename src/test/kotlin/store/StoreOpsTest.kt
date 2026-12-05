package store

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import model.BuiltInAction
import model.CustomButton
import model.CustomButtonType
import model.DefaultRole
import model.DeveloperOption
import model.Macro
import model.MacroImportReview
import model.MacroPlayOptions
import model.MacroStep
import model.MacroStepType
import model.Package
import model.RunEmulatorParams
import model.ScreenSize
import model.Shortcut
import model.ShortcutAction
import model.TargetInfo
import pref.Pref
import terminal.Terminal
import terminal.commands.CmdCommands
import terminal.commands.EmulatorCommands
import terminal.commands.PmCommands
import terminal.commands.SettingsCommands
import terminal.process.CommandResult
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Feature interfaces of [AppStore] that the main store tests do not reach. */
@OptIn(ExperimentalCoroutinesApi::class, InternalComposeUiApi::class)
class StoreOpsTest {
    private val terminal = mockk<Terminal>(relaxed = true)
    private val scope = TestScope()
    private lateinit var store: AppStore
    private val tmp = Files.createTempDirectory("storeops").toFile()
    private val emulator = "emulator-5554"

    @BeforeTest
    fun setup() {
        Pref.prefs.clear()
        listOf("macros", "macroShortcuts", "shortcuts", "customButtons", "intents", "profiles", "mockLocations", "deepLinks")
            .forEach { Pref.prefs.node(it).clear() }
        store = AppStore(terminal, scope, logBatchMs = 0) { mockk(relaxed = true) }
        store.filesDir = File(tmp, "files")
        store.galleryDir = File(tmp, "gallery")
    }

    @AfterTest
    fun cleanup() {
        tmp.deleteRecursively()
    }

    private fun run(block: suspend TestScope.() -> Unit) = scope.runTest {
        block()
        advanceUntilIdle()
    }

    private fun selectTarget(serial: String = "S1") = store.onTargetClick(TargetInfo(serial, "device"), true)
    private fun logs(): List<String> = store.state.adbLogs
    private fun key(key: Key, ctrl: Boolean = false, type: KeyEventType = KeyEventType.KeyDown) =
        KeyEvent(key = key, type = type, isCtrlPressed = ctrl)

    // NetworkLocationOps

    @Test
    fun `network toggles run on the selected targets`() = run {
        selectTarget()
        store.setProxy("1.2.3.4:80")
        store.removeProxy()
        store.getProxy()
        store.onAirplaneOn()
        store.onAirplaneOff()
        store.onMobileDataOn()
        store.onMobileDataOff()
        store.onWifiOn()
        store.onWifiOff()
        advanceUntilIdle()
        val s = listOf("S1")
        coVerify {
            terminal.setProxy("1.2.3.4:80", s)
            terminal.removeProxy(s)
            terminal.getProxy(s)
            terminal.onAirplaneOn(s)
            terminal.onAirplaneOff(s)
            terminal.onMobileDataOn(s)
            terminal.onMobileDataOff(s)
            terminal.onWifiOn(s)
            terminal.onWifiOff(s)
        }
    }

    @Test
    fun `developer option runs each of its commands`() = run {
        selectTarget()
        val option = DeveloperOption.entries.first()
        store.setDeveloperOption(option, true)
        advanceUntilIdle()
        option.commands(true).forEach { coVerify { terminal.runShell(listOf("S1"), it) } }
    }

    @Test
    fun `emulator network throttling skips real devices`() = run {
        coEvery { terminal.resolveTargets(any()) } returns listOf("R1")
        store.setEmulatorNetwork(speed = "edge")
        advanceUntilIdle()
        assertTrue(logs().any { it.contains("only work on a running emulator") })
        coVerify(exactly = 0) { terminal.runAdbParallel(any(), any()) }

        coEvery { terminal.resolveTargets(any()) } returns listOf("R1", emulator)
        store.setEmulatorNetwork(speed = "edge", delay = "gprs")
        advanceUntilIdle()
        coVerify { terminal.runAdbParallel(listOf(emulator), EmulatorCommands.getNetworkSpeed("edge")) }
        coVerify { terminal.runAdbParallel(listOf(emulator), EmulatorCommands.getNetworkDelay("gprs")) }
    }

    @Test
    fun `role holders show a hint when empty and joined names otherwise`() = run {
        var result = ""
        coEvery { terminal.runShellWithOutput(any(), CmdCommands.getRoleHolders(DefaultRole.SMS.roleId)) } returns emptyList()
        store.refreshRoleHolder(DefaultRole.SMS) { result = it }
        advanceUntilIdle()
        assertEquals("Not available (needs API 29+)", result)

        coEvery { terminal.runShellWithOutput(any(), CmdCommands.getRoleHolders(DefaultRole.SMS.roleId)) } returns listOf("[x]", "com.a", "com.b")
        store.refreshRoleHolder(DefaultRole.SMS) { result = it }
        advanceUntilIdle()
        assertEquals("com.a, com.b", result)
    }

    @Test
    fun `default app needs a value and picks the home activity or the role holder`() = run {
        store.setDefaultApp(DefaultRole.SMS, "  ")
        assertTrue(logs().any { it.contains("Enter a package name for the default SMS app") })

        store.setDefaultApp(DefaultRole.HOME, " com.l/.Main ")
        store.setDefaultApp(DefaultRole.HOME, "com.l")
        store.setDefaultApp(DefaultRole.BROWSER, "com.b/.X")
        advanceUntilIdle()
        coVerify { terminal.runShellWithOutput(any(), CmdCommands.setHomeActivity("com.l/.Main")) }
        coVerify { terminal.runShellWithOutput(any(), CmdCommands.addRoleHolder(DefaultRole.HOME.roleId, "com.l")) }
        coVerify { terminal.runShellWithOutput(any(), CmdCommands.addRoleHolder(DefaultRole.BROWSER.roleId, "com.b/.X")) }
    }

    @Test
    fun `mock location rejects bad coordinates and splits emulators from devices`() = run {
        store.setMockLocation("91", "0", "")
        assertTrue(logs().any { it.contains("Invalid coordinates") })
        coVerify(exactly = 0) { terminal.resolveTargets(any()) }

        coEvery { terminal.resolveTargets(any()) } returns listOf(emulator, "R1")
        store.setMockLocation("10.5", "20.5", " ")
        advanceUntilIdle()
        coVerify { terminal.runAdbParallel(listOf(emulator), SettingsCommands.getEmuGeoFix(10.5, 20.5)) }
        coVerify {
            terminal.runShellWithOutput(listOf("R1"), SettingsCommands.getMockBroadcast(10.5, 20.5, SettingsCommands.DEFAULT_MOCK_ACTION))
        }
    }

    @Test
    fun `allow mock location needs a package then grants three things`() = run {
        selectTarget()
        store.allowMockLocationForSelectedPackage()
        assertTrue(logs().any { it.contains("Select a package first") })

        store.onPackageClick(Package("com.p"))
        store.allowMockLocationForSelectedPackage()
        advanceUntilIdle()
        coVerify { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.getAllowMockLocation("com.p")) }
        coVerify { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.getGrantFineLocation("com.p")) }
        coVerify { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.getGrantCoarseLocation("com.p")) }
    }

    @Test
    fun `saved mock locations are stored and deleted`() = run {
        store.saveMockLocation(" Home ", "1.5", "2.5")
        assertEquals(listOf("Home"), store.state.savedMockLocations.map { it.name })
        store.saveMockLocation("", "1", "2")
        store.saveMockLocation("Bad", "x", "2")
        assertEquals(2, logs().count { it.contains("Could not save the spot") })
        store.deleteMockLocation("Home")
        assertTrue(store.state.savedMockLocations.isEmpty())
    }

    // EmulatorOps

    @Test
    fun `launch wipe and kill are forwarded`() = run {
        val params = RunEmulatorParams()
        store.onLaunchEmulatorClick("Pixel", params)
        store.onWipeAndLaunch("Pixel")
        store.onKillEmulatorClick(emulator)
        store.onKillAllEmulatorClick()
        advanceUntilIdle()
        coVerify {
            terminal.launchEmulator("Pixel", params)
            terminal.wipeAndLaunchEmulator("Pixel")
            terminal.killEmulatorBySerial(emulator)
            terminal.killAllEmulators()
        }
    }

    @Test
    fun `avd options load images then devices`() = run {
        coEvery { terminal.systemImages() } returns listOf("img")
        coEvery { terminal.avdDevices() } returns listOf("pixel")
        store.loadAvdOptions()
        advanceUntilIdle()
        assertEquals(listOf("img"), store.state.systemImages)
        assertEquals(listOf("pixel"), store.state.avdDevices)
    }

    @Test
    fun `system image install rejects bad values and reports failures`() = run {
        store.onInstallSystemImage("x", "google_apis", "arm64-v8a")
        assertTrue(logs().any { it.contains("Invalid system image values") })

        coEvery { terminal.installSystemImage(any(), any()) } returns 3
        store.onInstallSystemImage("35", "google_apis", "arm64-v8a")
        advanceUntilIdle()
        assertTrue(store.state.systemImageInstallStatus.startsWith("Installation failed (exit 3)"))
        assertFalse(store.state.isSystemImageInstalling)

        coEvery { terminal.installSystemImage(any(), any()) } throws IOException("no sdk")
        store.onInstallSystemImage("35", "google_apis", "arm64-v8a")
        advanceUntilIdle()
        assertTrue(store.state.systemImageInstallStatus.startsWith("Could not start sdkmanager"))
        assertFalse(store.state.isSystemImageInstalling)
    }

    @Test
    fun `create emulator validates input and refreshes the list`() = run {
        store.onCreateEmulator("bad name", "system-images;android-35;google_apis;arm64-v8a", "")
        assertTrue(logs().any { it.contains("Emulator name may contain only") })
        store.onCreateEmulator("Good_1", "bad image!", "")
        store.onCreateEmulator("Good_1", "system-images;android-35;google_apis;arm64-v8a", "bad device!")
        assertEquals(2, logs().count { it.contains("Invalid system image or device profile") })
        coVerify(exactly = 0) { terminal.createAvd(any(), any(), any()) }

        store.onCreateEmulator("Good_1", "system-images;android-35;google_apis;arm64-v8a", "pixel_8")
        advanceUntilIdle()
        coVerify { terminal.createAvd("Good_1", "system-images;android-35;google_apis;arm64-v8a", "pixel_8") }
        coVerify { terminal.emulators() }
        assertFalse(store.state.isAvdBusy)
    }

    @Test
    fun `delete emulator ignores invalid names`() = run {
        store.onDeleteEmulator("bad name")
        store.onDeleteEmulator("Pixel_8")
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.deleteAvd("bad name") }
        coVerify(exactly = 1) { terminal.deleteAvd("Pixel_8") }
    }

    // ShortcutOps

    @Test
    fun `background shortcut notifies done or the latest log as an error`() = run {
        store.setWindowActive(false)
        store.onShortcutTriggered(ShortcutAction.BuiltIn(BuiltInAction.BACK.id))
        assertEquals("Done", store.state.trayNotice?.message)
        assertFalse(store.state.trayNotice!!.isError)
        assertEquals(BuiltInAction.BACK.title, store.state.trayNotice?.title)

        store.onShortcutTriggered(ShortcutAction.BuiltIn("nope"))
        assertEquals("Unknown action 'nope'", store.state.trayNotice?.message)
        assertTrue(store.state.trayNotice!!.isError)

        store.clearTrayNotice()
        assertNull(store.state.trayNotice)
    }

    @Test
    fun `background custom button reports missing buttons and results`() = run {
        store.setWindowActive(false)
        store.onShortcutTriggered(ShortcutAction.CustomButton("ghost"))
        assertEquals("Button not found", store.state.trayNotice?.message)
        assertTrue(store.state.trayNotice!!.isError)

        store.customButtonStore.save(CustomButton("Hi", CustomButtonType.ADB_SHELL, "echo hi"))
        store.reloadCustomButtons()
        coEvery { terminal.runShellWithOutput(any(), "echo hi") } returns listOf("hi")
        store.onShortcutTriggered(ShortcutAction.CustomButton("Hi"))
        advanceUntilIdle()
        assertEquals("Hi", store.state.trayNotice?.title)
    }

    @Test
    fun `focused window runs the action directly and a missing macro is a no-op`() = run {
        store.onShortcutTriggered(ShortcutAction.BuiltIn(BuiltInAction.HOME.id))
        advanceUntilIdle()
        assertNull(store.state.trayNotice)
        coVerify { terminal.showHome(any()) }

        store.setWindowActive(false)
        store.onShortcutTriggered(ShortcutAction.Macro("missing"))
        assertNull(store.macroPlayer.notifyOnFinish)
    }

    @Test
    fun `built in actions toggle state and call the terminal`() = run {
        selectTarget()
        fun act(a: BuiltInAction) = store.runBuiltInAction(a)

        act(BuiltInAction.TOGGLE_DARK_MODE)
        act(BuiltInAction.TOGGLE_DARK_MODE)
        act(BuiltInAction.TOGGLE_ROTATION)
        act(BuiltInAction.TOGGLE_ROTATION)
        act(BuiltInAction.TOGGLE_AIRPLANE_MODE)
        act(BuiltInAction.TOGGLE_AIRPLANE_MODE)
        act(BuiltInAction.RECENTS)
        act(BuiltInAction.POWER)
        act(BuiltInAction.SCREENSHOT)
        act(BuiltInAction.RESTART_APP)
        act(BuiltInAction.STOP_THIRD_PARTY_APPS)
        act(BuiltInAction.KILL_BACKGROUND_PROCESSES)
        act(BuiltInAction.CLEAR_DATA_AND_RESTART)
        act(BuiltInAction.SWITCH_PROFILE)
        act(BuiltInAction.MIRROR_SCREEN)
        act(BuiltInAction.BUG_REPORT_BUNDLE)
        act(BuiltInAction.TOGGLE_SCREEN_RECORDING)
        act(BuiltInAction.TOGGLE_MACRO_RECORDING)
        act(BuiltInAction.PLAY_STOP_MACRO)
        act(BuiltInAction.TOGGLE_WINDOW)
        advanceUntilIdle()

        assertEquals(1, store.state.windowToggleCount)
        coVerify(exactly = 1) { terminal.setDarkModeOn(any()) }
        coVerify(exactly = 1) { terminal.setDarkModeOff(any()) }
        coVerify(exactly = 1) { terminal.onAirplaneOn(any()) }
        coVerify(exactly = 1) { terminal.onAirplaneOff(any()) }
        coVerify { terminal.pressPower(any()) }
    }

    @Test
    fun `clipboard actions read the clipboard`() = run {
        selectTarget()
        store.clipboardReader = { null }
        store.runBuiltInAction(BuiltInAction.TYPE_CLIPBOARD_TEXT)
        assertTrue(logs().any { it.contains("The clipboard has no text") })

        store.clipboardReader = { "hello" }
        store.runBuiltInAction(BuiltInAction.TYPE_CLIPBOARD_TEXT)
        store.runBuiltInAction(BuiltInAction.OPEN_DEEP_LINK_FROM_CLIPBOARD)
        advanceUntilIdle()
        coVerify { terminal.sendText(listOf("S1"), "hello") }
    }

    @Test
    fun `shortcut export and import round trip and skip taken or unknown entries`() = run {
        store.exportShortcuts(File(tmp, "none.txt").path)
        assertTrue(logs().any { it.contains("No shortcuts to export") })

        val ctrlB = Shortcut(ctrl = true, key = "B")
        assertTrue(store.assignShortcut(BuiltInAction.BACK.action(), ctrlB))
        val file = File(tmp, "shortcuts.txt")
        store.exportShortcuts(file.path)
        assertTrue(logs().any { it.contains("Exported 1 shortcut(s)") })

        store.resetShortcuts()
        assertTrue(store.state.shortcuts.isEmpty())
        file.appendText("macro:ghost\tCtrl+G\nbroken\n")
        store.assignShortcut(BuiltInAction.HOME.action(), ctrlB)
        store.importShortcuts(file.path)
        assertTrue(logs().any { it.contains("used by") })
        assertTrue(logs().any { it.contains("Skipped") && it.contains("does not exist here") })
        assertTrue(logs().any { it.contains("Imported 0 shortcut(s)") && it.contains("1 unreadable") })

        store.resetShortcuts()
        store.importShortcuts(file.path)
        assertEquals(BuiltInAction.BACK.action(), store.state.shortcuts[ctrlB])

        store.importShortcuts(File(tmp, "absent.txt").path)
        assertTrue(logs().any { it.contains("Shortcut import failed") })
    }

    @Test
    fun `shortcut export reports a write failure`() = run {
        store.assignShortcut(BuiltInAction.BACK.action(), Shortcut(ctrl = true, key = "B"))
        store.exportShortcuts(File(tmp, "missing/dir/out.txt").path)
        assertTrue(logs().any { it.contains("Shortcut export failed") })
    }

    // MacroOps

    @Test
    fun `macro editor steps are validated`() = run {
        store.addMacroDelay(0)
        store.addMacroDelay(100)
        store.addMacroCommand("  ")
        store.addMacroCommand(" input keyevent 4 ")
        assertEquals(listOf(MacroStep.Delay(100), MacroStep.Command("input keyevent 4")), store.state.macroSteps)

        assertFalse(store.addMacroStep(MacroStepType.TAP, "nonsense"))
        assertTrue(store.addMacroStep(MacroStepType.SHELL, "ls"))
        assertEquals(3, store.state.macroSteps.size)

        store.updateMacroStep(9, MacroStep.Delay(5))
        store.updateMacroStep(0, MacroStep.Delay(0))
        store.updateMacroStep(0, MacroStep.Delay(7))
        store.updateMacroStep(1, MacroStep.Command(" "))
        store.updateMacroStep(1, MacroStep.Adb(""))
        store.updateMacroStep(1, MacroStep.Wait(MacroStep.Condition.entries.first(), "", 5))
        store.updateMacroStep(1, MacroStep.RunMacro(""))
        store.updateMacroStep(1, MacroStep.LaunchApp(" "))
        assertEquals(MacroStep.Delay(7), store.state.macroSteps[0])
        assertEquals(MacroStep.Command("input keyevent 4"), store.state.macroSteps[1])
        store.updateMacroStep(1, MacroStep.Adb("devices"))
        store.updateMacroStep(1, MacroStep.Local("ls"))
        assertEquals(MacroStep.Local("ls"), store.state.macroSteps[1])

        store.moveMacroStep(0, 2)
        assertEquals(MacroStep.Delay(7), store.state.macroSteps[2])
        store.removeMacroStep(5)
        store.removeMacroStep(0)
        assertEquals(2, store.state.macroSteps.size)
        store.clearMacroSteps()
        assertTrue(store.state.macroSteps.isEmpty())
    }

    @Test
    fun `saving a macro needs a name and steps and can be loaded and deleted`() = run {
        store.saveMacro("m")
        assertTrue(logs().any { it.contains("Macro needs a name and at least one step") })

        store.addMacroCommand("ls")
        store.saveMacro(" m ")
        assertEquals(listOf("m"), store.state.macros.map { it.name })
        store.clearMacroSteps()
        store.loadMacroToEditor(store.state.macros.first())
        assertEquals(listOf<MacroStep>(MacroStep.Command("ls")), store.state.macroSteps)

        val shortcut = Shortcut(alt = true, key = "M")
        store.setMacroShortcut("ghost", shortcut)
        assertTrue(store.state.shortcuts.isEmpty())
        store.setMacroShortcut("m", shortcut)
        assertEquals(ShortcutAction.Macro("m"), store.state.shortcuts[shortcut])
        assertFalse(store.assignShortcut(BuiltInAction.BACK.action(), shortcut))
        assertTrue(logs().any { it.contains("already used by") })

        store.deleteMacro("m")
        assertTrue(store.state.macros.isEmpty())
        assertTrue(store.state.shortcuts.isEmpty())
    }

    @Test
    fun `macro export and import with host steps needs approval`() = run {
        store.exportMacros(emptySet(), File(tmp, "m.txt").path)
        assertTrue(logs().any { it.contains("No macros to export") })

        store.macroStore.save(Macro("safe", listOf(MacroStep.Command("ls"))))
        store.macroStore.save(Macro("host", listOf(MacroStep.Local("rm x"), MacroStep.Adb("reboot"))))
        store.reloadMacros()
        val file = File(tmp, "macros.txt")
        store.exportMacros(setOf("safe", "host"), file.path)
        assertTrue(logs().any { it.contains("Exported 2 macro(s)") })

        store.deleteMacro("safe")
        store.deleteMacro("host")
        store.importMacros(file.path)
        val review: MacroImportReview = assertNotNull(store.state.macroImportReview)
        assertTrue(review.hostSteps.any { it == "host: computer: rm x" })
        assertTrue(review.hostSteps.any { it == "host: adb reboot" })
        assertTrue(store.state.macros.isEmpty())

        store.confirmMacroImport(false)
        assertTrue(logs().any { it.contains("Macro import cancelled") })
        assertTrue(store.state.macros.isEmpty())
        store.confirmMacroImport(true)

        store.importMacros(file.path)
        store.confirmMacroImport(true)
        assertEquals(setOf("safe", "host"), store.state.macros.map { it.name }.toSet())
        assertNull(store.state.macroImportReview)
    }

    @Test
    fun `macro import of safe steps saves directly and bad files are reported`() = run {
        val file = File(tmp, "safe.txt")
        store.macroStore.save(Macro("safe", listOf(MacroStep.Command("ls"))))
        store.reloadMacros()
        store.exportMacros(emptySet(), file.path)
        store.deleteMacro("safe")
        store.importMacros(file.path)
        assertEquals(listOf("safe"), store.state.macros.map { it.name })
        assertTrue(logs().any { it.contains("Imported 1 macro(s)") })

        store.importMacros(File(tmp, "absent.txt").path)
        assertTrue(logs().any { it.contains("Macro import failed") })
        store.saveImportedMacros(listOf(Macro("n".repeat(100), listOf(MacroStep.Command("ls")))), "p")
        assertTrue(logs().any { it.contains("1 macro(s) skipped") })
    }

    @Test
    fun `macro cli command and play options are kept`() = run {
        assertNotNull(store.macroCliCommand(listOf(MacroStep.Command("ls"))))
        store.macroStore.save(Macro("loop", listOf(MacroStep.RunMacro("loop"))))
        store.reloadMacros()
        assertNull(store.macroCliCommand(listOf(MacroStep.RunMacro("loop"))))

        store.setMacroRecordTouches(true)
        store.setMacroStopOnError(true)
        store.setMacroIndependentTimelines(true)
        store.setMacroPlayOptions(MacroPlayOptions(3, 2f))
        assertTrue(store.state.isMacroRecordTouches && store.state.isMacroStopOnError && store.state.isMacroIndependentTimelines)
        assertEquals(MacroPlayOptions(3, 2f), store.state.macroPlayOptions)
        assertEquals(3, store.macroRepeatPref)
    }

    @Test
    fun `macro prompt answers play with the given values or are dropped`() = run {
        store.answerMacroPrompt(mapOf("a" to "b"))
        store.playMacro(listOf(MacroStep.Command("echo \${text:name}")))
        advanceUntilIdle()
        val prompt = assertNotNull(store.state.macroPrompt)
        store.answerMacroPrompt(null)
        assertNull(store.state.macroPrompt)
        store.playMacro(prompt.steps)
        store.answerMacroPrompt(mapOf("name" to "x"))
        advanceUntilIdle()
        assertNull(store.state.macroPrompt)
        store.stopMacro()
    }

    // InputOps

    @Test
    fun `basic input buttons call the terminal`() = run {
        selectTarget()
        store.onSettingsClick()
        store.onTabClick()
        store.onEnterClick()
        store.onUpClick()
        store.onDownClick()
        store.onLeftClick()
        store.onRightClick()
        store.onBackSpaceClick()
        store.onNightClick()
        store.onDayClick()
        store.onSendInputClick(66)
        store.onNumberClick(2)
        store.onLetterClick("a")
        advanceUntilIdle()
        coVerify {
            terminal.showSettings(listOf("S1"))
            terminal.pressTab(listOf("S1"))
            terminal.pressEnter(listOf("S1"))
            terminal.pressUp(listOf("S1"))
            terminal.pressDown(listOf("S1"))
            terminal.pressLeft(listOf("S1"))
            terminal.pressRight(listOf("S1"))
            terminal.sendInput(listOf("S1"), 66)
            terminal.sendInputNum(listOf("S1"), 2)
        }
        coVerify(atLeast = 1) { terminal.pressDelete(listOf("S1")) }
    }

    @Test
    fun `non ascii text warns and touches record fractions when a screen is known`() = run {
        selectTarget()
        store.onSendTextClick("h\u00e9llo")
        assertTrue(logs().any { it.startsWith("Warning: input text cannot type non-ASCII") })

        store.onTapClick(500, 1000)
        store.onSwipeClick(0, 0, 1000, 2000, 300)
        store.onTapClick(10, 20, ScreenSize(100, 200))
        store.onSwipeClick(10, 20, 30, 40, 100, ScreenSize(100, 200))
        advanceUntilIdle()
        coVerify { terminal.sendTap(listOf("S1"), 500, 1000) }
        coVerify { terminal.sendSwipe(listOf("S1"), 0, 0, 1000, 2000, 300) }
    }

    @Test
    fun `recording toggles and clears the flag when it ends`() = run {
        selectTarget()
        store.onRecordClick()
        advanceUntilIdle()
        assertFalse(store.state.isRecording)
        coVerify { terminal.startRecording(listOf("S1")) }

        store.setState { copy(isRecording = true) }
        store.onRecordClick()
        advanceUntilIdle()
        coVerify { terminal.stopRecording(listOf("S1")) }
    }

    @Test
    fun `device info is kept per serial and skipped without a result`() = run {
        store.loadDeviceInfo("S1")
        advanceUntilIdle()
        assertTrue(store.state.deviceInfo.isEmpty())

        coEvery { terminal.runScriptPerDevice(any(), any()) } returns mapOf("S1" to CommandResult(0, listOf("a=b")))
        store.loadDeviceInfo("S1")
        advanceUntilIdle()
        assertTrue("S1" in store.state.deviceInfo)
    }

    @Test
    fun `gallery lists deletes and reports unreadable images`() = run {
        store.galleryDir.mkdirs()
        val png = File(store.galleryDir, "a.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        store.refreshGallery()
        assertEquals(1, store.state.galleryFiles.size)

        store.copyGalleryImage(png)
        assertTrue(logs().any { it == "Cannot read a.png" })
        assertNull(store.saveAnnotatedImage(png, emptyList()))
        assertTrue(logs().any { it == "Cannot annotate a.png" })

        var opened: File? = null
        store.folderOpener = { opened = it }
        store.openGalleryFolder()
        assertEquals(store.galleryDir, opened)

        store.deleteGalleryImage(png)
        assertTrue(store.state.galleryFiles.isEmpty())
    }

    @Test
    fun `valid image is copied with the image copier`() = run {
        store.galleryDir.mkdirs()
        val png = File(store.galleryDir, "ok.png")
        javax.imageio.ImageIO.write(java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", png)
        var copied: java.awt.Image? = null
        store.imageCopier = { copied = it }
        store.copyGalleryImage(png)
        assertNotNull(copied)
    }

    @Test
    fun `ui scale keys clamp and persist, ctrl k opens the palette`() = run {
        assertFalse(store.onPreviewKeyEvent(key(Key.Plus)))
        assertFalse(store.onPreviewKeyEvent(key(Key.Plus, ctrl = true, type = KeyEventType.KeyUp)))
        assertTrue(store.onPreviewKeyEvent(key(Key.Equals, ctrl = true)))
        val bigger = store.state.uiScale
        assertTrue(bigger > 1f)
        assertTrue(store.onPreviewKeyEvent(key(Key.NumPadSubtract, ctrl = true)))
        assertTrue(store.state.uiScale < bigger)
        assertTrue(store.onPreviewKeyEvent(key(Key.Zero, ctrl = true)))
        assertEquals(1f, store.state.uiScale)
        repeat(60) { store.onPreviewKeyEvent(key(Key.Plus, ctrl = true)) }
        assertEquals(AppStore.MAX_UI_SCALE, store.state.uiScale)
        assertEquals(AppStore.MAX_UI_SCALE, store.uiScalePref)

        val before = store.state.paletteOpen
        assertTrue(store.onPreviewKeyEvent(key(Key.K, ctrl = true)))
        assertEquals(!before, store.state.paletteOpen)
    }

    @Test
    fun `option toggles update state`() = run {
        store.onForwardUserInputToggle(true)
        store.onChangeAlwaysShowLog(true)
        assertTrue(store.state.isUserForwardInputEnabled)
        assertTrue(store.state.isLogsAlwaysShown)
    }

    // PackageOps

    @Test
    fun `package actions are ignored without a package and run with one`() = run {
        selectTarget()
        store.onUninstallClick()
        store.onDisablePackageClick()
        store.onEnablePackageClick()
        store.onUninstallForUserClick()
        store.onRestorePackageClick()
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.uninstall(any(), any()) }
        coVerify(exactly = 0) { terminal.disablePackage(any(), any()) }

        store.onPackageClick(Package("com.p"))
        store.onUninstallClick()
        store.onDisablePackageClick()
        store.onEnablePackageClick()
        store.onUninstallForUserClick()
        store.onRestorePackageClick()
        store.onPlayStoreUpdatesBlocked(true)
        store.onPlayStoreUpdatesBlocked(false)
        store.killBackgroundProcesses()
        advanceUntilIdle()
        val s = listOf("S1")
        coVerify {
            terminal.uninstall("com.p", s)
            terminal.disablePackage("com.p", s)
            terminal.enablePackage("com.p", s)
            terminal.uninstallPackageForUser("com.p", s)
            terminal.restorePackage("com.p", s)
            terminal.killBackgroundProcesses(s)
        }
        coVerify { terminal.disablePackage(PmCommands.PLAY_STORE_PACKAGE, s) }
    }

    @Test
    fun `stop third party apps logs per device or a hint`() = run {
        store.stopThirdPartyApps()
        advanceUntilIdle()
        assertTrue(logs().any { it == "No device to stop apps on" })

        coEvery { terminal.stopThirdPartyApps(any(), any(), any()) } returns mapOf("S1" to 4)
        store.stopThirdPartyApps()
        advanceUntilIdle()
        assertTrue(logs().any { it == "Stopped 4 apps on S1" })
    }

    @Test
    fun `stop keep list toggles a package`() = run {
        store.toggleStopKeep("com.a")
        assertEquals(listOf("com.a"), store.state.stopKeepList)
        store.toggleStopKeep("com.a")
        assertTrue(store.state.stopKeepList.isEmpty())
    }

    // AppDataOps

    private fun lsLine(name: String, size: Int = 10) = "-rw-rw---- 1 u0_a1 u0_a1 $size 2024-01-01 10:00 $name"

    private fun loadAppData(pkg: String = "com.p"): Unit {
        selectTarget()
        store.onPackageClick(Package(pkg))
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles("S1", "/data/data/$pkg/shared_prefs", pkg) } returns
            CommandResult(0, listOf(lsLine("a.xml"), lsLine("b.txt")))
        coEvery { terminal.listFiles("S1", "/data/data/$pkg/databases", pkg) } returns
            CommandResult(0, listOf(lsLine("db"), lsLine("db-journal"), lsLine("db-wal")))
        store.loadAppData()
    }

    @Test
    fun `app data requires a package and a device`() = run {
        store.loadAppData()
        assertTrue(logs().any { it == "Select a package first" })

        store.onPackageClick(Package("com.p"))
        coEvery { terminal.resolveTargets(any()) } returns emptyList()
        store.loadAppData()
        advanceUntilIdle()
        assertTrue(logs().any { it == "No device connected" })
        store.openPrefsFile("a.xml")
        store.pullDatabase("db")
        store.backupAppData()
        store.restoreAppData(File(tmp, "x.tar"))
        store.openAppDataFolder()
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.readAppFile(any(), any(), any()) }
    }

    @Test
    fun `app data lists prefs and databases without journals`() = run {
        loadAppData()
        advanceUntilIdle()
        val data = store.state.appData
        assertEquals(listOf("a.xml"), data.prefsFiles)
        assertEquals(listOf("db", "db-wal"), data.databases)
        assertFalse(data.loading)
        assertNull(data.error)
    }

    @Test
    fun `app data shows an error when neither folder is readable`() = run {
        selectTarget()
        store.onPackageClick(Package("com.p"))
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles("S1", any(), "com.p") } returns CommandResult(1, emptyList(), listOf("run-as: not debuggable"))
        store.loadAppData()
        advanceUntilIdle()
        assertEquals("run-as: not debuggable", store.state.appData.error)
    }

    @Test
    fun `opening a prefs file parses it or reports the failure`() = run {
        loadAppData()
        advanceUntilIdle()
        coEvery { terminal.readAppFile("S1", "com.p", "/data/data/com.p/shared_prefs/a.xml") } returns
            CommandResult(0, listOf("""<map><string name="k">v</string></map>"""))
        store.openPrefsFile("a.xml")
        advanceUntilIdle()
        assertEquals("a.xml", store.state.appData.openFile)
        assertEquals(listOf("k"), store.state.appData.prefs.map { it.key })

        coEvery { terminal.readAppFile(any(), any(), any()) } returns CommandResult(1, emptyList(), listOf("denied"))
        store.openPrefsFile("a.xml")
        advanceUntilIdle()
        assertTrue(store.state.appData.prefs.isEmpty())
        assertEquals("denied", store.state.appData.error)
    }

    @Test
    fun `pulling a database fetches wal files and stops when the main file fails`() = run {
        loadAppData()
        advanceUntilIdle()
        coEvery { terminal.pullFile("S1", any(), any(), "com.p") } returns CommandResult(0, emptyList())
        store.pullDatabase("db")
        advanceUntilIdle()
        assertTrue(logs().any { it.startsWith("Pulled db (3 files) to ") })

        coEvery { terminal.pullFile("S1", "/data/data/com.p/databases/db", any(), "com.p") } returns CommandResult(1, emptyList(), listOf("nope"))
        store.pullDatabase("db")
        advanceUntilIdle()
        assertTrue(logs().any { it == "Cannot pull db: nope" })

        coEvery { terminal.pullFile("S1", "/data/data/com.p/databases/db", any(), "com.p") } returns CommandResult(0, emptyList())
        coEvery { terminal.pullFile("S1", match { it.endsWith("-wal") || it.endsWith("-shm") }, any(), "com.p") } returns CommandResult(1, emptyList())
        store.pullDatabase("db")
        advanceUntilIdle()
        assertTrue(logs().any { it.startsWith("Pulled db (1 file) to ") })
    }

    @Test
    fun `backup keeps a non empty archive and drops a failed one`() = run {
        loadAppData()
        advanceUntilIdle()
        coEvery { terminal.backupApp("S1", "com.p", any()) } coAnswers {
            File(thirdArg<String>()).writeText("tar")
            CommandResult(0, emptyList())
        }
        store.backupAppData()
        advanceUntilIdle()
        assertTrue(logs().any { it.startsWith("Backed up com.p to ") })

        coEvery { terminal.backupApp("S1", "com.p", any()) } returns CommandResult(1, emptyList())
        store.backupAppData()
        advanceUntilIdle()
        assertTrue(logs().any { it == "Cannot back up com.p: no data (is it debuggable?)" })
    }

    @Test
    fun `restore checks the archive and reloads the app data`() = run {
        loadAppData()
        advanceUntilIdle()
        store.restoreAppData(File(tmp, "missing.tar"))
        assertTrue(logs().any { it == "Not a file: missing.tar" })

        val tar = File(tmp, "b.tar").apply { writeText("x") }
        coEvery { terminal.restoreApp("S1", "com.p", tar.absolutePath) } returns CommandResult(0, emptyList())
        store.restoreAppData(tar)
        advanceUntilIdle()
        assertTrue(logs().any { it == "Restored com.p from b.tar" })

        coEvery { terminal.restoreApp("S1", "com.p", tar.absolutePath) } returns CommandResult(1, emptyList(), listOf("bad"))
        store.restoreAppData(tar)
        advanceUntilIdle()
        assertTrue(logs().any { it == "Cannot restore: bad" })

        var opened: File? = null
        store.folderOpener = { opened = it }
        store.openAppDataFolder()
        assertTrue(opened!!.path.endsWith("com.p"))
    }

    // File explorer through the store

    @Test
    fun `pulled files folder is created and opened`() = run {
        var opened: File? = null
        store.folderOpener = { opened = it }
        store.openPulledFilesFolder()
        assertEquals(store.filesDir, opened)
        assertTrue(store.filesDir.isDirectory)
    }
}

package store

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import model.BuiltInAction
import model.Annotation
import model.Annotator
import model.AnimationScale
import model.DeveloperOption
import model.CrashDetector
import model.DeviceInfo
import model.Simulation
import model.ExtraType
import model.Gallery
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import model.UpdateChecker
import model.UpdateInfo
import java.awt.datatransfer.DataFlavor
import model.Extras
import model.DefaultRole
import model.Package
import model.RunEmulatorParams
import model.TargetInfo
import pref.preference
import terminal.Terminal
import terminal.process.CommandResult
import ui.navigation.sidebar.MenuItemId
import utils.Escaping
import utils.GlobalHotkeys
import utils.KeysConverter
import model.CustomButton
import model.CustomButtonResult
import model.DeepLink
import model.AppData
import model.AppDataState
import model.PaletteItem
import model.PerfSample
import model.BugReport
import model.DeviceProfile
import model.FileEntry
import model.FileListing
import model.IntentSpec
import model.SavedIntent
import terminal.commands.CmdCommands
import terminal.commands.DumpsysCommands
import terminal.commands.ContentCommands
import terminal.commands.EmulatorCommands
import terminal.commands.PmCommands
import terminal.commands.SimulationCommands
import model.CustomButtonType
import model.Macro
import model.Shortcut
import model.MacroChecks
import model.MacroCli
import model.MacroComposition
import model.MacroFile
import model.MacroPlayOptions
import model.MacroImportReview
import model.MacroPrompt
import model.moved
import java.io.File
import model.MacroRunResult
import model.MacroRunStatus
import model.MacroStep
import model.MacroStepType
import model.MacroVariables
import model.ScreenSize
import model.TouchRecorder
import pref.CustomButtonStore
import pref.DeepLinkStore
import pref.MockLocationStore
import model.MockLocation
import model.NetworkStatus
import model.SensorSummary
import model.PowerControls
import model.SettingsEntry
import model.MockLocations
import terminal.commands.SettingsCommands
import pref.IntentStore
import pref.ProfileStore
import pref.MacroStore
import pref.ShortcutStore
import model.ShortcutAction
import model.ShortcutFile
import model.TrayNotice
import terminal.commands.AmCommands
import terminal.commands.InputCommands
import kotlin.coroutines.CoroutineContext

class AppStore(
    private val terminal: Terminal,
    coroutineScope: CoroutineScope,
    hotkeysFactory: ((Shortcut) -> Unit) -> GlobalHotkeys = ::GlobalHotkeys,
) : CoroutineScope {
    override val coroutineContext: CoroutineContext = coroutineScope.coroutineContext

    companion object {
        const val ALL_DEVICES = "All Devices / Emulators"
        const val PACKAGE_NONE = "Target not selected"
        const val EMULATOR_NONE = "Emulator not selected"
        const val MIN_RECORDED_DELAY_MS = 100L
        const val MAX_SHELL_LINES = 5000
        const val MAX_SHELL_HISTORY = 100
        const val MAX_LOG_LINES = 20_000
        const val EXIT_TIMEOUT_MS = 2_000L
        const val BACKUP_RETENTION_DAYS = 30L
    }

    val version = "1.2.0"

    private var shellLoadZshPref: Boolean by preference("shellLoadZsh", true)
    var disconnectOnExit: Boolean by preference("disconnectOnExit", false)
    private var macroIndependentTimelinesPref: Boolean by preference("macroIndependentTimelines", false)
    private var macroRecordTouchesPref: Boolean by preference("macroRecordTouches", false)
    private var macroRepeatPref: Int by preference("macroRepeat", 1)
    private var macroSpeedPref: Float by preference("macroSpeed", 1f)
    private var macroStopOnErrorPref: Boolean by preference("macroStopOnError", false)
    var state: AppState by mutableStateOf(initialState())
        private set

    private val macroStore by lazy { MacroStore() }
    private val customButtonStore by lazy { CustomButtonStore() }
    private val deepLinkStore by lazy { DeepLinkStore() }
    private val mockLocationStore by lazy { MockLocationStore() }
    private val intentStore by lazy { IntentStore() }
    private val profileStore by lazy { ProfileStore() }
    private val shortcutStore by lazy { ShortcutStore() }
    private val hotkeys = hotkeysFactory { shortcut -> state.shortcuts[shortcut]?.let(::onShortcutTriggered) }
    private var macroPlayJob: Job? = null
    private var macroTouchJob: Job? = null
    private var lastMacroStepAt = 0L
    private var macroRecordScreen: ScreenSize? = null
    private var logcatJob: Job? = null
    private var perfJob: Job? = null
    private var folderPullJob: Job? = null
    private var logcatActivitiesJob: Job? = null
    private var stopKeepListPref: List<String> by preference("stopAllKeepList", emptyList())
    private var favoritePackagesPref: List<String> by preference("favoritePackages", emptyList())
    private var selectedTargetsPref: List<String> by preference("selectedTargets", emptyList())
    private var selectedPackagePref: String by preference("selectedPackage", "")
    private fun convertToPackageList(list: List<String>) = list.map { Package(it) }


    // Callbacks
    private fun updateTargetsList(list: List<TargetInfo>) {
        setState { copy(targetsList = list) }
    }

    // Public
    fun onLaunchedEffect() {
        terminal.setupCallBacks(::log, ::updateTargetsList)

        getDevicesList(true)
        launch { getEmulatorsListClick() }
        launch { getEnvironmentVariables() }
        setState { copy(favoritePackages = convertToPackageList(favoritePackagesPref)) }
        setState { copy(selectedPackage = selectedPackagePref) }
        customButtonStore.seedSamples()
        migrateLegacyShortcuts()
        reloadMacros()
        reloadCustomButtons()
        setState { copy(stopKeepList = stopKeepListPref, savedMockLocations = mockLocationStore.loadAll(), savedDeepLinks = deepLinkStore.loadAll(), savedIntents = intentStore.loadAll(), profiles = profileStore.loadAll()) }
    }

    fun onAppExit() {
        hotkeys.stop()
        if (disconnectOnExit && model.WirelessTargets.count(state.targetsList.map { it.serial }) > 0) {
            kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(EXIT_TIMEOUT_MS) { terminal.disconnectAll() } }
        }
    }

    // State
    private fun initialState() = AppState(
        isShellLoadingZsh = shellLoadZshPref,
        isMacroIndependentTimelines = macroIndependentTimelinesPref,
        isMacroStopOnError = macroStopOnErrorPref,
        macroPlayOptions = MacroPlayOptions(macroRepeatPref, macroSpeedPref),
        isMacroRecordTouches = macroRecordTouchesPref,
    )

    private inline fun setState(update: AppState.() -> AppState) {
        state = state.update()
    }

    data class AppState(
        val updateInfo: UpdateInfo? = null,
        val menuItemSelected: MenuItemId = MenuItemId.DEVICES,
        val targetsList: List<TargetInfo> = emptyList(),
        val packageList: List<Package> = emptyList(),
        val stopKeepList: List<String> = emptyList(),
        val savedMockLocations: List<MockLocation> = emptyList(),
        val selectedTargetsList: List<String> = emptyList(),
        val favoritePackages: List<Package> = emptyList(),
        val emulatorsList: List<String> = emptyList(),
        val selectedPackage: String = PACKAGE_NONE,
        val isDevicesLoading: Boolean = false,
        val isPackagesLoading: Boolean = false,
        val isEmulatorsLoading: Boolean = false,
        val isUserForwardInputEnabled: Boolean = false,
        val isLogsAlwaysShown: Boolean = false,
        val isRecording: Boolean = false,
        val isFilePickerShown: Boolean = false,
        val adbLogs: List<String> = listOf(),
        val logcatLogs: List<String> = listOf(),
        val environmentVariables: Map<String, String> = mapOf(),
        val isLogcatRunning: Boolean = false,
        val isLogcatActivitiesRunning: Boolean = false,
        val isAdbAccessOk: Status = Status.UNKNOWN,
        val isEmulatorAccessOk: Status = Status.UNKNOWN,
        val isScrcpyAccessOk: Status = Status.UNKNOWN,
        val scrcpyResolvedPath: String = "",
        val deviceProps: List<String> = listOf(),
        val deviceFeatures: List<String> = listOf(),
        val permissions: List<String> = listOf(),
        val launchExtras: List<Extras> = listOf(),
        val isMacroRecording: Boolean = false,
        val isMacroPlaying: Boolean = false,
        val isMacroIndependentTimelines: Boolean = false,
        val isMacroStopOnError: Boolean = false,
        val macroPlayOptions: MacroPlayOptions = MacroPlayOptions(),
        val isMacroRecordTouches: Boolean = false,
        val macroRunResults: List<MacroRunResult> = listOf(),
        val macroPrompt: MacroPrompt? = null,
        val macroImportReview: MacroImportReview? = null,
        val macroSteps: List<MacroStep> = listOf(),
        val macros: List<Macro> = listOf(),
        val customButtons: List<CustomButton> = listOf(),
        val shortcuts: Map<Shortcut, ShortcutAction> = mapOf(),
        /** Main.kt shows or hides the window each time this changes. */
        val windowToggleCount: Int = 0,
        val trayNotice: TrayNotice? = null,
        val galleryFiles: List<File> = listOf(),
        val deviceInfo: Map<String, DeviceInfo> = mapOf(),
        val customButtonResult: CustomButtonResult? = null,
        val savedDeepLinks: List<DeepLink> = listOf(),
        val savedIntents: List<SavedIntent> = listOf(),
        val profiles: List<DeviceProfile> = listOf(),
        val files: FileListing = FileListing(),
        val wirelessHint: String? = null,
        val folderPull: model.FolderPullState = model.FolderPullState(),
        val appData: AppDataState = AppDataState(),
        val paletteOpen: Boolean = false,
        val perfRunning: Boolean = false,
        val perfSamples: List<PerfSample> = emptyList(),
        val computerShellOutput: List<String> = listOf(),
        val computerShellHistory: List<String> = listOf(),
        val deviceShellOutput: List<String> = listOf(),
        val deviceShellHistory: List<String> = listOf(),
        val shellWorkDir: String = System.getProperty("user.home"),
        val isShellRunning: Boolean = false,
        val isShellOnDevice: Boolean = false,
        val isShellLoadingZsh: Boolean = true,
        val shellDeviceDir: String = "/sdcard",
        val avdDevices: List<String> = listOf(),
        val systemImages: List<String> = listOf(),
        val isAvdBusy: Boolean = false,
        val isSystemImageInstalling: Boolean = false,
        val systemImageInstallStatus: String = ""
    ) {
        val shellOutput: List<String> get() = if (isShellOnDevice) deviceShellOutput else computerShellOutput
        val shellHistory: List<String> get() = if (isShellOnDevice) deviceShellHistory else computerShellHistory
    }

    // Logs
    fun clearAdbLogs() {
        setState { copy(adbLogs = listOf()) }
    }

    private fun log(log: String) {
        setState { copy(adbLogs = (adbLogs + log).takeLast(MAX_LOG_LINES)) }
    }

    // Macros
    private fun textCommand(value: String) =
        InputCommands.sendTextCommand(Escaping.inputTextArgument(value))

    private fun recordMacroCommand(command: String) = recordMacroStep(MacroStep.Command(command))

    // [startedAt] is when the action began; a recorded swipe or long press ends later than it starts
    private fun recordMacroStep(step: MacroStep, startedAt: Long = System.currentTimeMillis()) {
        if (!state.isMacroRecording) return
        val now = System.currentTimeMillis()
        val gap = startedAt - lastMacroStepAt
        lastMacroStepAt = now
        val steps = ArrayList(state.macroSteps)
        if (steps.isNotEmpty() && gap >= MIN_RECORDED_DELAY_MS) steps.add(MacroStep.Delay(gap))
        steps.add(step)
        setState { copy(macroSteps = steps) }
    }

    fun onMacroRecordToggle() {
        macroTouchJob?.cancel()
        macroTouchJob = null
        if (state.isMacroRecording) {
            setState { copy(isMacroRecording = false) }
            return
        }
        lastMacroStepAt = System.currentTimeMillis()
        macroRecordScreen = null
        setState { copy(isMacroRecording = true, macroSteps = emptyList()) }
        // Taps typed in pixels are recorded as screen fractions of the first target
        launch {
            val serial = terminal.resolveTargets(state.selectedTargetsList).firstOrNull() ?: return@launch
            macroRecordScreen = terminal.screenSizes(listOf(serial))[serial]
            if (state.isMacroRecordTouches && state.isMacroRecording) recordDeviceTouches(serial)
        }
    }

    // Streams getevent from the device until recording stops, turning finger gestures into tap and swipe steps
    private fun recordDeviceTouches(serial: String) {
        macroTouchJob = launch {
            val device = terminal.touchDevice(serial)
            if (device == null) {
                log("Touches not recorded: no touchscreen found on $serial (getevent -lp)")
                return@launch
            }
            log("Recording touches made on $serial")
            val recorder = TouchRecorder(device)
            terminal.streamTouches(serial, device) { line ->
                val touch = recorder.feed(line) ?: return@streamTouches
                val startedAt = System.currentTimeMillis() - touch.durationMs
                launch { recordMacroStep(touch.step, startedAt) }
            }
        }
    }

    fun setMacroRecordTouches(enabled: Boolean) {
        macroRecordTouchesPref = enabled
        setState { copy(isMacroRecordTouches = enabled) }
    }

    fun addMacroDelay(ms: Long) {
        if (ms <= 0) return
        setState { copy(macroSteps = macroSteps + MacroStep.Delay(ms)) }
    }

    fun addMacroCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        setState { copy(macroSteps = macroSteps + MacroStep.Command(trimmed)) }
    }

    /** Adds a step of [type] built from editor [text]; returns false when the text is not valid for that type. */
    fun addMacroStep(type: MacroStepType, text: String): Boolean {
        val step = type.create(text) ?: return false
        setState { copy(macroSteps = macroSteps + step) }
        return true
    }

    fun moveMacroStep(from: Int, to: Int) {
        setState { copy(macroSteps = macroSteps.moved(from, to)) }
    }

    fun updateMacroStep(index: Int, step: MacroStep) {
        if (index !in state.macroSteps.indices) return
        val valid = when (step) {
            is MacroStep.Command -> step.command.isNotBlank()
            is MacroStep.Delay -> step.ms > 0
            is MacroStep.Adb -> step.args.isNotBlank()
            is MacroStep.Local -> step.command.isNotBlank()
            is MacroStep.LaunchApp -> step.packageName.isNotBlank()
            is MacroStep.StopApp -> step.packageName.isNotBlank()
            is MacroStep.Tap, is MacroStep.Swipe, is MacroStep.Screenshot -> true
            is MacroStep.Wait -> step.target.isNotBlank() && step.timeoutSec > 0
            is MacroStep.Assert -> step.target.isNotBlank()
            is MacroStep.RunMacro -> step.name.isNotBlank()
        }
        if (!valid) return
        setState { copy(macroSteps = macroSteps.mapIndexed { i, s -> if (i == index) step else s }) }
    }

    /** The CLI one-liner for [steps], or null when a nested macro is missing or calls itself. */
    fun macroCliCommand(steps: List<MacroStep>): String? {
        val expanded = expandMacro(steps) ?: return null
        return MacroCli.oneLiner(expanded.steps, state.selectedTargetsList, selectedPackageOrNull(), state.macroPlayOptions)
    }

    /** Inlines `macro:` steps with the saved macros; logs and returns null on a missing macro or a cycle. */
    private fun expandMacro(steps: List<MacroStep>): MacroComposition.Expanded? =
        MacroComposition.expand(steps) { name -> state.macros.firstOrNull { it.name == name }?.steps }
            .onFailure { log("Macro cannot run: ${it.message}") }
            .getOrNull()

    private fun selectedPackageOrNull() = state.selectedPackage.takeIf { it.isNotBlank() && it != PACKAGE_NONE }

    fun removeMacroStep(index: Int) {
        if (index !in state.macroSteps.indices) return
        setState { copy(macroSteps = macroSteps.filterIndexed { i, _ -> i != index }) }
    }

    fun clearMacroSteps() {
        setState { copy(macroSteps = emptyList()) }
    }

    fun saveMacro(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || state.macroSteps.isEmpty()) {
            log("Macro needs a name and at least one step")
            return
        }
        if (!macroStore.save(Macro(trimmed, state.macroSteps))) {
            log("Macro is too long or its name is invalid")
            return
        }
        reloadMacros()
    }

    private fun reloadMacros() {
        val shortcuts = shortcutStore.loadAll()
        setState { copy(macros = macroStore.loadAll().map { it.withShortcut(shortcuts) }) }
        updateHotkeys()
    }

    private fun Macro.withShortcut(all: Map<Shortcut, ShortcutAction>) =
        copy(shortcut = all.entries.firstOrNull { it.value == ShortcutAction.Macro(name) }?.key)

    private fun CustomButton.withShortcut(all: Map<Shortcut, ShortcutAction>) =
        copy(shortcut = all.entries.firstOrNull { it.value == ShortcutAction.CustomButton(name) }?.key)

    // Shortcuts of buttons and macros used to be stored with them, move them to the ShortcutStore once
    private fun migrateLegacyShortcuts() {
        val buttons = customButtonStore.loadAll()
        if (shortcutStore.migrateLegacy(buttons)) {
            buttons.filter { it.shortcut != null }.forEach { customButtonStore.save(it) }
        }
    }

    private fun updateHotkeys() {
        val shortcuts = shortcutStore.loadAll()
        setState { copy(shortcuts = shortcuts) }
        hotkeys.update(shortcuts.keys, ::log)
    }

    /** Gives [action] the [shortcut] or removes it when null. Returns false when another action owns it. */
    fun assignShortcut(action: ShortcutAction, shortcut: Shortcut?): Boolean {
        val owner = shortcut?.let { state.shortcuts[it] }
        if (owner != null && owner != action) {
            log("Shortcut $shortcut is already used by ${owner.label()}")
            return false
        }
        shortcutStore.set(action, shortcut)
        reloadMacros()
        reloadCustomButtons()
        return true
    }

    /** Main.kt reports whether the window is shown and focused. Shortcuts notify through the tray when it is not. */
    fun setWindowActive(active: Boolean) {
        isWindowActive = active
    }

    private var isWindowActive = true
    private var noticeCount = 0
    private var notifyMacroFinish: String? = null

    private fun notify(title: String, message: String, isError: Boolean) {
        val id = ++noticeCount
        setState { copy(trayNotice = TrayNotice(id, title, message, isError)) }
    }

    private fun onShortcutTriggered(action: ShortcutAction) {
        if (isWindowActive) {
            runShortcutAction(action)
            return
        }
        val title = action.displayName()
        val logsBefore = state.adbLogs.size
        when (action) {
            is ShortcutAction.CustomButton ->
                state.customButtons.firstOrNull { it.name == action.name }
                    ?.let { runCustomButton(it) { ok, text -> notify(title, text, !ok) } }
                    ?: notify(title, "Button not found", true)
            is ShortcutAction.Macro -> {
                notifyMacroFinish = title
                runShortcutAction(action)
                if (!state.isMacroPlaying) notifyMacroFinish = null
            }
            is ShortcutAction.BuiltIn -> {
                runShortcutAction(action)
                val problem = state.adbLogs.drop(logsBefore).lastOrNull()
                notify(title, problem ?: "Done", problem != null)
            }
        }
    }

    private fun ShortcutAction.displayName() = when (this) {
        is ShortcutAction.BuiltIn -> BuiltInAction.fromId(id)?.title ?: id
        is ShortcutAction.CustomButton -> name
        is ShortcutAction.Macro -> name
    }

    fun clearTrayNotice() {
        setState { copy(trayNotice = null) }
    }

    fun runShortcutAction(action: ShortcutAction) {
        when (action) {
            is ShortcutAction.CustomButton -> state.customButtons.firstOrNull { it.name == action.name }?.let(::runCustomButton)
            is ShortcutAction.Macro -> state.macros.firstOrNull { it.name == action.name }?.let { playMacro(it.steps) }
            is ShortcutAction.BuiltIn -> BuiltInAction.fromId(action.id)?.let(::runBuiltInAction)
                ?: log("Unknown action '${action.id}'")
        }
    }

    // Toggles are remembered here because the device state is not read back
    private var darkModeOn = false
    private var autoRotationOn = true
    private var airplaneModeOn = false

    internal var clipboardReader: () -> String? = {
        runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
        }.getOrNull()
    }

    fun runBuiltInAction(action: BuiltInAction) {
        when (action) {
            BuiltInAction.PLAY_STOP_MACRO -> if (state.isMacroPlaying) stopMacro() else playMacro(state.macroSteps)
            BuiltInAction.TOGGLE_MACRO_RECORDING -> onMacroRecordToggle()
            BuiltInAction.SCREENSHOT -> onSnapClick()
            BuiltInAction.TOGGLE_SCREEN_RECORDING -> onRecordClick()
            BuiltInAction.RESTART_APP -> onRestartClick()
            BuiltInAction.STOP_THIRD_PARTY_APPS -> stopThirdPartyApps()
            BuiltInAction.KILL_BACKGROUND_PROCESSES -> killBackgroundProcesses()
            BuiltInAction.CLEAR_DATA_AND_RESTART -> onClearAndRestartClick()
            BuiltInAction.SWITCH_PROFILE -> switchToNextProfile()
            BuiltInAction.MIRROR_SCREEN -> mirrorScreen()
            BuiltInAction.BACK -> onBackClick()
            BuiltInAction.HOME -> onHomeClick()
            BuiltInAction.RECENTS -> onRecentClick()
            BuiltInAction.POWER -> onPowerClick()
            BuiltInAction.OPEN_DEEP_LINK_FROM_CLIPBOARD -> onOpenDeepLink(clipboardReader().orEmpty())
            BuiltInAction.TYPE_CLIPBOARD_TEXT -> {
                val text = clipboardReader()
                if (text.isNullOrEmpty()) log("The clipboard has no text") else onSendTextClick(text)
            }
            BuiltInAction.TOGGLE_DARK_MODE -> {
                darkModeOn = !darkModeOn
                if (darkModeOn) onNightClick() else onDayClick()
            }
            BuiltInAction.TOGGLE_ROTATION -> {
                autoRotationOn = !autoRotationOn
                if (autoRotationOn) onRotationAutoTurnOn() else onRotationAutoTurnOff()
            }
            BuiltInAction.TOGGLE_AIRPLANE_MODE -> {
                airplaneModeOn = !airplaneModeOn
                if (airplaneModeOn) onAirplaneOn() else onAirplaneOff()
            }
            BuiltInAction.BUG_REPORT_BUNDLE -> createBugReport()
            BuiltInAction.TOGGLE_WINDOW -> setState { copy(windowToggleCount = windowToggleCount + 1) }
        }
    }

    /** Removes every global shortcut. */
    fun resetShortcuts() {
        shortcutStore.clearAll()
        reloadMacros()
        reloadCustomButtons()
    }

    fun exportShortcuts(path: String) {
        if (state.shortcuts.isEmpty()) {
            log("No shortcuts to export")
            return
        }
        runCatching { utils.SafeFiles.writeTextAtomic(File(path), ShortcutFile.encode(state.shortcuts)) }
            .onSuccess { log("Exported ${state.shortcuts.size} shortcut(s) to $path") }
            .onFailure { log("Shortcut export failed: ${it.message}") }
    }

    /** Applies the file on top of the current shortcuts. Entries for unknown actions or taken keys are skipped. */
    fun importShortcuts(path: String) {
        val (entries, invalid) = runCatching { ShortcutFile.decode(File(path).readText()) }
            .getOrElse {
                log("Shortcut import failed: ${it.message}")
                return
            }
        fun exists(action: ShortcutAction) = when (action) {
            is ShortcutAction.CustomButton -> state.customButtons.any { it.name == action.name }
            is ShortcutAction.Macro -> state.macros.any { it.name == action.name }
            is ShortcutAction.BuiltIn -> BuiltInAction.fromId(action.id) != null
        }
        var imported = 0
        entries.forEach { (action, shortcut) ->
            val owner = state.shortcuts[shortcut]
            when {
                !exists(action) -> log("Skipped ${action.label()}: it does not exist here")
                owner != null && owner != action -> log("Skipped $shortcut for ${action.label()}: used by ${owner.label()}")
                else -> {
                    shortcutStore.set(action, shortcut)
                    imported++
                    updateHotkeys()
                }
            }
        }
        reloadMacros()
        reloadCustomButtons()
        log("Imported $imported shortcut(s) from $path" + if (invalid > 0) ", $invalid unreadable line(s) skipped" else "")
    }

    fun setMacroShortcut(name: String, shortcut: Shortcut?) {
        if (state.macros.none { it.name == name }) return
        assignShortcut(ShortcutAction.Macro(name), shortcut)
    }

    fun deleteMacro(name: String) {
        macroStore.delete(name)
        shortcutStore.clear(ShortcutAction.Macro(name))
        reloadMacros()
    }

    fun exportMacros(names: Set<String>, path: String) {
        val toExport = state.macros.filter { names.isEmpty() || it.name in names }
        if (toExport.isEmpty()) {
            log("No macros to export")
            return
        }
        runCatching { utils.SafeFiles.writeTextAtomic(File(path), MacroFile.encode(toExport)) }
            .onSuccess { log("Exported ${toExport.size} macro(s) to $path") }
            .onFailure { log("Macro export failed: ${it.message}") }
    }

    fun importMacros(path: String) {
        val imported = runCatching { MacroFile.decode(File(path).readText()) }
            .getOrElse {
                log("Macro import failed: ${it.message}")
                return
            }
        val hostSteps = imported.flatMap { macro -> macro.steps.filter { it is MacroStep.Local || it is MacroStep.Adb }.map { macro.name to it } }
        if (hostSteps.isNotEmpty()) {
            // Local and adb steps run on this computer, so the user must see them before they are saved
            val lines = hostSteps.map { (name, step) ->
                "$name: " + when (step) {
                    is MacroStep.Local -> "computer: ${step.command}"
                    is MacroStep.Adb -> "adb ${(step as MacroStep.Adb).args}"
                    else -> ""
                }
            }
            setState { copy(macroImportReview = MacroImportReview(path, imported, lines)) }
            return
        }
        saveImportedMacros(imported, path)
    }

    fun confirmMacroImport(approved: Boolean) {
        val review = state.macroImportReview ?: return
        setState { copy(macroImportReview = null) }
        if (approved) saveImportedMacros(review.macros, review.path) else log("Macro import cancelled")
    }

    private fun saveImportedMacros(imported: List<Macro>, path: String) {
        val saved = imported.count { macroStore.save(it) }
        if (saved < imported.size) log("${imported.size - saved} macro(s) skipped: too long or invalid name")
        log("Imported $saved macro(s) from $path (existing macros with the same name were replaced)")
        reloadMacros()
    }

    fun loadMacroToEditor(macro: Macro) {
        setState { copy(macroSteps = macro.steps, isMacroRecording = false) }
    }

    /** Plays [steps]; when they use `${text:...}` values that are not in [texts], asks for them first. */
    fun playMacro(steps: List<MacroStep>, texts: Map<String, String> = emptyMap()) {
        if (state.isMacroPlaying || state.isMacroRecording || steps.isEmpty()) return
        val expanded = expandMacro(steps) ?: return
        val missing = MacroVariables.textLabels(expanded.steps) - texts.keys
        if (missing.isNotEmpty()) {
            setState { copy(macroPrompt = MacroPrompt(steps, missing)) }
            return
        }
        val packageName = selectedPackageOrNull()
        if (packageName == null && MacroVariables.usesPackage(expanded.steps)) {
            log("Macro not played: select a package for \${package}")
            return
        }
        val resolved = expanded.steps.map { MacroVariables.resolve(it, packageName, texts) }
        val origins = expanded.origins
        setState { copy(isMacroPlaying = true, macroRunResults = emptyList()) }
        macroPlayJob = launch {
            try {
                val serials = terminal.resolveTargets(state.selectedTargetsList)
                if (serials.isEmpty()) {
                    log("Macro not played: no device connected")
                    return@launch
                }
                val startedAt = System.currentTimeMillis()
                setState { copy(macroRunResults = serials.map { MacroRunResult(it) }) }
                if (MacroChecks.needsStartMark(resolved)) {
                    terminal.runScriptPerDevice(serials.associateWith { MacroChecks.MARK_START }, 30)
                }
                if (state.isMacroIndependentTimelines) {
                    coroutineScope {
                        serials.forEach { serial -> launch { replayMacro(resolved, origins, listOf(serial), startedAt) } }
                    }
                } else {
                    replayMacro(resolved, origins, serials, startedAt)
                }
            } finally {
                notifyMacroFinish?.let { title ->
                    notifyMacroFinish = null
                    val failed = state.macroRunResults.count { it.status != MacroRunStatus.PASSED }
                    notify(title, if (failed == 0) "Macro finished" else "Macro failed on $failed device(s)", failed > 0)
                }
                setState {
                    copy(
                        isMacroPlaying = false,
                        macroRunResults = macroRunResults.map {
                            if (it.status == MacroRunStatus.RUNNING) it.copy(status = MacroRunStatus.STOPPED) else it
                        },
                    )
                }
            }
        }
    }

    fun answerMacroPrompt(values: Map<String, String>?) {
        val prompt = state.macroPrompt ?: return
        setState { copy(macroPrompt = null) }
        if (values != null) playMacro(prompt.steps, values)
    }

    // With Stop on error a device that fails a step skips the rest of the macro; the others continue
    // [origins] maps each expanded step to the step of the played macro that results report
    private suspend fun replayMacro(steps: List<MacroStep>, origins: List<Int>, serials: List<String>, startedAt: Long) {
        val options = state.macroPlayOptions
        var active = serials
        // Screen sizes are read once per run, the first time a tap or swipe needs them
        val screens = mutableMapOf<String, ScreenSize?>()
        var run = 0
        while (active.isNotEmpty() && (options.loop || run < options.repeat)) {
            run++
            active = replayMacroOnce(steps, origins, active, startedAt, screens, options, run)
            active.forEach { updateMacroRun(it) { copy(runs = runs + 1) } }
            yield()
        }
        active.forEach { finishMacroRun(it, startedAt) }
    }

    /** Plays [steps] once and returns the devices that are still active. */
    private suspend fun replayMacroOnce(
        steps: List<MacroStep>,
        origins: List<Int>,
        serials: List<String>,
        startedAt: Long,
        screens: MutableMap<String, ScreenSize?>,
        options: MacroPlayOptions,
        run: Int,
    ): List<String> {
        var active = serials
        for ((expandedIndex, step) in steps.withIndex()) {
            if (active.isEmpty()) break
            val index = origins[expandedIndex]
            when (step) {
                is MacroStep.Delay -> delay(options.delayMs(step.ms))
                is MacroStep.RunMacro -> error("Macro steps are expanded before playback")
                is MacroStep.Command, is MacroStep.Tap, is MacroStep.Swipe, is MacroStep.Adb, is MacroStep.Local,
                is MacroStep.LaunchApp, is MacroStep.StopApp, is MacroStep.Screenshot, is MacroStep.Wait,
                is MacroStep.Assert -> {
                    val results = runMacroStep(step, active, screens)
                    val failed = results.filterValues { !it.isSuccess }.keys
                    results.forEach { (serial, result) ->
                        if (!result.isSuccess) {
                            log("Macro step ${index + 1} failed on $serial (exit ${result.exitCode})")
                        }
                        updateMacroRun(serial) {
                            copy(
                                failedStepIndex = failedStepIndex ?: index.takeIf { !result.isSuccess },
                                failedRun = failedRun ?: run.takeIf { !result.isSuccess },
                                // Keep the failing step's output once a device has failed
                                lastOutput = if (failedStepIndex != null) lastOutput
                                else result.lines.ifEmpty { lastOutput },
                            )
                        }
                    }
                    if (state.isMacroStopOnError && failed.isNotEmpty()) {
                        failed.forEach { finishMacroRun(it, startedAt) }
                        active = active - failed
                    }
                }
            }
        }
        return active
    }

    private suspend fun runMacroStep(
        step: MacroStep,
        serials: List<String>,
        screens: MutableMap<String, ScreenSize?>,
    ): Map<String, CommandResult> {
        if (MacroVariables.usesSerial(step)) {
            // Each device gets its own copy of the step with ${serial} filled in
            return coroutineScope {
                serials.map { serial ->
                    async { runMacroStep(MacroVariables.withSerial(step, serial), listOf(serial), screens) }
                }.awaitAll().fold(emptyMap()) { all, one -> all + one }
            }
        }
        when (step) {
            is MacroStep.Adb -> return terminal.runAdbParallel(serials, step.args)
            is MacroStep.Local -> {
                // Runs once on the computer; its result counts for every device
                val result = terminal.runLocalWithStatus(step.command)
                return serials.associateWith { result }
            }

            is MacroStep.Screenshot -> {
                val stamp = System.currentTimeMillis()
                return terminal.screenshots(serials) { step.fileName(it, stamp) }
            }

            is MacroStep.Command, is MacroStep.LaunchApp, is MacroStep.StopApp ->
                return terminal.runShellParallel(serials, step.shellCommand(null)!!)

            is MacroStep.Wait, is MacroStep.Assert -> {
                val script = MacroChecks.script(step)!!
                return terminal.runScriptPerDevice(serials.associateWith { script }, MacroChecks.hostTimeoutSeconds(step))
            }

            is MacroStep.Delay, is MacroStep.RunMacro -> return emptyMap()
            is MacroStep.Tap, is MacroStep.Swipe -> {}
        }
        val missing = serials.filter { it !in screens }
        if (missing.isNotEmpty()) screens.putAll(terminal.screenSizes(missing))
        val ready = serials.mapNotNull { serial -> step.shellCommand(screens[serial])?.let { serial to it } }.toMap()
        val unknownSize = (serials - ready.keys).associateWith {
            CommandResult(-1, emptyList(), listOf("Could not read the screen size (adb shell wm size)"))
        }
        return unknownSize + terminal.runShellPerDevice(ready)
    }

    private fun finishMacroRun(serial: String, startedAt: Long) = updateMacroRun(serial) {
        copy(
            status = if (failedStepIndex == null) MacroRunStatus.PASSED else MacroRunStatus.FAILED,
            durationMs = System.currentTimeMillis() - startedAt,
        )
    }

    private fun updateMacroRun(serial: String, change: MacroRunResult.() -> MacroRunResult) {
        setState { copy(macroRunResults = macroRunResults.map { if (it.serial == serial) it.change() else it }) }
    }

    fun setMacroStopOnError(enabled: Boolean) {
        macroStopOnErrorPref = enabled
        setState { copy(isMacroStopOnError = enabled) }
    }

    fun setMacroPlayOptions(options: MacroPlayOptions) {
        macroRepeatPref = options.repeat
        macroSpeedPref = options.speed
        setState { copy(macroPlayOptions = options) }
    }

    fun setMacroIndependentTimelines(enabled: Boolean) {
        macroIndependentTimelinesPref = enabled
        setState { copy(isMacroIndependentTimelines = enabled) }
    }

    fun stopMacro() {
        macroPlayJob?.cancel()
    }

    // Custom buttons
    private fun reloadCustomButtons() {
        val shortcuts = shortcutStore.loadAll()
        val buttons = customButtonStore.loadAll().map { it.withShortcut(shortcuts) }
        setState { copy(customButtons = buttons) }
        updateHotkeys()
    }

    fun saveCustomButton(button: CustomButton, replacedName: String? = null) {
        if (button.name.isBlank() || button.command.isBlank()) {
            log("Custom button needs a name and a command")
            return
        }
        val action = ShortcutAction.CustomButton(button.name)
        val owner = button.shortcut?.let { state.shortcuts[it] }
        if (owner != null && owner != action && owner != replacedName?.let { ShortcutAction.CustomButton(it) }) {
            log("Shortcut ${button.shortcut} is already used by ${owner.label()}")
            return
        }
        if (!customButtonStore.save(button)) {
            log("Custom button is too long or its name is invalid")
            return
        }
        if (replacedName != null && replacedName != button.name) {
            customButtonStore.delete(replacedName)
            shortcutStore.clear(ShortcutAction.CustomButton(replacedName))
        }
        shortcutStore.set(action, button.shortcut)
        reloadCustomButtons()
    }

    fun deleteCustomButton(name: String) {
        customButtonStore.delete(name)
        shortcutStore.clear(ShortcutAction.CustomButton(name))
        reloadCustomButtons()
    }

    fun runCustomButton(button: CustomButton, onFinished: ((ok: Boolean, text: String) -> Unit)? = null) {
        setState { copy(customButtonResult = CustomButtonResult(button, emptyList(), isRunning = true)) }
        launch {
            val lines = runCatching {
                when (button.type) {
                    CustomButtonType.ADB_SHELL -> terminal.runShellWithOutput(state.selectedTargetsList, button.command)
                    CustomButtonType.LOCAL_SHELL -> terminal.runLocal(button.command)
                    CustomButtonType.TERMINAL -> {
                        terminal.openInTerminal(button.command)
                        listOf("Opened in a new Terminal window")
                    }
                }
            }.getOrElse { listOf("Error: ${it.message}") }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf("Done, the command printed nothing") }
            setState { copy(customButtonResult = CustomButtonResult(button, lines, isRunning = false)) }
            onFinished?.invoke(lines.none { it.startsWith("Error:") }, lines.last())
        }
    }

    fun clearCustomButtonResult() {
        setState { copy(customButtonResult = null) }
    }

    // Shell
    private var shellJob: Job? = null

    private fun appendShellLines(lines: List<String>, onDevice: Boolean = state.isShellOnDevice) {
        setState {
            if (onDevice) copy(deviceShellOutput = (deviceShellOutput + lines).takeLast(MAX_SHELL_LINES))
            else copy(computerShellOutput = (computerShellOutput + lines).takeLast(MAX_SHELL_LINES))
        }
    }

    fun clearShellOutput() {
        setState { if (isShellOnDevice) copy(deviceShellOutput = listOf()) else copy(computerShellOutput = listOf()) }
    }

    fun runShellCommand(input: String) {
        val command = input.trim()
        if (command.isEmpty() || state.isShellRunning) return
        setState {
            if (isShellOnDevice) copy(deviceShellHistory = (deviceShellHistory - command + command).takeLast(MAX_SHELL_HISTORY))
            else copy(computerShellHistory = (computerShellHistory - command + command).takeLast(MAX_SHELL_HISTORY))
        }
        if (command == "clear") {
            clearShellOutput()
            return
        }
        appendShellLines(listOf("$ $command"))

        val onDevice = state.isShellOnDevice
        val serials = state.selectedTargetsList
        if (onDevice && serials.isEmpty()) {
            appendShellLines(listOf("Error: select a target first (Devices page)"))
            return
        }
        val isCd = command == "cd" || command.startsWith("cd ")
        if (!onDevice && isCd && !terminal.usesPersistentShell) {
            changeShellDir(command.removePrefix("cd").trim())
            return
        }

        setState { copy(isShellRunning = true) }
        shellJob = launch {
            try {
                val onLine = { line: String -> appendShellLines(listOf(line), onDevice) }
                val exitCode = if (onDevice && isCd) {
                    val arg = command.removePrefix("cd").trim().ifEmpty { "/sdcard" }
                    val lines = mutableListOf<String>()
                    val code = terminal.runDeviceShellStreaming(
                        serials.take(1),
                        "cd '${state.shellDeviceDir}' && cd $arg && pwd",
                    ) { lines.add(it) }
                    if (code == 0 && lines.isNotEmpty()) {
                        setState { copy(shellDeviceDir = lines.last().trim()) }
                    } else {
                        lines.forEach(onLine)
                    }
                    code
                } else if (onDevice) {
                    terminal.runDeviceShellStreaming(serials, "cd '${state.shellDeviceDir}' && $command", onLine)
                } else {
                    terminal.runShellStreaming(command, state.shellWorkDir, state.isShellLoadingZsh, onLine)
                        .also { terminal.shellDir?.let { dir -> setState { copy(shellWorkDir = dir) } } }
                }
                if (exitCode != 0) appendShellLines(listOf("[exit code $exitCode]"), onDevice)
            } catch (e: CancellationException) {
                appendShellLines(listOf("[stopped]"), onDevice)
                throw e
            } catch (e: Exception) {
                appendShellLines(listOf("Error: ${e.message}"), onDevice)
            } finally {
                setState { copy(isShellRunning = false) }
            }
        }
    }

    fun setShellLoadingZsh(enabled: Boolean) {
        shellLoadZshPref = enabled
        setState { copy(isShellLoadingZsh = enabled) }
    }

    fun setShellOnDevice(onDevice: Boolean) {
        if (state.isShellRunning) return
        setState { copy(isShellOnDevice = onDevice) }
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
            else -> File(state.shellWorkDir, raw)
        }.let { runCatching { it.canonicalFile }.getOrDefault(it) }
        if (target.isDirectory) {
            setState { copy(shellWorkDir = target.path) }
        } else {
            appendShellLines(listOf("cd: no such directory: $raw"))
        }
    }

    // Navigation
    fun showPage(menuItemId: MenuItemId) {
        setState { copy(menuItemSelected = menuItemId) }
    }

    // State checks
    fun isBottomLogsShown() = state.isLogsAlwaysShown && state.menuItemSelected != MenuItemId.LOGS


    // User Actions
    fun onGetEnvironmentVariables() {
        launch {
            getEnvironmentVariables()
        }
    }

    fun getDevicesList(isLaunchedEffect: Boolean = false) = launch {
        setState {
            copy(
                isDevicesLoading = true,
                targetsList = emptyList(),
                selectedTargetsList = emptyList()
            )
        }
        terminal.devicesInfo()
        delay(200)
        setState { copy(isDevicesLoading = false) }

        addSelectedTargetsIfConnected(isLaunchedEffect)
    }

    private fun addSelectedTargetsIfConnected(isLaunchedEffect: Boolean) {
        if (isLaunchedEffect) {
            val newSelectedList = arrayListOf<String>()
            state.targetsList.forEach {
                if (selectedTargetsPref.contains(it.serial)) {
                    newSelectedList.add(it.serial)
                }
            }
            setState { copy(selectedTargetsList = newSelectedList) }
        }
    }


    fun onTargetClick(device: TargetInfo, isSelected: Boolean) {
        if (device.serial == ALL_DEVICES) {
            setState { copy(selectedTargetsList = emptyList()) }
            selectedTargetsPref = emptyList()
            return
        }
        if (isSelected) {
            setState { copy(selectedTargetsList = selectedTargetsList + device.serial) }
        } else {
            setState { copy(selectedTargetsList = selectedTargetsList - device.serial) }
        }
        selectedTargetsPref = state.selectedTargetsList
    }

    fun onGetPackageListClick(selectedOption: String) {
        if (state.selectedTargetsList.isEmpty()) {
            log("Can't get packages. No target selected")
            return
        }
        if (state.selectedTargetsList.size > 1) {
            log("Multiple target selected. Getting packages from: ${state.selectedTargetsList[0]}")
        }
        launch {
            setState {
                copy(
                    isPackagesLoading = true,
                    packageList = emptyList(),
                    selectedPackage = PACKAGE_NONE
                )
            }
            val packagesList = terminal.packages(state.selectedTargetsList[0], selectedOption)
            delay(200)
            setState { copy(isPackagesLoading = false, packageList = packagesList) }
        }
    }

    fun getEmulatorsListClick() {
        launch {
            setState { copy(isEmulatorsLoading = true, emulatorsList = emptyList()) }
            val emulatorsList = terminal.emulators()
            delay(200)
            setState { copy(isEmulatorsLoading = false, emulatorsList = emulatorsList) }
        }
    }

    fun onPackageClick(pckg: Package) {
        setState { copy(selectedPackage = pckg.name) }
        selectedPackagePref = pckg.name
    }

    fun onOpenClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.openPackage(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onApkPath() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.getApkPath(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onCloseClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.closePackage(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onRestartClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch {
            terminal.closePackage(state.selectedPackage, state.selectedTargetsList)
            delay(100)
            terminal.openPackage(state.selectedPackage, state.selectedTargetsList)
        }
    }

    fun onClearDataClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.clearData(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onClearAndRestartClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch {
            terminal.closePackage(state.selectedPackage, state.selectedTargetsList)
            terminal.clearData(state.selectedPackage, state.selectedTargetsList)
            delay(100)
            terminal.openPackage(state.selectedPackage, state.selectedTargetsList)
        }
    }

    fun onUninstallClick() {
        if (state.selectedPackage == PACKAGE_NONE) return

        launch { terminal.uninstall(state.selectedPackage, state.selectedTargetsList) }
    }

    fun stopThirdPartyApps() {
        launch {
            val results = terminal.stopThirdPartyApps(
                state.selectedTargetsList,
                favoritePackagesPref,
                stopKeepListPref,
            )
            if (results.isEmpty()) log("No device to stop apps on")
            results.forEach { (serial, count) -> log("Stopped $count apps on $serial") }
        }
    }

    fun killBackgroundProcesses() {
        launch { terminal.killBackgroundProcesses(state.selectedTargetsList) }
    }

    fun toggleStopKeep(packageName: String) {
        stopKeepListPref = if (packageName in stopKeepListPref) stopKeepListPref - packageName else stopKeepListPref + packageName
        setState { copy(stopKeepList = stopKeepListPref) }
    }

    fun onDisablePackageClick(packageName: String = state.selectedPackage) {
        if (packageName == PACKAGE_NONE) return
        launch { terminal.disablePackage(packageName, state.selectedTargetsList) }
    }

    fun onEnablePackageClick(packageName: String = state.selectedPackage) {
        if (packageName == PACKAGE_NONE) return
        launch { terminal.enablePackage(packageName, state.selectedTargetsList) }
    }

    fun onUninstallForUserClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.uninstallPackageForUser(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onRestorePackageClick() {
        if (state.selectedPackage == PACKAGE_NONE) return
        launch { terminal.restorePackage(state.selectedPackage, state.selectedTargetsList) }
    }

    fun onPlayStoreUpdatesBlocked(blocked: Boolean) {
        if (blocked) onDisablePackageClick(PmCommands.PLAY_STORE_PACKAGE) else onEnablePackageClick(PmCommands.PLAY_STORE_PACKAGE)
    }

    fun onLaunchEmulatorClick(emulatorName: String, params: RunEmulatorParams) {
        launch { terminal.launchEmulator(emulatorName, params) }
    }

    fun onWipeAndLaunch(emulatorName: String) {
        launch { terminal.wipeAndLaunchEmulator(emulatorName) }
    }

    fun loadAvdOptions() {
        launch {
            val images = terminal.systemImages()
            setState { copy(systemImages = images) }
            val devices = terminal.avdDevices()
            setState { copy(avdDevices = devices) }
        }
    }

    fun onInstallSystemImage(api: String, tag: String, abi: String) {
        val image = EmulatorCommands.systemImageId(api, tag, abi)
        if (image == null) {
            log("Invalid system image values")
            return
        }
        if (state.isSystemImageInstalling) return
        setState { copy(isSystemImageInstalling = true, systemImageInstallStatus = "Installing $image...") }
        launch {
            try {
                log("Installing $image with sdkmanager")
                val exitCode = terminal.installSystemImage(image) { log(it) }
                if (exitCode == 0) {
                    setState { copy(systemImageInstallStatus = "Installed $image.") }
                    loadAvdOptions()
                } else {
                    setState { copy(systemImageInstallStatus = "Installation failed (exit $exitCode). See Logs > Command history.") }
                    log("System image installation failed (exit $exitCode)")
                }
            } catch (e: java.io.IOException) {
                setState { copy(systemImageInstallStatus = "Could not start sdkmanager. See Logs > Command history.") }
                log("Could not start sdkmanager: ${e.message}")
            } finally {
                setState { copy(isSystemImageInstalling = false) }
            }
        }
    }

    fun onCreateEmulator(name: String, image: String, device: String) {
        if (!EmulatorCommands.isValidAvdName(name)) {
            log("Emulator name may contain only letters, digits, dot, underscore and dash")
            return
        }
        if (!EmulatorCommands.isValidSdkId(image) || (device.isNotEmpty() && !EmulatorCommands.isValidSdkId(device))) {
            log("Invalid system image or device profile")
            return
        }
        launch {
            setState { copy(isAvdBusy = true) }
            try {
                terminal.createAvd(name, image, device)
            } finally {
                setState { copy(isAvdBusy = false) }
            }
            getEmulatorsListClick()
        }
    }

    fun onDeleteEmulator(emulatorName: String) {
        if (!EmulatorCommands.isValidAvdName(emulatorName)) return
        launch {
            terminal.deleteAvd(emulatorName)
            getEmulatorsListClick()
        }
    }

    fun onKillEmulatorClick(serial: String) {
        launch { terminal.killEmulatorBySerial(serial) }
    }

    fun onKillAllEmulatorClick() {
        launch { terminal.killAllEmulators() }
    }

    fun onHomeClick() {
        recordMacroCommand(AmCommands.getShowHome())
        launch { terminal.showHome(state.selectedTargetsList) }
    }

    fun checkForUpdates() {
        launch(Dispatchers.IO) {
            UpdateChecker.check(version)?.let { state = state.copy(updateInfo = it) }
        }
    }

    fun openReleasePage() {
        val url = state.updateInfo?.url?.takeIf(UpdateChecker::isTrustedReleaseUrl) ?: UpdateChecker.RELEASES_PAGE
        runCatching { Desktop.getDesktop().browse(URI.create(url)) }
    }

    fun copyBrewUpdateCommand() {
        Toolkit.getDefaultToolkit().systemClipboard
            .setContents(StringSelection(UpdateChecker.BREW_COMMAND), null)
    }

    fun onSettingsClick() {
        recordMacroCommand(AmCommands.getShowSettings())
        launch { terminal.showSettings(state.selectedTargetsList) }
    }

    fun onRecentClick() {
        recordMacroCommand(InputCommands.getShowRecentApps())
        launch { terminal.showRecentApps(state.selectedTargetsList) }
    }

    fun onBackClick() {
        recordMacroCommand(InputCommands.getPressBack())
        launch { terminal.pressBack(state.selectedTargetsList) }
    }

    fun onTabClick() {
        recordMacroCommand(InputCommands.getPressTab())
        launch { terminal.pressTab(state.selectedTargetsList) }
    }

    fun onEnterClick() {
        recordMacroCommand(InputCommands.getPressEnter())
        launch { terminal.pressEnter(state.selectedTargetsList) }
    }

    fun onPowerClick() {
        recordMacroCommand(InputCommands.getPressPower())
        launch { terminal.pressPower(state.selectedTargetsList) }
    }

    fun onSnapClick() {
        launch {
            terminal.takeSnapshot(state.selectedTargetsList)
            refreshGallery()
        }
    }

    internal var galleryDir: File = Gallery.dir()
    internal var folderOpener: (File) -> Unit = { runCatching { java.awt.Desktop.getDesktop().open(it) } }
    internal var imageCopier: (java.awt.Image) -> Unit = {
        utils.Clipboard.copyImage(Toolkit.getDefaultToolkit().systemClipboard, it)
    }

    /** Reads the summary of one device and keeps it by serial. */
    fun loadDeviceInfo(serial: String) {
        launch {
            val result = terminal.runScriptPerDevice(
                mapOf(serial to DeviceInfo.SCRIPT), DeviceInfo.SCRIPT_TIMEOUT_SECONDS
            )[serial] ?: return@launch
            val info = DeviceInfo.parse(result.output)
            setState { copy(deviceInfo = deviceInfo + (serial to info)) }
        }
    }

    fun refreshGallery() {
        setState { copy(galleryFiles = Gallery.list(galleryDir)) }
    }

    fun openGalleryFolder() {
        galleryDir.mkdirs()
        folderOpener(galleryDir)
    }

    fun copyGalleryImage(file: File) {
        val image = runCatching { javax.imageio.ImageIO.read(file) }.getOrNull()
        if (image == null) log("Cannot read ${file.name}") else imageCopier(image)
    }

    fun deleteGalleryImage(file: File) {
        file.delete()
        refreshGallery()
    }

    /** Saves a copy of [file] with the marks drawn on it, so the original stays as it was. */
    fun saveAnnotatedImage(file: File, marks: List<Annotation>): File? {
        val saved = Annotator.saveCopy(file, marks)
        if (saved == null) log("Cannot annotate ${file.name}")
        refreshGallery()
        return saved
    }

    fun onRecordClick() {
        if (state.isRecording) {
            launch { terminal.stopRecording(state.selectedTargetsList) }
            return
        }
        setState { copy(isRecording = true) }
        launch {
            try {
                terminal.startRecording(state.selectedTargetsList)
            } finally {
                setState { copy(isRecording = false) }
            }
        }
    }

    fun onDayClick() {
        launch { terminal.setDarkModeOff(state.selectedTargetsList) }
    }

    fun onNightClick() {
        launch { terminal.setDarkModeOn(state.selectedTargetsList) }
    }

    fun onUpClick() {
        recordMacroCommand(InputCommands.getUp())
        launch { terminal.pressUp(state.selectedTargetsList) }
    }

    fun onDownClick() {
        recordMacroCommand(InputCommands.getDown())
        launch { terminal.pressDown(state.selectedTargetsList) }
    }

    fun onLeftClick() {
        recordMacroCommand(InputCommands.getLeft())
        launch { terminal.pressLeft(state.selectedTargetsList) }
    }

    fun onRightClick() {
        recordMacroCommand(InputCommands.getRight())
        launch { terminal.pressRight(state.selectedTargetsList) }
    }


    fun onBackSpaceClick() {
        recordMacroCommand(InputCommands.getDelete())
        launch { terminal.pressDelete(state.selectedTargetsList) }
    }


    fun onSendTextClick(value: String) {
        if (Escaping.hasUntypeableCharacters(value)) {
            log("Warning: input text cannot type non-ASCII characters, they may be dropped or garbled on the device")
        }
        recordMacroCommand(textCommand(value))
        launch { terminal.sendText(state.selectedTargetsList, value) }
    }

    fun onSendInputClick(value: Int) {
        recordMacroCommand(InputCommands.sendInputCommand(value))
        launch { terminal.sendInput(state.selectedTargetsList, value) }
    }

    /** [screen] is the resolution [x] and [y] refer to; without it the recording device's size is used. */
    fun onTapClick(x: Int, y: Int, screen: ScreenSize? = null) {
        val size = screen ?: macroRecordScreen
        if (size == null) recordMacroCommand(InputCommands.getTap(x, y))
        else recordMacroStep(MacroStep.Tap(MacroStep.fraction(x, size.width), MacroStep.fraction(y, size.height)))
        launch { terminal.sendTap(state.selectedTargetsList, x, y) }
    }

    fun onSwipeClick(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int, screen: ScreenSize? = null) {
        val size = screen ?: macroRecordScreen
        if (size == null) {
            recordMacroCommand(InputCommands.getSwipe(x1, y1, x2, y2, durationMs))
        } else {
            fun fx(px: Int) = MacroStep.fraction(px, size.width)
            fun fy(px: Int) = MacroStep.fraction(px, size.height)
            recordMacroStep(MacroStep.Swipe(fx(x1), fy(y1), fx(x2), fy(y2), durationMs))
        }
        launch { terminal.sendSwipe(state.selectedTargetsList, x1, y1, x2, y2, durationMs) }
    }

    fun onNumberClick(i: Int) {
        recordMacroCommand(InputCommands.sendInputCommand(i + 7))
        launch { terminal.sendInputNum(state.selectedTargetsList, i) }
    }

    fun onLetterClick(letter: String) {
        val key = KeysConverter.convertLetterToKeyCode(letter)
        recordMacroCommand(InputCommands.sendInputCommand(key))
        launch { terminal.sendInput(state.selectedTargetsList, key) }
    }

    fun onForwardUserInputToggle(value: Boolean) {
        setState { copy(isUserForwardInputEnabled = value) }
    }

    fun onChangeAlwaysShowLog(alwaysShowLogsEnabled: Boolean) {
        setState { copy(isLogsAlwaysShown = alwaysShowLogsEnabled) }
    }

    /** Ctrl+K, or Cmd+K on a Mac, opens the command palette from anywhere. */
    fun onPreviewKeyEvent(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || event.key != Key.K || !(event.isCtrlPressed || event.isMetaPressed)) return false
        togglePalette()
        return true
    }

    fun onKeyEvent(event: KeyEvent): Boolean {
        if (!state.isUserForwardInputEnabled || event.type != KeyEventType.KeyDown) {
            return false
        }
        val key: Int = KeysConverter.covertEventKeyToKeyCode(event)
        if (key != -1) {
            recordMacroCommand(InputCommands.sendInputCommand(key))
            launch { terminal.sendInput(state.selectedTargetsList, key) }
            return true
        }
        val char = KeysConverter.convertEventKeyToChar(event)
        if (char.isNotEmpty()) {
            recordMacroCommand(textCommand(char))
            launch { terminal.sendText(state.selectedTargetsList, char) }
            return true
        }

        log("Ket not handled by a system: ${event.key}")

        return false
    }

    fun onAdbReverse(portFrom: Int?, portTo: Int?) {
        if (portFrom != null && portTo != null) {
            launch { terminal.reversePort(portFrom, portTo) }
        }
    }

    fun onAdbForward(portFrom: Int?, portTo: Int?) {
        if (portFrom != null && portTo != null) {
            launch { terminal.forwardPort(portFrom, portTo) }
        }
    }

    fun onAdbReverseList() {
        launch { terminal.reverseList(state.selectedTargetsList) }
    }

    fun onAdbForwardList() {
        launch { terminal.forwardList(state.selectedTargetsList) }
    }

    fun onAdbReverseClear() {
        launch { terminal.reverseListClear(state.selectedTargetsList) }
    }

    fun onAdbForwardClear() {
        launch { terminal.forwardListClear(state.selectedTargetsList) }
    }

    fun onAddPermission(permission: String) {
        launch {
            terminal.addPermission(
                state.selectedTargetsList,
                permission,
                state.selectedPackage
            )
        }
    }

    fun onRemovePermission(permission: String) {
        launch {
            terminal.removePermission(
                state.selectedTargetsList,
                permission,
                state.selectedPackage
            )
        }
    }

    fun onRemoveAllPermissions() {
        launch { terminal.removeAllPermissions(state.selectedTargetsList, state.selectedPackage) }
    }

    fun onGetPermissions() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to get it permissions")
            return
        }
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select a package to get it permissions")
            return
        }
        launch {
            val permissions =
                terminal.getPermissions(state.selectedTargetsList, state.selectedPackage)
            setState { copy(permissions = permissions) }
        }
    }

    fun scaleFontTo(d: Double) {
        launch { terminal.changeFontSize(d, state.selectedTargetsList) }
    }

    fun setDensity(density: Int) {
        launch { terminal.changeDisplayDensity(density, state.selectedTargetsList) }
    }

    fun setSize(size: String) {
        launch { terminal.changeDisplaySize(size, state.selectedTargetsList) }
    }

    fun openFilePicker() {
        setState { copy(isFilePickerShown = true) }
    }

    fun onFilePickerResult(dir: String?, file: String?) {
        setState { copy(isFilePickerShown = false) }
        if (dir.isNullOrEmpty() || file.isNullOrEmpty()) {
            log("File not picked")
            return
        }
        val pathApk = dir + file
        log("File picked: $pathApk")
        launch { terminal.installApk(pathApk, state.selectedTargetsList) }
    }

    fun addPackageNameToFavorites(packageName: String) {
        favoritePackagesPref = favoritePackagesPref + packageName
        setState { copy(favoritePackages = convertToPackageList(favoritePackagesPref)) }
    }

    fun removePackageNamFromFavorites(packageName: String) {
        favoritePackagesPref = favoritePackagesPref - packageName
        setState { copy(favoritePackages = convertToPackageList(favoritePackagesPref)) }
    }

    // Logcat
    fun startStopLogcat(buffer: String, format: String, priorityLevel: String, tag: String) {
        if (state.isLogcatRunning) {
            stopLogcat()
            return
        }
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to start logcat")
            return
        }
        setState { copy(isLogcatRunning = true) }
        logcatJob = launch {
            terminal.logcat(
                state.selectedTargetsList[0],
                buffer,
                format,
                priorityLevel,
                tag
            ) { onNewLogcatLine(it) }
        }
    }

    private fun stopLogcat() {
        log("Stopping logcat")
        logcatJob?.cancel()
        setState { copy(isLogcatRunning = false) }
    }

    fun onListenForActivities() {
        if (state.isLogcatActivitiesRunning) {
            log("Logcat activities already running")
            return
        }
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to listen for activities")
            return
        }
        setState { copy(isLogcatActivitiesRunning = true) }
        logcatActivitiesJob =
            launch {
                terminal.listenForActivities(state.selectedTargetsList[0]) {
                    convertLogcatLineToStartActivityCommand(it)?.let { result ->
                        onNewLogcatLine(result)
                    }
                }
            }
    }

    private fun convertLogcatLineToStartActivityCommand(line: String): String? {
        val regex = Regex("act=([^ ]+) .* cmp=([^ ]+)")
        val matchResult = regex.find(line)
        return if (matchResult != null) {
            val act = matchResult.groupValues[1]
            val cmp = matchResult.groupValues[2]
            if (!utils.ShellQuote.isSafeComponent(act) || !utils.ShellQuote.isSafeComponent(cmp)) return null
            "adb shell am start -a '$act' -n '$cmp'"
        } else {
            null
        }
    }

    fun stopLogcatActivities() {
        log("Stopping logcat activities")
        logcatActivitiesJob?.cancel()
        setState { copy(isLogcatActivitiesRunning = false) }
    }

    fun clearLocalLogcatLogs() {
        setState { copy(logcatLogs = arrayListOf()) }
    }

    private var pendingCrash = false

    private fun onNewLogcatLine(line: String) {
        detectCrash(line)
        setState { copy(logcatLogs = (logcatLogs + line).takeLast(MAX_LOG_LINES)) }
    }

    /** A crash header names no app, so the notice waits for the `Process:` line right after it. */
    private fun detectCrash(line: String) {
        val kind = CrashDetector.detect(line)
        if (kind == CrashDetector.Kind.ANR) {
            notify("App not responding", "${CrashDetector.processOf(line) ?: "An app"} has an ANR", true)
        } else if (kind == CrashDetector.Kind.CRASH) {
            pendingCrash = true
        } else if (pendingCrash) {
            pendingCrash = false
            val process = CrashDetector.processOf(line)
            notify("App crashed", if (process != null) "$process crashed" else "FATAL EXCEPTION in logcat", true)
        }
    }

    fun clearTargetLogcatLogs() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to clear logcat")
            return
        }
        launch { terminal.clearLogcat(state.selectedTargetsList[0]) }
    }

    fun saveLogcatLogsToDesktop() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to save the logs")
            return
        }
        launch { terminal.saveLogcatToDesktop(state.selectedTargetsList[0]) }
    }

    fun saveBugreport() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to save bugreport")
            return
        }
        launch { terminal.saveBugReport(state.selectedTargetsList[0]) }
    }

    /** Zips a screenshot, logcat, properties and app version of each target to the Desktop, one zip per target. */
    fun createBugReport(includeRecording: Boolean = false) {
        launch {
            val serials = terminal.resolveTargets(state.selectedTargetsList)
            if (serials.isEmpty()) {
                log("No device connected for the bug report")
                return@launch
            }
            val pckg = selectedPackageOrNull()
            serials.forEach { serial ->
                val result = terminal.createBugReport(serial, pckg, includeRecording)
                log(
                    if (result.isSuccess) "Bug report saved to ${result.output.firstOrNull()}"
                    else "Bug report failed for $serial: ${result.lines.firstOrNull().orEmpty()}"
                )
            }
        }
    }

    private suspend fun getEnvironmentVariables() {
        val result: Map<String, String> = terminal.getEnvironmentVariables()
        setState { copy(environmentVariables = result) }
    }

    fun setProxy(proxyText: String) {
        launch { terminal.setProxy(proxyText, state.selectedTargetsList) }
    }

    fun removeProxy() {
        launch { terminal.removeProxy(state.selectedTargetsList) }
    }

    fun getProxy() {
        launch { terminal.getProxy(state.selectedTargetsList) }
    }

    fun onAirplaneOn() {
        launch { terminal.onAirplaneOn(state.selectedTargetsList) }
    }

    fun onAirplaneOff() {
        launch { terminal.onAirplaneOff(state.selectedTargetsList) }
    }

    fun onMobileDataOn() {
        launch { terminal.onMobileDataOn(state.selectedTargetsList) }
    }

    fun onMobileDataOff() {
        launch { terminal.onMobileDataOff(state.selectedTargetsList) }
    }

    /** Throttles the emulator network speed or delay with a console command; real devices are skipped. */
    fun setEmulatorNetwork(speed: String? = null, delay: String? = null) {
        launch {
            val emulators = terminal.resolveTargets(state.selectedTargetsList)
                .filter(EmulatorCommands::isEmulatorSerial)
            if (emulators.isEmpty()) {
                log("Network speed and delay only work on a running emulator")
                return@launch
            }
            speed?.let { terminal.runAdbParallel(emulators, EmulatorCommands.getNetworkSpeed(it)) }
            delay?.let { terminal.runAdbParallel(emulators, EmulatorCommands.getNetworkDelay(it)) }
        }
    }

    fun onWifiOn() {
        launch { terminal.onWifiOn(state.selectedTargetsList) }
    }

    fun onWifiOff() {
        launch { terminal.onWifiOff(state.selectedTargetsList) }
    }

    fun setDeveloperOption(option: DeveloperOption, enabled: Boolean) {
        launch { option.commands(enabled).forEach { terminal.runShell(state.selectedTargetsList, it) } }
    }

    /** Runs a shell command on the selected targets (or all), logging its output so failures are visible. */
    fun runShellShowing(command: String, onResult: (List<String>) -> Unit = {}) {
        launch { onResult(terminal.runShellWithOutput(state.selectedTargetsList, command)) }
    }

    fun refreshRoleHolder(role: DefaultRole, onResult: (String) -> Unit) {
        runShellShowing(CmdCommands.getRoleHolders(role.roleId)) { lines ->
            val holders = DefaultRole.parseHolders(lines)
            onResult(if (holders.isEmpty()) "Not available (needs API 29+)" else holders.joinToString(", "))
        }
    }

    fun setDefaultApp(role: DefaultRole, value: String) {
        val target = value.trim()
        if (target.isEmpty()) {
            log("Enter a package name for the default ${role.label} app")
            return
        }
        val command = if (role == DefaultRole.HOME && DefaultRole.isComponent(target)) {
            CmdCommands.setHomeActivity(target)
        } else {
            CmdCommands.addRoleHolder(role.roleId, target)
        }
        runShellShowing(command)
    }

    /** Sets the position on emulators with the console, and on real devices with the mock location broadcast. */
    fun setMockLocation(latText: String, lonText: String, action: String) {
        val lat = MockLocations.parseLat(latText)
        val lon = MockLocations.parseLon(lonText)
        if (lat == null || lon == null) {
            log("Invalid coordinates, latitude must be -90 to 90 and longitude -180 to 180")
            return
        }
        launch {
            val serials = terminal.resolveTargets(state.selectedTargetsList)
            val (emulators, devices) = serials.partition(EmulatorCommands::isEmulatorSerial)
            if (emulators.isNotEmpty()) terminal.runAdbParallel(emulators, SettingsCommands.getEmuGeoFix(lat, lon))
            if (devices.isNotEmpty()) {
                terminal.runShellWithOutput(devices, SettingsCommands.getMockBroadcast(lat, lon, action.trim().ifEmpty { SettingsCommands.DEFAULT_MOCK_ACTION }))
            }
        }
    }

    fun allowMockLocationForSelectedPackage() {
        val pkg = selectedPackageOrNull() ?: run {
            log("Select a package first")
            return
        }
        launch {
            listOf(
                SettingsCommands.getAllowMockLocation(pkg),
                SettingsCommands.getGrantFineLocation(pkg),
                SettingsCommands.getGrantCoarseLocation(pkg),
            ).forEach { terminal.runShellWithOutput(state.selectedTargetsList, it) }
        }
    }

    fun saveMockLocation(name: String, latText: String, lonText: String) {
        val lat = MockLocations.parseLat(latText)
        val lon = MockLocations.parseLon(lonText)
        if (lat == null || lon == null || !mockLocationStore.save(MockLocation(name.trim(), lat, lon))) {
            log("Could not save the spot, give it a name and valid coordinates")
            return
        }
        setState { copy(savedMockLocations = mockLocationStore.loadAll()) }
    }

    fun deleteMockLocation(name: String) {
        mockLocationStore.delete(name)
        setState { copy(savedMockLocations = mockLocationStore.loadAll()) }
    }

    private fun firstTargetOrLog(what: String): String? =
        state.selectedTargetsList.firstOrNull().also { if (it == null) log("Select a target to $what") }

    fun loadSettings(namespace: String, onResult: (List<SettingsEntry>) -> Unit) {
        val serial = firstTargetOrLog("read settings") ?: return
        launch { onResult(SettingsEntry.parseList(terminal.runShellWithOutput(listOf(serial), SettingsCommands.list(namespace)))) }
    }

    fun putSetting(namespace: String, key: String, value: String, onDone: () -> Unit) {
        if (key.isBlank()) return
        runShellShowing(SettingsCommands.put(namespace, key.trim(), value)) { onDone() }
    }

    fun deleteSetting(namespace: String, key: String, onDone: () -> Unit) {
        runShellShowing(SettingsCommands.delete(namespace, key)) { onDone() }
    }

    fun getSetting(namespace: String, key: String, onResult: (String) -> Unit) {
        val serial = firstTargetOrLog("read a setting") ?: return
        launch { onResult(terminal.runShellWithOutput(listOf(serial), SettingsCommands.get(namespace, key.trim())).joinToString("\n")) }
    }

    fun contentQuery(uri: String, onResult: (List<String>) -> Unit) {
        val serial = firstTargetOrLog("run a content query") ?: return
        if (uri.isBlank()) return
        launch { onResult(terminal.runShellWithOutput(listOf(serial), ContentCommands.query(uri.trim()))) }
    }

    fun setStayAwake(mode: String) = runShellShowing(SettingsCommands.stayOn(mode))

    fun setScreenTimeout(ms: Int) = runShellShowing(SettingsCommands.setScreenTimeout(ms))

    fun readScreenTimeout(onResult: (String) -> Unit) {
        val serial = firstTargetOrLog("read the screen timeout") ?: return
        launch { onResult(terminal.runShellWithOutput(listOf(serial), SettingsCommands.GET_SCREEN_TIMEOUT).firstOrNull().orEmpty()) }
    }

    fun setCarMode(enabled: Boolean) = runShellShowing(CmdCommands.carMode(enabled))

    fun setSensorBlocked(sensor: String, blocked: Boolean) {
        CmdCommands.sensorPrivacy(sensor, blocked)?.let { runShellShowing(it) }
    }

    fun loadSensorSummary(onResult: (String) -> Unit) {
        val serial = firstTargetOrLog("read the sensors") ?: return
        launch { onResult(SensorSummary.parse(terminal.runShellWithOutput(listOf(serial), CmdCommands.SENSOR_SERVICE))) }
    }

    fun setDoze(enabled: Boolean) = runShellShowing(DumpsysCommands.doze(enabled))

    fun readVolume(stream: PowerControls.VolumeStream, onResult: (Int?) -> Unit) {
        val serial = firstTargetOrLog("read the volume") ?: return
        launch { onResult(PowerControls.parseVolume(terminal.runShellWithOutput(listOf(serial), CmdCommands.getVolume(stream.id)))) }
    }

    /** Sets a volume level, and falls back to volume keys when the media_session command is not supported. */
    fun setVolume(stream: PowerControls.VolumeStream, level: Int, previous: Int) {
        val target = PowerControls.clampVolume(level)
        launch {
            val output = terminal.runShellWithOutput(state.selectedTargetsList, CmdCommands.setVolume(stream.id, target))
            if (PowerControls.looksFailed(output)) {
                log("Volume command failed, using volume keys instead (media stream only)")
                val key = InputCommands.getVolumeKey(target > previous)
                repeat(kotlin.math.abs(target - previous)) { terminal.runShell(state.selectedTargetsList, key) }
            }
        }
    }

    fun loadComponents(onResult: (List<model.PackageComponent>) -> Unit) {
        val pkg = selectedPackageOrNull() ?: run { log("Select a package first"); return }
        val serial = firstTargetOrLog("read the components") ?: return
        launch {
            val lines = terminal.runShellWithOutput(listOf(serial), PmCommands.dumpPackage(pkg))
            onResult(model.PackageComponents.parse(lines, pkg))
        }
    }

    fun setComponentEnabled(component: model.PackageComponent, enabled: Boolean) =
        runShellShowing(PmCommands.setComponentEnabled(component.flat, enabled))

    fun startComponent(component: model.PackageComponent) {
        val command = AmCommands.startComponent(component.kind, component.flat) ?: return
        runShellShowing(command)
    }

    fun telephony(command: String?, invalid: String) {
        if (command == null) { log(invalid); return }
        runShellShowing(command)
    }

    fun startHotspot(ssid: String, security: String, passphrase: String) {
        NetworkStatus.validateHotspot(ssid, security, passphrase)?.let { log(it); return }
        runShellShowing(CmdCommands.startSoftAp(ssid.trim(), security, passphrase))
    }

    fun stopHotspot() = runShellShowing(CmdCommands.stopSoftAp())

    /** Reads Wi-Fi, mobile data and telephony state from the first selected target. */
    fun loadNetworkStatus(onResult: (String, String?) -> Unit) {
        val serial = firstTargetOrLog("read the network status") ?: return
        launch {
            val wifiRaw = terminal.runShellWithOutput(listOf(serial), CmdCommands.WIFI_STATUS)
            val dataRaw = terminal.runShellWithOutput(listOf(serial), CmdCommands.MOBILE_DATA_STATE)
            val telRaw = terminal.runShellWithOutput(listOf(serial), CmdCommands.TELEPHONY_REGISTRY)
            val ip = state.deviceInfo[serial]?.ip.orEmpty()
            fun label(v: Boolean?) = when (v) { true -> "on"; false -> "off"; null -> "unknown" }
            val summary = "Wi-Fi: ${label(NetworkStatus.parseWifiEnabled(wifiRaw))}\n" +
                "Mobile data: ${label(NetworkStatus.parseMobileData(dataRaw))}\n" +
                "IP: ${ip.ifEmpty { "unknown" }}\n" +
                "SIM: ${NetworkStatus.parseTelephony(telRaw)}"
            onResult(summary, (wifiRaw + dataRaw + telRaw.take(200)).joinToString("\n"))
        }
    }

    private fun runOnSelected(commands: List<String>) {
        launch { commands.forEach { terminal.runShell(state.selectedTargetsList, it) } }
    }

    fun setLocale(tag: String) {
        if (Simulation.isValidLocale(tag.trim())) runOnSelected(listOf(SimulationCommands.getSetLocale(tag.trim())))
        else log("Invalid locale \"$tag\", use a tag like en-US")
    }

    fun setTimeZone(id: String) {
        if (Simulation.isValidTimeZone(id.trim())) runOnSelected(SimulationCommands.getSetTimeZone(id.trim()))
        else log("Invalid time zone \"$id\", use an id like Europe/Paris")
    }

    fun setDateTime(text: String) {
        val millis = Simulation.parseDate(text)
        if (millis != null) runOnSelected(SimulationCommands.getSetTime(millis))
        else log("Invalid date \"$text\", use ${Simulation.DATE_PATTERN}")
    }

    fun restoreAutoTime() = runOnSelected(SimulationCommands.getAutoTimeOn())

    fun setBatteryLevel(text: String) {
        val level = Simulation.parseBatteryLevel(text)
        if (level != null) runOnSelected(listOf(SimulationCommands.getBatteryLevel(level)))
        else log("Invalid battery level \"$text\", use 0 to 100")
    }

    fun batteryUnplug() = runOnSelected(listOf(SimulationCommands.getBatteryUnplug()))

    fun batteryReset() = runOnSelected(listOf(SimulationCommands.getBatteryReset()))

    fun setAnimationScale(scale: String) {
        launch { AnimationScale.commands(scale).forEach { terminal.runShell(state.selectedTargetsList, it) } }
    }

    fun onGpsOn() {
        launch { terminal.onGpsOn(state.selectedTargetsList) }
    }

    fun onGpsOff() {
        launch { terminal.onGpsOff(state.selectedTargetsList) }
    }

    fun onRotationAutoTurnOn() {
        launch { terminal.onRotationAutoTurnOn(state.selectedTargetsList) }
    }

    fun onRotationAutoTurnOff() {
        launch { terminal.onRotationAutoTurnOff(state.selectedTargetsList) }
    }

    fun onRotationLandscape() {
        launch { terminal.onRotationLandscape(state.selectedTargetsList) }
    }

    fun onRotationPortrait() {
        launch { terminal.onRotationPortrait(state.selectedTargetsList) }
    }

    fun onRotationPortraitUpSideDown() {
        launch { terminal.onRotationPortraitUpSideDown(state.selectedTargetsList) }
    }

    fun onRotationLandscapeUpSideDow() {
        launch { terminal.onRotationLandscapeUpSideDow(state.selectedTargetsList) }
    }

    fun onGetDeviceProps() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to get device properties")
            return
        }
        launch {
            val props = terminal.getDeviceProps(state.selectedTargetsList[0])
            setState { copy(deviceProps = props) }
        }
    }

    fun onGetDeviceFeatures() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to get device features")
            return
        }
        launch {
            val features = terminal.getDeviceFeatures(state.selectedTargetsList[0])
                .map { it.trim().removePrefix("feature:") }
                .filter { it.isNotEmpty() }
                .sorted()
            setState { copy(deviceFeatures = features) }
        }
    }

    fun checkPlatformTools() {
        launch {
            val result = terminal.checkPlatformTools()
            val isAdbAccessOk =
                result.isNotEmpty() && result[0].contains("Android Debug Bridge version")
            setState { copy(isAdbAccessOk = if (isAdbAccessOk) Status.OK else Status.FAIL) }
        }
    }

    // scrcpy can be installed with "brew install scrcpy"
    fun checkScrcpy() {
        launch {
            val result = terminal.checkScrcpy()
            val isOk = result.any { it.contains("scrcpy", ignoreCase = true) }
            val resolved = if (isOk) terminal.locateScrcpy() else ""
            setState { copy(isScrcpyAccessOk = if (isOk) Status.OK else Status.FAIL, scrcpyResolvedPath = resolved) }
        }
    }

    /** Opens a scrcpy window for each selected device (all devices when none is selected). */
    fun mirrorScreen() {
        launch {
            val serials = terminal.resolveTargets(state.selectedTargetsList)
            if (serials.isEmpty()) {
                log("No device connected")
                return@launch
            }
            if (terminal.locateScrcpy().isBlank()) {
                log("scrcpy not found. Install it with \"brew install scrcpy\" or set its folder in Settings.")
                setState { copy(isScrcpyAccessOk = Status.FAIL) }
                return@launch
            }
            terminal.mirrorScreens(serials)
        }
    }

    /** Screenshot of the first selected device (or the first connected one), or null when none is available. */
    suspend fun capturePreview(): File? {
        val serial = terminal.resolveTargets(state.selectedTargetsList).firstOrNull() ?: run {
            log("No device connected")
            return null
        }
        return terminal.capturePreview(serial)
    }

    fun checkEmulators() {
        launch {
            val result = terminal.checkEmulators()
            val isEmulatorAccessOk =
                result.isNotEmpty() && result[0].contains("Android emulator version")
            setState { copy(isEmulatorAccessOk = if (isEmulatorAccessOk) Status.OK else Status.FAIL) }
        }
    }

    fun testLaunch(selectedActivity: String) {
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select Target and Package before")
            return
        }
        launch {
            terminal.testLaunch(
                state.selectedTargetsList,
                selectedActivity,
                state.launchExtras
            )
        }
    }

    fun onGetPackageActivities() {
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select Target and Package before")
            return
        }
        launch { terminal.getPackageActivities(state.selectedTargetsList, state.selectedPackage) }
    }

    fun addExtra(key: String, value: String, type: String) {
        if (key.trim().isEmpty() || value.trim().isEmpty()) {
            log("Key and value could not be empty")
            return
        }
        setState {
            copy(
                launchExtras = launchExtras.toMutableList()
                    .also { it.add(Extras(key, value, ExtraType.fromName(type))) }
            )
        }
    }

    fun onExtraDeleteClick(key: String) {
        setState {
            copy(launchExtras = state.launchExtras.filter {
                it.key != key
            })
        }
    }

    fun onStartServer() {
        launch { terminal.startAdbServer() }
    }

    fun onKillServer() {
        launch { terminal.killAdbServer() }
    }

    fun onAdbUsb() {
        setState { copy(wirelessHint = null) }
        launch { terminal.adbUsb(state.selectedTargetsList) }
    }

    fun onAdbTcpIp(port: String) {
        launch { terminal.adbTcpIp(port, state.selectedTargetsList) }
        setState {
            copy(wirelessHint = "The device now listens on TCP port $port and stays that way until it reboots or you switch back. " +
                "Connect over Wi-Fi first, then unplug. Anyone on the same network can reach an open port, so use trusted networks only.")
        }
    }

    fun dismissWirelessHint() = setState { copy(wirelessHint = null) }

    fun onDisconnectAll() {
        launch { terminal.disconnectAll() }
    }

    fun onAdbConnect(ip: String, port: String) {
        launch { terminal.adbConnect(ip, port) }
    }

    fun onAdbDisconnect(ip: String, port: String) {
        launch { terminal.adbDisconnect(ip, port) }
    }

    fun onAdbPair(ip: String, port: String, code: String) {
        launch { terminal.adbPair(ip, port, code) }
    }

    fun onGetDeviceIp() {
        launch { terminal.getDeviceIp(state.selectedTargetsList) }
    }

    fun onOpenDeepLink(url: String) {
        if (url.trim().isEmpty()) {
            log("Please enter deep link url")
            return
        }
        if (state.selectedPackage == PACKAGE_NONE) {
            log("Please select package before")
            return
        }
        launch { terminal.openDeepLink(state.selectedTargetsList, url, state.selectedPackage) }
    }

    // Returns false when the link was not saved
    fun saveDeepLink(link: DeepLink, replacedTitle: String? = null): Boolean {
        val trimmed = DeepLink(link.title.trim(), link.url.trim())
        if (trimmed.title.isEmpty() || trimmed.url.isEmpty()) {
            log("Deep link needs a title and a url")
            return false
        }
        if (!deepLinkStore.save(trimmed)) {
            log("Deep link is too long")
            return false
        }
        if (replacedTitle != null && replacedTitle != trimmed.title) deepLinkStore.delete(replacedTitle)
        setState { copy(savedDeepLinks = deepLinkStore.loadAll()) }
        return true
    }

    fun deleteDeepLink(title: String) {
        deepLinkStore.delete(title)
        setState { copy(savedDeepLinks = deepLinkStore.loadAll()) }
    }

    fun sendIntent(spec: IntentSpec) {
        spec.validate()?.let { log(it); return }
        launch { terminal.sendIntent(state.selectedTargetsList, spec.command()) }
    }

    // Returns false when the intent was not saved
    fun saveIntent(title: String, spec: IntentSpec, replacedTitle: String? = null): Boolean {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            log("Intent needs a title")
            return false
        }
        if (!intentStore.save(SavedIntent(trimmed, spec))) {
            log("Intent is too long")
            return false
        }
        if (replacedTitle != null && replacedTitle != trimmed) intentStore.delete(replacedTitle)
        setState { copy(savedIntents = intentStore.loadAll()) }
        return true
    }

    fun deleteIntent(title: String) {
        intentStore.delete(title)
        setState { copy(savedIntents = intentStore.loadAll()) }
    }

    /** The profile whose serials are exactly the selected targets, or null. */
    val activeProfile: DeviceProfile?
        get() = state.profiles.firstOrNull { it.serials.isNotEmpty() && it.serials.toSet() == state.selectedTargetsList.toSet() }

    // Returns false when the profile was not saved
    fun saveProfile(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || state.selectedTargetsList.isEmpty()) {
            log("Select at least one target and enter a profile name")
            return false
        }
        if (trimmed.any { it == ',' } || !profileStore.save(DeviceProfile(trimmed, state.selectedTargetsList))) {
            log("Profile name or targets are not valid")
            return false
        }
        setState { copy(profiles = profileStore.loadAll()) }
        return true
    }

    fun deleteProfile(name: String) {
        profileStore.delete(name)
        setState { copy(profiles = profileStore.loadAll()) }
    }

    /** Selects the profile's targets that are connected right now. */
    fun applyProfile(name: String) {
        val profile = state.profiles.firstOrNull { it.name == name } ?: return
        val connected = profile.serials.filter { serial -> state.targetsList.any { it.serial == serial } }
        if (connected.isEmpty()) {
            log("Profile \"$name\": none of its targets is connected")
            return
        }
        setState { copy(selectedTargetsList = connected) }
        selectedTargetsPref = connected
        val missing = profile.serials.size - connected.size
        log("Profile \"$name\": ${connected.size} target(s) selected" + if (missing > 0) ", $missing not connected" else "")
    }

    fun switchToNextProfile() {
        val next = DeviceProfile.next(state.profiles, activeProfile)
        if (next == null) {
            log("No device profiles saved")
            return
        }
        applyProfile(next.name)
    }

    // File explorer
    internal var filesDir: File = File(System.getProperty("user.home"), ".adbugger/files")

    private fun filesPackage(): String? = state.files.runAs.takeIf { it }?.let { state.selectedPackage }

    /** Lists [path] on the first target. With the app sandbox switch on, the path is inside the selected package. */
    fun listFiles(path: String? = null) {
        val runAs = filesPackage()
        if (state.files.runAs && runAs == PACKAGE_NONE) {
            log("Select a package to browse its sandbox")
            return
        }
        val target = path ?: state.files.path
        launch {
            val serial = terminal.resolveTargets(state.selectedTargetsList).firstOrNull()
            if (serial == null) {
                log("No device connected")
                return@launch
            }
            setState { copy(files = files.copy(serial = serial, loading = true, error = null)) }
            val result = terminal.listFiles(serial, target, runAs)
            val entries = FileEntry.parse(result.output)
            val error = if (result.isSuccess || entries.isNotEmpty()) null else result.lines.firstOrNull() ?: "Cannot list $target"
            setState {
                copy(files = files.copy(path = if (error == null) target else files.path, entries = if (error == null) entries else files.entries, loading = false, error = error))
            }
        }
    }

    fun openFileEntry(entry: FileEntry) {
        if (entry.canOpen) listFiles(FileEntry.join(state.files.path, entry.name))
    }

    fun filesUp() = listFiles(FileEntry.parent(state.files.path))

    fun setFilesSandbox(enabled: Boolean) {
        val pkg = state.selectedPackage
        val path = if (enabled) "/data/data/$pkg" else "/sdcard"
        setState { copy(files = files.copy(runAs = enabled, path = path, entries = emptyList(), error = null)) }
        listFiles(path)
    }

    fun deleteFileEntry(entry: FileEntry) {
        val serial = state.files.serial.ifEmpty { return }
        val path = FileEntry.join(state.files.path, entry.name)
        launch {
            val result = terminal.deleteFile(serial, path, filesPackage())
            log(if (result.isSuccess) "Deleted $path" else "Cannot delete $path: ${result.lines.firstOrNull().orEmpty()}")
            listFiles()
        }
    }

    fun pullFileEntry(entry: FileEntry) {
        val serial = state.files.serial.ifEmpty { return }
        if (entry.isDirectory) {
            log("Folders cannot be pulled, choose a file")
            return
        }
        val remote = FileEntry.join(state.files.path, entry.name)
        val dir = utils.SafeFiles.privateDir(File(filesDir, BugReport.safeName(serial)))
        launch {
            val result = terminal.pullFile(serial, remote, File(dir, entry.name).absolutePath, filesPackage())
            log(if (result.isSuccess) "Pulled $remote to ${dir.absolutePath}" else "Cannot pull $remote: ${result.lines.firstOrNull().orEmpty()}")
        }
    }

    fun cancelFolderPull() {
        folderPullJob?.cancel()
    }

    /** Copies a device folder to ~/.adbugger/files/<serial>/, skipping files that are already up to date. */
    fun pullFolderEntry(entry: FileEntry) {
        val serial = state.files.serial.ifEmpty { return }
        if (!entry.isDirectory || state.folderPull.running) return
        val runAs = filesPackage()
        val remoteRoot = FileEntry.join(state.files.path, entry.name)
        val localRoot = utils.SafeFiles.privateDir(File(filesDir, BugReport.safeName(serial)))
        setState { copy(folderPull = model.FolderPullState(running = true, remoteRoot = remoteRoot)) }
        folderPullJob = launch {
            var cancelled = false
            try {
                val files = mutableListOf<Pair<String, FileEntry>>()
                suspend fun walk(dir: String, depth: Int) {
                    if (depth > model.FolderPull.MAX_DEPTH) return
                    val listing = FileEntry.parse(terminal.listFiles(serial, dir, runAs).output)
                    for (e in listing) {
                        val path = FileEntry.join(dir, e.name)
                        when {
                            e.isLink -> Unit
                            e.isDirectory -> walk(path, depth + 1)
                            else -> files += path to e
                        }
                    }
                }
                walk(remoteRoot, 0)
                setState { copy(folderPull = folderPull.copy(total = files.size)) }
                for ((path, e) in files) {
                    val local = model.FolderPull.localFile(localRoot, remoteRoot, path)
                    var skipped = false
                    var failed = false
                    if (model.FolderPull.shouldSkip(local, e)) {
                        skipped = true
                    } else {
                        local.parentFile.mkdirs()
                        val result = terminal.pullFile(serial, path, local.absolutePath, runAs)
                        if (result.isSuccess) model.FolderPull.remoteMillis(e)?.let { local.setLastModified(it) } else failed = true
                    }
                    setState {
                        copy(folderPull = folderPull.copy(done = folderPull.done + 1, skipped = folderPull.skipped + if (skipped) 1 else 0, failed = folderPull.failed + if (failed) 1 else 0))
                    }
                }
            } catch (e: CancellationException) {
                cancelled = true
            }
            val summary = model.FolderPull.summary(state.folderPull, cancelled)
            setState { copy(folderPull = folderPull.copy(running = false, summary = summary)) }
            log("$summary (${localRoot.absolutePath})")
        }
    }

    fun pushFileToCurrentFolder(local: File) {
        val serial = state.files.serial.ifEmpty { return }
        if (!local.isFile) {
            log("Not a file: ${local.name}")
            return
        }
        launch {
            val result = terminal.pushFile(serial, local.absolutePath, state.files.path, filesPackage())
            log(if (result.isSuccess) "Pushed ${local.name} to ${state.files.path}" else "Cannot push ${local.name}: ${result.lines.firstOrNull().orEmpty()}")
            listFiles()
        }
    }

    fun openPulledFilesFolder() {
        filesDir.mkdirs()
        folderOpener(filesDir)
    }

    // App data

    private fun appDataPackage(): String? {
        val pkg = state.selectedPackage
        if (pkg == PACKAGE_NONE || pkg.isBlank()) {
            log("Select a package first")
            return null
        }
        return pkg
    }

    /** Lists the preference files and databases of the selected package (debuggable apps only). */
    fun loadAppData() {
        val pkg = appDataPackage() ?: return
        launch {
            val serial = terminal.resolveTargets(state.selectedTargetsList).firstOrNull()
            if (serial == null) {
                log("No device connected")
                return@launch
            }
            setState { copy(appData = AppDataState(serial = serial, packageName = pkg, loading = true)) }
            val prefs = terminal.listFiles(serial, AppData.dir(pkg, "shared_prefs"), pkg)
            val dbs = terminal.listFiles(serial, AppData.dir(pkg, "databases"), pkg)
            val error = if (prefs.isSuccess || dbs.isSuccess) null else prefs.lines.firstOrNull() ?: "Cannot read $pkg (is it debuggable?)"
            setState {
                copy(
                    appData = appData.copy(
                        prefsFiles = AppData.fileNames(prefs.lines, ".xml"),
                        databases = AppData.fileNames(dbs.lines).filter { !it.endsWith("-journal") },
                        loading = false,
                        error = error,
                    )
                )
            }
        }
    }

    fun openPrefsFile(name: String) {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        launch {
            val result = terminal.readAppFile(data.serial, data.packageName, AppData.dir(data.packageName, "shared_prefs") + "/" + name)
            setState {
                copy(
                    appData = appData.copy(
                        openFile = name,
                        prefs = if (result.isSuccess) AppData.parsePrefs(result.output.joinToString("\n")) else emptyList(),
                        error = if (result.isSuccess) null else result.lines.firstOrNull() ?: "Cannot read $name",
                    )
                )
            }
        }
    }

    private fun appDataFolder(serial: String, pkg: String) = utils.SafeFiles.privateDir(File(filesDir, "${BugReport.safeName(serial)}/$pkg"))

    fun pullDatabase(name: String) {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        val dir = appDataFolder(data.serial, data.packageName)
        launch {
            // The write-ahead log holds the newest rows, so it is pulled next to the database
            val names = listOf(name, "$name-wal", "$name-shm")
            var pulled = 0
            for ((i, file) in names.withIndex()) {
                val remote = AppData.dir(data.packageName, "databases") + "/" + file
                val result = terminal.pullFile(data.serial, remote, File(dir, file).absolutePath, data.packageName)
                if (result.isSuccess) pulled++ else if (i == 0) {
                    log("Cannot pull $name: ${result.lines.firstOrNull().orEmpty()}")
                    return@launch
                }
            }
            log("Pulled $name ($pulled file${if (pulled == 1) "" else "s"}) to ${dir.absolutePath}")
        }
    }

    fun backupAppData() {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        val dir = utils.SafeFiles.privateDir(File(appDataFolder(data.serial, data.packageName), "backups")).also { utils.SafeFiles.purgeOlderThan(it, BACKUP_RETENTION_DAYS) }
        val file = File(dir, "${data.packageName}_${java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))}.tar")
        launch {
            val result = terminal.backupApp(data.serial, data.packageName, file.absolutePath)
            if (result.isSuccess && file.length() > 0) {
                log("Backed up ${data.packageName} to ${file.absolutePath}")
            } else {
                file.delete()
                log("Cannot back up ${data.packageName}: ${result.lines.firstOrNull() ?: "no data (is it debuggable?)"}")
            }
        }
    }

    fun restoreAppData(archive: File) {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        if (!archive.isFile) {
            log("Not a file: ${archive.name}")
            return
        }
        launch {
            val result = terminal.restoreApp(data.serial, data.packageName, archive.absolutePath)
            log(if (result.isSuccess) "Restored ${data.packageName} from ${archive.name}" else "Cannot restore: ${result.lines.firstOrNull().orEmpty()}")
            loadAppData()
        }
    }

    fun openAppDataFolder() {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        folderOpener(appDataFolder(data.serial, data.packageName))
    }

    // Performance monitor

    internal var perfIntervalMs = 2000L

    fun startPerf() {
        if (state.perfRunning) return
        setState { copy(perfRunning = true, perfSamples = emptyList()) }
        perfJob = launch {
            val serial = terminal.resolveTargets(state.selectedTargetsList).firstOrNull()
            if (serial == null) {
                log("No device connected")
                setState { copy(perfRunning = false) }
                return@launch
            }
            while (true) {
                val pkg = selectedPackageOrNull()
                val result = terminal.perfSample(serial, pkg)
                val sample = PerfSample.parse(result.output, pkg, System.currentTimeMillis())
                setState { copy(perfSamples = (perfSamples + sample).takeLast(PerfSample.MAX_SAMPLES)) }
                delay(perfIntervalMs)
            }
        }
    }

    fun stopPerf() {
        perfJob?.cancel()
        setState { copy(perfRunning = false) }
    }

    /** Saves the collected samples to ~/.adbugger/files/performance and opens the folder. */
    fun exportPerfCsv() {
        val samples = state.perfSamples
        if (samples.isEmpty()) {
            log("No performance samples to export")
            return
        }
        val dir = utils.SafeFiles.privateDir(File(filesDir, "performance"))
        val file = File(dir, "perf_${System.currentTimeMillis()}.csv")
        utils.SafeFiles.writeTextAtomic(file, PerfSample.csv(samples))
        log("Saved ${samples.size} samples to ${file.absolutePath}")
        folderOpener(dir)
    }

    // Command palette

    fun togglePalette() {
        setState { copy(paletteOpen = !paletteOpen) }
    }

    fun closePalette() {
        setState { copy(paletteOpen = false) }
    }

    /** Pages, built-in actions, macros and custom buttons, in that order. */
    fun paletteItems(): List<PaletteItem> =
        PaletteItem.pages() + PaletteItem.builtIns() +
                state.macros.map { PaletteItem("Play macro ${it.name}", "Macros", action = ShortcutAction.Macro(it.name)) } +
                state.customButtons.map { PaletteItem("Run ${it.name}", "Custom buttons", action = ShortcutAction.CustomButton(it.name)) }

    fun runPaletteItem(item: PaletteItem) {
        closePalette()
        item.page?.let { showPage(it) }
        item.action?.let { runShortcutAction(it) }
    }
}

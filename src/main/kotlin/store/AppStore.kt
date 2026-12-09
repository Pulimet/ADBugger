package store

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import model.AppDataState
import model.CustomButton
import model.CustomButtonResult
import model.DeepLink
import model.DeviceInfo
import model.DeviceProfile
import model.Extras
import model.FileListing
import model.Gallery
import model.Macro
import model.MacroImportReview
import model.MacroPlayOptions
import model.MacroPrompt
import model.MacroRunResult
import model.MacroStep
import model.MockLocation
import model.Package
import model.Platform
import androidx.compose.ui.input.key.KeyEvent
import model.ScreenSize
import model.ios.IosKeys
import model.ios.IosState
import model.ios.WdaConfig
import model.ios.WdaDefaults
import model.ios.WdaPhase
import model.ios.WdaState
import terminal.ios.WdaClient
import terminal.ios.AxeCommands
import terminal.ios.IosTerminal
import model.PerfSample
import model.SavedIntent
import model.Shortcut
import model.ShortcutAction
import model.TargetInfo
import model.TrayNotice
import model.UpdateInfo
import pref.CustomButtonStore
import pref.DeepLinkStore
import pref.IntentStore
import pref.MacroStore
import pref.MockLocationStore
import pref.Pref
import pref.ProfileStore
import pref.ShortcutStore
import pref.preference
import terminal.Terminal
import ui.navigation.sidebar.MenuItemId
import utils.GlobalHotkeys
import utils.PlatformX

class AppStore(
    override val terminal: Terminal,
    coroutineScope: CoroutineScope,
    override val macroStore: MacroStore = MacroStore(),
    override val customButtonStore: CustomButtonStore = CustomButtonStore(),
    override val deepLinkStore: DeepLinkStore = DeepLinkStore(),
    override val mockLocationStore: MockLocationStore = MockLocationStore(),
    override val intentStore: IntentStore = IntentStore(),
    override val profileStore: ProfileStore = ProfileStore(),
    override val shortcutStore: ShortcutStore = ShortcutStore(),
    /** The iOS mode needs Xcode tooling, so it is offered on macOS only. */
    private val isMacHost: Boolean = PlatformX.isMac,
    override val iosTerminal: IosTerminal? = null,
    override val iosProfileStore: ProfileStore = ProfileStore(Pref.prefs.node("iosProfiles")),
    override val iosDeepLinkStore: DeepLinkStore = DeepLinkStore(Pref.prefs.node("iosDeepLinks")),
    logBatchMs: Long = 100,
    hotkeysFactory: ((Shortcut) -> Unit) -> GlobalHotkeys = ::GlobalHotkeys,
) : StoreContext, MacroOps, ShortcutOps, CustomButtonOps, PackageOps, EmulatorOps, InputOps, AdbMiscOps, LogcatOps, NetworkLocationOps, DeviceSettingsOps, DeviceTimeOps, ToolsOps, DeepLinkOps, FileOps, AppDataOps, PaletteOps, IosInputOps, IosDiagnosticsOps, IosControlsOps {
    override val coroutineContext: CoroutineContext = coroutineScope.coroutineContext

    companion object {
        const val ALL_DEVICES = "All Devices / Emulators"
        const val PACKAGE_NONE = "Target not selected"
        const val EMULATOR_NONE = "Emulator not selected"
        const val MAX_SHELL_LINES = 5000
        const val MAX_SHELL_HISTORY = 100
        const val MAX_LOG_LINES = 20_000
        const val UI_SCALE_STEP = 0.1f
        const val MIN_UI_SCALE = 0.7f
        const val MAX_UI_SCALE = 1.6f
        const val EXIT_TIMEOUT_MS = 2_000L
        const val BACKUP_RETENTION_DAYS = 30L
    }

    override val version = "1.2.4"

    private var shellLoadZshPref: Boolean by preference("shellLoadZsh", true)
    var disconnectOnExit: Boolean by preference("disconnectOnExit", false)
    override var macroIndependentTimelinesPref: Boolean by preference("macroIndependentTimelines", false)
    override var macroRecordTouchesPref: Boolean by preference("macroRecordTouches", false)
    override var macroRepeatPref: Int by preference("macroRepeat", 1)
    override var uiScalePref: Float by preference("uiScale", 1f)
    override var macroSpeedPref: Float by preference("macroSpeed", 1f)
    override var macroStopOnErrorPref: Boolean by preference("macroStopOnError", false)
    private val stateLock = Any()

    private var platformPref: String by preference("platformMode", Platform.ANDROID.name)

    override val adbBatcher = LineBatcher(this, logBatchMs) { lines ->
        setState { copy(adbLogs = adbLogs.appendCapped(lines, MAX_LOG_LINES)) }
    }

    override var state: AppState by mutableStateOf(initialState())
        private set

    override val hotkeys = hotkeysFactory { shortcut -> state.shortcuts[shortcut]?.let(::onShortcutTriggered) }
    override var stopKeepListPref: List<String> by preference("stopAllKeepList", emptyList())
    override var favoritePackagesPref: List<String> by preference("favoritePackages", emptyList())
    override var selectedTargetsPref: List<String> by preference("selectedTargets", emptyList())
    override var selectedPackagePref: String by preference("selectedPackage", "")
    override var iosSelectedTargetsPref: List<String> by preference("iosSelectedTargets", emptyList())
    override var iosFavoriteAppsPref: List<String> by preference("iosFavoritePackages", emptyList())
    override var iosSelectedAppPref: String by preference("iosSelectedPackage", "")
    var wdaTeamId: String by preference("wdaTeamId", "")
    var wdaBundlePrefix: String by preference("wdaBundlePrefix", "com.adbugger")
    var wdaPath: String by preference("wdaPath", "")
    var wdaTag: String by preference("wdaTag", WdaDefaults.TAG)


    // Callbacks
    private fun updateTargetsList(list: List<TargetInfo>) {
        setState { copy(targetsList = list) }
    }

    // Public
    fun onLaunchedEffect() {
        terminal.setupCallBacks(::log, ::updateTargetsList)

        getDevicesList(true)
        if (state.platform == Platform.IOS) {
            refreshIosTargets()
            startIosCrashWatch()
        }
        loadIosAppPrefs()
        launch { getEmulatorsListClick() }
        launch { getEnvironmentVariables() }
        setState { copy(favoritePackages = convertToPackageList(favoritePackagesPref)) }
        setState { copy(selectedPackage = selectedPackagePref) }
        customButtonStore.seedSamples()
        customButtonStore.seedIosSamples()
        migrateLegacyShortcuts()
        reloadMacros()
        reloadCustomButtons()
        setState { copy(stopKeepList = stopKeepListPref, savedMockLocations = mockLocationStore.loadAll(), savedDeepLinks = deepLinkStore.loadAll(), savedIntents = intentStore.loadAll(), profiles = profileStore.loadAll()) }
    }

    /** Stops hotkeys and, when enabled, disconnects wireless targets within [EXIT_TIMEOUT_MS]. Call before exiting. */
    suspend fun prepareExit() {
        hotkeys.stop()
        terminal.closeShell()
        if (disconnectOnExit && model.WirelessTargets.count(state.targetsList.map { it.serial }) > 0) {
            setState { copy(isExiting = true) }
            kotlinx.coroutines.withTimeoutOrNull(EXIT_TIMEOUT_MS) { terminal.disconnectAll() }
        }
    }

    // State
    private fun initialState() = AppState(
        isShellLoadingZsh = shellLoadZshPref,
        isMacroIndependentTimelines = macroIndependentTimelinesPref,
        isMacroStopOnError = macroStopOnErrorPref,
        macroPlayOptions = MacroPlayOptions(macroRepeatPref, macroSpeedPref),
        uiScale = uiScalePref,
        isMacroRecordTouches = macroRecordTouchesPref,
        platform = if (isMacHost) Platform.fromName(platformPref) else Platform.ANDROID,
    )

    override val isPlatformSwitchAvailable get() = isMacHost

    fun checkIosTools() {
        val terminal = iosTerminal ?: return
        if (state.ios.isCheckingTools) return
        setState { copy(ios = ios.copy(isCheckingTools = true)) }
        launch {
            val found = terminal.detectTools()
            setState { copy(ios = ios.copy(tools = found.associateBy { it.tool }, isCheckingTools = false)) }
        }
    }

    fun setPlatform(platform: Platform) {
        if (platform == Platform.IOS && !isMacHost) {
            log("iOS mode is available on macOS only")
            return
        }
        platformPref = platform.name
        setState { copy(platform = platform) }
        showPage(state.menuItemSelected)
        if (platform == Platform.IOS) {
            refreshIosTargets()
            startIosCrashWatch()
        } else {
            stopIosCrashWatch()
            iosControls?.stopAllPortForwards()
            iosWda?.stopAll()
        }
    }

    override fun switchToNextProfile() =
        if (state.platform == Platform.IOS) switchToNextIosProfile() else super<DeepLinkOps>.switchToNextProfile()

    override fun onOpenDeepLink(url: String) =
        if (state.platform == Platform.IOS) openIosDeepLink(url) else super<DeepLinkOps>.onOpenDeepLink(url)

    private val isIos get() = state.platform == Platform.IOS

    override fun createBugReport(includeRecording: Boolean) =
        if (isIos) iosCreateBugReport() else super<LogcatOps>.createBugReport(includeRecording)

    private fun notOnIos(what: String) = log("$what is not available in iOS mode")

    override fun onDayClick() = if (isIos) iosControls?.setAppearance(false) ?: Unit else super<InputOps>.onDayClick()

    override fun onNightClick() = if (isIos) iosControls?.setAppearance(true) ?: Unit else super<InputOps>.onNightClick()

    override fun onHomeClick() = if (isIos) onIosButton(AxeCommands.Button.HOME) else super<InputOps>.onHomeClick()

    // The power button locks the device on iOS
    override fun onPowerClick() = if (isIos) onIosButton(AxeCommands.Button.LOCK) else super<InputOps>.onPowerClick()

    override fun onBackClick() = if (isIos) notOnIos("Back") else super<InputOps>.onBackClick()

    override fun onRecentClick() = if (isIos) notOnIos("Recent apps") else super<InputOps>.onRecentClick()

    override fun onTabClick() = if (isIos) onIosKey(IosKeys.TAB) else super<InputOps>.onTabClick()

    override fun onEnterClick() = if (isIos) onIosKey(IosKeys.ENTER) else super<InputOps>.onEnterClick()

    override fun onBackSpaceClick() = if (isIos) onIosKey(IosKeys.BACKSPACE) else super<InputOps>.onBackSpaceClick()

    override fun onUpClick() = if (isIos) onIosKey(IosKeys.UP) else super<InputOps>.onUpClick()

    override fun onDownClick() = if (isIos) onIosKey(IosKeys.DOWN) else super<InputOps>.onDownClick()

    override fun onLeftClick() = if (isIos) onIosKey(IosKeys.LEFT) else super<InputOps>.onLeftClick()

    override fun onRightClick() = if (isIos) onIosKey(IosKeys.RIGHT) else super<InputOps>.onRightClick()

    override fun onSendTextClick(value: String) = if (isIos) onIosSendText(value) else super<InputOps>.onSendTextClick(value)

    override fun onTapClick(x: Int, y: Int, screen: ScreenSize?) =
        if (isIos) onIosTap(x, y) else super<InputOps>.onTapClick(x, y, screen)

    override fun onSwipeClick(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int, screen: ScreenSize?) =
        if (isIos) onIosSwipe(x1, y1, x2, y2, durationMs) else super<InputOps>.onSwipeClick(x1, y1, x2, y2, durationMs, screen)

    override fun onSnapClick() = if (isIos) onIosSnapshot() else super<InputOps>.onSnapClick()

    override fun onRecordClick() = if (isIos) onIosRecord() else super<InputOps>.onRecordClick()

    override fun mirrorScreen() = if (isIos) onIosMirror() else super<ToolsOps>.mirrorScreen()

    override suspend fun capturePreview(): File? = if (isIos) capturePreviewIos() else super<ToolsOps>.capturePreview()

    override fun onKeyEvent(event: KeyEvent) = if (isIos) onIosKeyEvent(event) else super<InputOps>.onKeyEvent(event)

    override fun togglePlatform() =
        setPlatform(if (state.platform == Platform.IOS) Platform.ANDROID else Platform.IOS)

    // Writers run on several threads (logcat, perf, polling), so the read-modify-write must be atomic
    override fun setState(update: AppState.() -> AppState) {
        synchronized(stateLock) { state = state.update() }
    }

    override val iosDiagnostics: IosDiagnosticsController? = iosTerminal?.let { term ->
        IosDiagnosticsController(
            term, this, { state.ios }, { u -> setState { copy(ios = ios.u()) } }, { log(it) }, { t, m, e -> notify(t, m, e) },
            { resolveIosTargets() }, { state.ios.apps.firstOrNull { it.bundleId == state.ios.selectedApp } },
            { target, file -> screenshot(term, target, file) }, { filesDir }, { folderOpener(it) },
        )
    }

    fun wdaConfig() = WdaConfig(wdaTeamId.trim(), wdaBundlePrefix.trim(), wdaPath.trim(), wdaTag.trim().ifEmpty { WdaDefaults.TAG })

    override val iosWda: WdaManager? = iosTerminal?.let { term ->
        WdaManager(
            term, this, { wdaConfig() }, { udid -> state.ios.wda[udid] ?: WdaState() },
            { udid, wda -> setState { copy(ios = ios.copy(wda = if (wda.phase == WdaPhase.STOPPED) ios.wda - udid else ios.wda + (udid to wda))) } },
            { log(it) },
            { url -> WdaClient(url, echo = { msg -> log(msg) }) },
        )
    }

    override val iosWdaBuilder: WdaBuilder? = iosTerminal?.let { term ->
        WdaBuilder(term, this, { wdaConfig() }, { u -> setState { copy(ios = ios.u()) } }, { log(it) })
    }

    override val iosControls: IosControlsController? = iosTerminal?.let { term ->
        IosControlsController(
            term, this, { state.ios }, { u -> setState { copy(ios = ios.u()) } }, { log(it) }, { resolveIosTargets() },
            { state.ios.apps.firstOrNull { it.bundleId == state.ios.selectedApp } }, { filesDir },
        )
    }

    override val folderPull = FolderPullController(terminal, this, { state }, { setState(it) }, { log(it) })

    override val macroRecorder = MacroRecorder(terminal, this, { state }, { setState(it) }, { log(it) }) { iosScreenPoints() }

    override val logcat = LogcatController(
        terminal, this, { state }, { setState(it) }, { log(it) }, { t, m, e -> notify(t, m, e) },
    )

    data class AppState(
        val uiScale: Float = 1f,
        val isExiting: Boolean = false,
        val updateInfo: UpdateInfo? = null,
        val menuItemSelected: MenuItemId = MenuItemId.DEVICES,
        val platform: Platform = Platform.ANDROID,
        val ios: IosState = IosState(),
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
        adbBatcher.drain()
        setState { copy(adbLogs = listOf()) }
    }

    override fun log(log: String) {
        adbBatcher.add(log)
    }

    override var windowFocused = true
    override var noticeCount = 0

    // Toggles are remembered here because the device state is not read back
    override var darkModeOn = false
    override var autoRotationOn = true
    override var airplaneModeOn = false

    override var clipboardReader: () -> String? = {
        runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
        }.getOrNull()
    }

    override val macroPlayer = MacroPlayer(
        terminal, this, { state }, { setState(it) }, { log(it) }, { t, m, e -> notify(t, m, e) },
        { expandMacro(it) }, { selectedPackageOrNull() },
        iosTerminal?.let { term ->
            IosMacroRunner(term, { state.ios.targets }, { udid -> iosWda?.client(udid) }, { udid -> state.ios.wda[udid]?.takeIf { it.isReady }?.window })
        }, { resolveIosTargets() },
    )

    // Shell
    private val shell = ShellController(terminal, this, { state }, { setState(it) }, { shellLoadZshPref = it }, iosTerminal) { resolveIosTargets() }

    fun clearShellOutput() = shell.clearShellOutput()

    fun runShellCommand(input: String) = shell.runShellCommand(input)

    fun setShellLoadingZsh(enabled: Boolean) = shell.setShellLoadingZsh(enabled)

    fun setShellOnDevice(onDevice: Boolean) = shell.setShellOnDevice(onDevice)

    fun stopShellCommand() = shell.stopShellCommand()

    fun isBottomLogsShown() = state.isLogsAlwaysShown && state.menuItemSelected != MenuItemId.LOGS

    override var galleryDir: File = Gallery.dir()
    override var folderOpener: (File) -> Unit = { runCatching { java.awt.Desktop.getDesktop().open(it) } }
    override var imageCopier: (java.awt.Image) -> Unit = {
        utils.Clipboard.copyImage(Toolkit.getDefaultToolkit().systemClipboard, it)
    }

    // File explorer
    override var filesDir: File = File(System.getProperty("user.home"), ".adbugger/files")

    override val fileExplorer = FileExplorerController(terminal, this, { state }, { setState(it) }, { log(it) }, { filesDir }, folderPull)

    // Performance monitor

    private val perf = PerfController(
        terminal, this, { state }, { setState(it) }, { log(it) }, { selectedPackageOrNull() }, { filesDir }, { folderOpener(it) },
    )

    internal var perfIntervalMs: Long
        get() = perf.intervalMs
        set(value) { perf.intervalMs = value }

    fun startPerf() = perf.start()

    fun stopPerf() = perf.stop()

    fun exportPerfCsv() = perf.exportCsv()
}

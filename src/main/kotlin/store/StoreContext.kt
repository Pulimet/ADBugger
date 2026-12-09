package store

import androidx.compose.ui.input.key.key
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import model.CustomButton
import model.Macro
import model.MacroComposition
import model.MacroStep
import model.Package
import model.Shortcut
import model.ShortcutAction
import model.TrayNotice
import pref.CustomButtonStore
import pref.DeepLinkStore
import pref.IntentStore
import pref.MacroStore
import pref.MockLocationStore
import pref.ProfileStore
import pref.ShortcutStore
import store.AppStore.AppState
import store.AppStore.Companion.PACKAGE_NONE
import terminal.Terminal
import terminal.commands.InputCommands
import ui.navigation.sidebar.MenuItemId
import utils.Escaping
import utils.GlobalHotkeys

/** What the feature interfaces of [AppStore] need from it. The members are implemented by [AppStore]. */
interface StoreContext : CoroutineScope {
    val terminal: Terminal
    val state: AppStore.AppState

    fun setState(update: AppStore.AppState.() -> AppStore.AppState)

    fun log(log: String)

    val macroStore: MacroStore
    val customButtonStore: CustomButtonStore
    val deepLinkStore: DeepLinkStore
    val mockLocationStore: MockLocationStore
    val intentStore: IntentStore
    val profileStore: ProfileStore
    val shortcutStore: ShortcutStore
    val hotkeys: GlobalHotkeys
    val adbBatcher: LineBatcher
    val version: String

    val macroRecorder: MacroRecorder
    val macroPlayer: MacroPlayer
    val logcat: LogcatController
    val fileExplorer: FileExplorerController
    val folderPull: FolderPullController

    var macroIndependentTimelinesPref: Boolean
    var macroRecordTouchesPref: Boolean
    var macroRepeatPref: Int
    var macroSpeedPref: Float
    var macroStopOnErrorPref: Boolean
    var uiScalePref: Float
    var stopKeepListPref: List<String>
    var favoritePackagesPref: List<String>
    var selectedTargetsPref: List<String>
    var selectedPackagePref: String

    var windowFocused: Boolean
    var noticeCount: Int
    var darkModeOn: Boolean
    var autoRotationOn: Boolean
    var airplaneModeOn: Boolean
    var clipboardReader: () -> String?
    var galleryDir: File
    var folderOpener: (File) -> Unit
    var imageCopier: (java.awt.Image) -> Unit
    var filesDir: File

    fun convertToPackageList(list: List<String>) = list.map { Package(it) }

    // Macros
    fun textCommand(value: String) =
        InputCommands.sendTextCommand(Escaping.inputTextArgument(value))

    fun recordMacroCommand(command: String) = macroRecorder.recordCommand(command)

    fun recordMacroStep(step: MacroStep) = macroRecorder.recordStep(step)

    fun selectedPackageOrNull() = state.selectedPackage.takeIf { it.isNotBlank() && it != PACKAGE_NONE }

    /** Inlines `macro:` steps with the saved macros; logs and returns null on a missing macro or a cycle. */
    fun expandMacro(steps: List<MacroStep>): MacroComposition.Expanded? =
        MacroComposition.expand(steps) { name -> state.macros.firstOrNull { it.name == name }?.steps }
            .onFailure { log("Macro cannot run: ${it.message}") }
            .getOrNull()

    fun firstTargetOrLog(what: String): String? =
        state.selectedTargetsList.firstOrNull().also { if (it == null) log("Select a target to $what") }

    fun runOnSelected(commands: List<String>) {
        launch { commands.forEach { terminal.runShell(state.selectedTargetsList, it) } }
    }

    /** Runs a shell command on the selected targets (or all), logging its output so failures are visible. */
    fun runShellShowing(command: String, onResult: (List<String>) -> Unit = {}) {
        launch { onResult(terminal.runShellWithOutput(state.selectedTargetsList, command)) }
    }

    fun notify(title: String, message: String, isError: Boolean) {
        val id = ++noticeCount
        setState { copy(trayNotice = TrayNotice(id, title, message, isError)) }
    }

    fun getEmulatorsListClick() {
        launch {
            setState { copy(isEmulatorsLoading = true, emulatorsList = emptyList()) }
            val emulatorsList = terminal.emulators()
            delay(200)
            setState { copy(isEmulatorsLoading = false, emulatorsList = emulatorsList) }
        }
    }

    // Custom buttons
    fun reloadCustomButtons() {
        val shortcuts = shortcutStore.loadAll()
        val buttons = customButtonStore.loadAll().map { it.withShortcut(shortcuts) }
        setState { copy(customButtons = buttons) }
        updateHotkeys()
    }

    fun reloadMacros() {
        val shortcuts = shortcutStore.loadAll()
        setState { copy(macros = macroStore.loadAll().map { it.withShortcut(shortcuts) }) }
        updateHotkeys()
    }

    fun updateHotkeys() {
        val shortcuts = shortcutStore.loadAll()
        setState { copy(shortcuts = shortcuts) }
        hotkeys.update(shortcuts.keys, ::log)
    }

    fun Macro.withShortcut(all: Map<Shortcut, ShortcutAction>) =
        copy(shortcut = all.entries.firstOrNull { it.value == ShortcutAction.Macro(name) }?.key)


    // Shortcuts of buttons and macros used to be stored with them, move them to the ShortcutStore once
    fun migrateLegacyShortcuts() {
        val buttons = customButtonStore.loadAll()
        if (shortcutStore.migrateLegacy(buttons)) {
            buttons.filter { it.shortcut != null }.forEach { customButtonStore.save(it) }
        }
    }

    suspend fun getEnvironmentVariables() {
        val result: Map<String, String> = terminal.getEnvironmentVariables()
        setState { copy(environmentVariables = result) }
    }

    fun CustomButton.withShortcut(all: Map<Shortcut, ShortcutAction>) =
        copy(shortcut = all.entries.firstOrNull { it.value == ShortcutAction.CustomButton(name) }?.key)

    val isPlatformSwitchAvailable: Boolean

    fun togglePlatform()

    /** Opens [menuItemId], or the Devices page when the current platform has no such page. */
    fun showPage(menuItemId: MenuItemId) {
        val page = if (menuItemId.supportedOn(state.platform)) menuItemId else MenuItemId.DEVICES
        setState { copy(menuItemSelected = page) }
    }

    fun togglePalette() {
        setState { copy(paletteOpen = !paletteOpen) }
    }

    fun closePalette() {
        setState { copy(paletteOpen = false) }
    }
}

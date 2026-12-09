package store

import java.io.File
import model.BuiltInAction
import model.CustomButton
import model.Macro
import model.Shortcut
import model.ShortcutAction
import model.ShortcutFile

interface ShortcutOps : MacroOps, CustomButtonOps, PackageOps, InputOps, DeepLinkOps, DeviceTimeOps, NetworkLocationOps, ToolsOps, LogcatOps {
    fun onShortcutTriggered(action: ShortcutAction) {
        if (windowFocused) {
            runShortcutAction(action)
            return
        }
        val title = action.displayName()
        adbBatcher.drain()
        val logsBefore = state.adbLogs.size
        when (action) {
            is ShortcutAction.CustomButton ->
                state.customButtons.firstOrNull { it.name == action.name && it.type.supportedOn(state.platform) }
                    ?.let { runCustomButton(it) { ok, text -> notify(title, text, !ok) } }
                    ?: notify(title, "Button not found", true)
            is ShortcutAction.Macro -> {
                macroPlayer.notifyOnFinish = title
                runShortcutAction(action)
                if (!state.isMacroPlaying) macroPlayer.notifyOnFinish = null
            }
            is ShortcutAction.BuiltIn -> {
                runShortcutAction(action)
                adbBatcher.drain()
                val problem = state.adbLogs.drop(logsBefore).lastOrNull()
                notify(title, problem ?: "Done", problem != null)
            }
        }
    }

    fun setWindowActive(active: Boolean) {
        windowFocused = active
    }




    fun ShortcutAction.displayName() = when (this) {
        is ShortcutAction.BuiltIn -> BuiltInAction.fromId(id)?.title ?: id
        is ShortcutAction.CustomButton -> name
        is ShortcutAction.Macro -> name
    }

    fun clearTrayNotice() {
        setState { copy(trayNotice = null) }
    }

    /** Fires against the current mode: an action of the other platform is skipped with a log line. */
    fun runShortcutAction(action: ShortcutAction) {
        val mode = state.platform
        when (action) {
            is ShortcutAction.CustomButton -> state.customButtons.firstOrNull { it.name == action.name }?.let {
                if (it.type.supportedOn(mode)) runCustomButton(it) else log("'${it.name}' is not available in ${mode.name} mode")
            }
            is ShortcutAction.Macro -> state.macros.firstOrNull { it.name == action.name }?.let {
                if (it.platform == mode) playMacro(it.steps) else log("Macro '${it.name}' is for ${it.platform.name}, not ${mode.name} mode")
            }
            is ShortcutAction.BuiltIn -> BuiltInAction.fromId(action.id)?.let {
                if (it.supportedOn(mode)) runBuiltInAction(it) else log("'${it.title}' is not available in ${mode.name} mode")
            } ?: log("Unknown action '${action.id}'")
        }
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
            BuiltInAction.SWITCH_PLATFORM -> togglePlatform()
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
        val (entries, invalid) = runCatching { ShortcutFile.decode(utils.SafeFiles.readTextLimited(File(path))) }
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
}

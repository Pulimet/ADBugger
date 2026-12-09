package store

import androidx.compose.ui.input.key.type
import java.io.File
import model.Macro
import model.MacroCli
import model.Platform
import model.ios.IosMacroCli
import model.MacroFile
import model.MacroImportReview
import model.MacroPlayOptions
import model.MacroStep
import model.MacroStepType
import model.Shortcut
import model.ShortcutAction
import model.moved

interface MacroOps : IosOps {



    fun onMacroRecordToggle() = macroRecorder.toggle()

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
            is MacroStep.OpenUrl -> step.url.isNotBlank()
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
        if (state.platform == Platform.IOS) {
            return IosMacroCli.oneLiner(expanded.steps, resolveIosTargets().filter { it.isSimulator }.map { it.udid }, state.macroPlayOptions)
        }
        return MacroCli.oneLiner(expanded.steps, state.selectedTargetsList, selectedPackageOrNull(), state.macroPlayOptions)
    }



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
        if (!macroStore.save(Macro(trimmed, state.macroSteps, platform = state.platform))) {
            log("Macro is too long or its name is invalid")
            return
        }
        reloadMacros()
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
        val imported = runCatching { MacroFile.decode(utils.SafeFiles.readTextLimited(File(path))) }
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
                    is MacroStep.Adb -> "adb ${step.args}"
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

    fun saveImportedMacros(imported: List<Macro>, path: String) {
        val saved = imported.count { macroStore.save(it) }
        if (saved < imported.size) log("${imported.size - saved} macro(s) skipped: too long or invalid name")
        log("Imported $saved macro(s) from $path (existing macros with the same name were replaced)")
        reloadMacros()
    }

    fun loadMacroToEditor(macro: Macro) {
        setState { copy(macroSteps = macro.steps, isMacroRecording = false) }
    }

    /** Plays [steps]; when they use `${text:...}` values that are not in [texts], asks for them first. */
    fun playMacro(steps: List<MacroStep>, texts: Map<String, String> = emptyMap()) = macroPlayer.play(steps, texts)

    fun answerMacroPrompt(values: Map<String, String>?) {
        val prompt = state.macroPrompt ?: return
        setState { copy(macroPrompt = null) }
        if (values != null) playMacro(prompt.steps, values)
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

    fun stopMacro() = macroPlayer.stop()
}

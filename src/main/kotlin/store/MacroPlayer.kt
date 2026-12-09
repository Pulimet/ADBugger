package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import model.MacroChecks
import model.MacroComposition
import model.MacroPlayOptions
import model.MacroPrompt
import model.MacroRunResult
import model.MacroRunStatus
import model.MacroStep
import model.MacroVariables
import model.Platform
import model.ScreenSize
import model.ios.IosMacroRouting
import model.ios.IosStepRoute
import model.ios.IosTarget
import terminal.Terminal
import terminal.process.CommandResult

/** Macro playback on the selected targets, split out of [AppStore]. */
class MacroPlayer(
    private val terminal: Terminal,
    private val scope: CoroutineScope,
    private val state: () -> AppStore.AppState,
    private val update: (AppStore.AppState.() -> AppStore.AppState) -> Unit,
    private val log: (String) -> Unit,
    private val notify: (title: String, message: String, isError: Boolean) -> Unit,
    private val expand: (List<MacroStep>) -> MacroComposition.Expanded?,
    private val selectedPackage: () -> String?,
    private val iosRunner: IosMacroRunner? = null,
    private val iosTargets: () -> List<IosTarget> = { emptyList() },
) {
    private val isIos get() = state().platform == Platform.IOS
    private var playJob: Job? = null

    /** When set, a tray notice with this title is posted once the current run ends. */
    var notifyOnFinish: String? = null

    /** Plays [steps]; when they use `${text:...}` values that are not in [texts], asks for them first. */
    fun play(steps: List<MacroStep>, texts: Map<String, String> = emptyMap()) {
        if (state().isMacroPlaying || state().isMacroRecording || steps.isEmpty()) return
        val expanded = expand(steps) ?: return
        val missing = MacroVariables.textLabels(expanded.steps) - texts.keys
        if (missing.isNotEmpty()) {
            update { copy(macroPrompt = MacroPrompt(steps, missing)) }
            return
        }
        val packageName = selectedPackage()
        if (packageName == null && MacroVariables.usesPackage(expanded.steps)) {
            log("Macro not played: select a package for \${package}")
            return
        }
        val resolved = expanded.steps.map { MacroVariables.resolve(it, packageName, texts) }
        val origins = expanded.origins
        update { copy(isMacroPlaying = true, macroRunResults = emptyList()) }
        playJob = scope.launch {
            try {
                val serials = if (isIos) iosTargets().map { it.udid } else terminal.resolveTargets(state().selectedTargetsList)
                if (serials.isEmpty()) {
                    log("Macro not played: no ${if (isIos) "iOS target" else "device"} connected")
                    return@launch
                }
                val startedAt = System.currentTimeMillis()
                update { copy(macroRunResults = serials.map { MacroRunResult(it) }) }
                iosRunner?.markStart()
                if (!isIos && MacroChecks.needsStartMark(resolved)) {
                    terminal.runScriptPerDevice(serials.associateWith { MacroChecks.MARK_START }, 30)
                }
                if (state().isMacroIndependentTimelines) {
                    coroutineScope {
                        serials.forEach { serial -> scope.launch { replay(resolved, origins, listOf(serial), startedAt) } }
                    }
                } else {
                    replay(resolved, origins, serials, startedAt)
                }
            } finally {
                notifyOnFinish?.let { title ->
                    notifyOnFinish = null
                    val failed = state().macroRunResults.count { it.status != MacroRunStatus.PASSED }
                    notify(title, if (failed == 0) "Macro finished" else "Macro failed on $failed device(s)", failed > 0)
                }
                update {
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

    // With Stop on error a device that fails a step skips the rest of the macro; the others continue
    // [origins] maps each expanded step to the step of the played macro that results report
    private suspend fun replay(steps: List<MacroStep>, origins: List<Int>, serials: List<String>, startedAt: Long) {
        val options = state().macroPlayOptions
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
                is MacroStep.LaunchApp, is MacroStep.StopApp, is MacroStep.OpenUrl, is MacroStep.Screenshot, is MacroStep.Wait,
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
                    if (state().isMacroStopOnError && failed.isNotEmpty()) {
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
        // A computer command without ${serial} runs once for every platform
        if (isIos && iosRunner != null && !(step is MacroStep.Local && IosMacroRouting.route(step) == IosStepRoute.BOTH)) {
            return iosRunner.run(step, serials, screens)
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

            is MacroStep.Command, is MacroStep.LaunchApp, is MacroStep.StopApp, is MacroStep.OpenUrl ->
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
        update { copy(macroRunResults = macroRunResults.map { if (it.serial == serial) it.change() else it }) }
    }

    fun stop() {
        playJob?.cancel()
    }
}

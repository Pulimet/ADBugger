package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import model.MacroStep
import model.ScreenSize
import model.TouchRecorder
import terminal.Terminal

/** Macro recording (actions and device touches), split out of [AppStore]. */
class MacroRecorder(
    private val terminal: Terminal,
    private val scope: CoroutineScope,
    private val state: () -> AppStore.AppState,
    private val update: (AppStore.AppState.() -> AppStore.AppState) -> Unit,
    private val log: (String) -> Unit,
    private val iosScreen: suspend () -> ScreenSize? = { null },
) {
    private var touchJob: Job? = null
    private var lastStepAt = 0L

    /** Screen of the first target, used to record pixel taps as fractions. */
    var screen: ScreenSize? = null
        private set

    fun recordCommand(command: String) = recordStep(MacroStep.Command(command))

    // [startedAt] is when the action began; a recorded swipe or long press ends later than it starts
    fun recordStep(step: MacroStep, startedAt: Long = System.currentTimeMillis()) {
        if (!state().isMacroRecording) return
        val now = System.currentTimeMillis()
        val gap = startedAt - lastStepAt
        lastStepAt = now
        val steps = ArrayList(state().macroSteps)
        if (steps.isNotEmpty() && gap >= MIN_RECORDED_DELAY_MS) steps.add(MacroStep.Delay(gap))
        steps.add(step)
        update { copy(macroSteps = steps) }
    }

    fun toggle() {
        touchJob?.cancel()
        touchJob = null
        if (state().isMacroRecording) {
            update { copy(isMacroRecording = false) }
            return
        }
        lastStepAt = System.currentTimeMillis()
        screen = null
        update { copy(isMacroRecording = true, macroSteps = emptyList()) }
        if (state().platform == model.Platform.IOS) {
            // Only in-app input is recorded on iOS, there is no device touch stream
            scope.launch { screen = iosScreen() }
            return
        }
        // Taps typed in pixels are recorded as screen fractions of the first target
        scope.launch {
            val serial = terminal.resolveTargets(state().selectedTargetsList).firstOrNull() ?: return@launch
            screen = terminal.screenSizes(listOf(serial))[serial]
            if (state().isMacroRecordTouches && state().isMacroRecording) recordDeviceTouches(serial)
        }
    }

    // Streams getevent from the device until recording stops, turning finger gestures into tap and swipe steps
    private fun recordDeviceTouches(serial: String) {
        touchJob = scope.launch {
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
                scope.launch { recordStep(touch.step, startedAt) }
            }
        }
    }

    companion object {
        const val MIN_RECORDED_DELAY_MS = 100L
    }
}

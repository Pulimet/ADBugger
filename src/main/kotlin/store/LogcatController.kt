package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import model.CrashDetector
import terminal.Terminal
import utils.ShellQuote

/** Logcat streaming, the activity listener and crash detection, split out of [AppStore]. */
class LogcatController(
    private val terminal: Terminal,
    private val scope: CoroutineScope,
    private val state: () -> AppStore.AppState,
    private val update: (AppStore.AppState.() -> AppStore.AppState) -> Unit,
    private val log: (String) -> Unit,
    private val notify: (title: String, message: String, isError: Boolean) -> Unit,
) {
    private var logcatJob: Job? = null
    private var activitiesJob: Job? = null
    private var pendingCrash = false
    private val batcher = LineBatcher(scope) { lines ->
        update { copy(logcatLogs = logcatLogs.appendCapped(lines, AppStore.MAX_LOG_LINES)) }
    }

    fun startStop(buffer: String, format: String, priorityLevel: String, tag: String) {
        if (state().isLogcatRunning) {
            stop()
            return
        }
        if (state().selectedTargetsList.size != 1) {
            log("Please select only one target to start logcat")
            return
        }
        update { copy(isLogcatRunning = true) }
        logcatJob = scope.launch {
            terminal.logcat(state().selectedTargetsList[0], buffer, format, priorityLevel, tag) { onLine(it) }
        }
    }

    private fun stop() {
        log("Stopping logcat")
        logcatJob?.cancel()
        update { copy(isLogcatRunning = false) }
    }

    fun listenForActivities() {
        if (state().isLogcatActivitiesRunning) {
            log("Logcat activities already running")
            return
        }
        if (state().selectedTargetsList.size != 1) {
            log("Please select only one target to listen for activities")
            return
        }
        update { copy(isLogcatActivitiesRunning = true) }
        activitiesJob = scope.launch {
            terminal.listenForActivities(state().selectedTargetsList[0]) {
                toStartActivityCommand(it)?.let { result -> onLine(result) }
            }
        }
    }

    fun stopActivities() {
        log("Stopping logcat activities")
        activitiesJob?.cancel()
        update { copy(isLogcatActivitiesRunning = false) }
    }

    fun clearLocal() {
        batcher.drain()
        update { copy(logcatLogs = arrayListOf()) }
    }

    fun clearOnTarget() = withSingleTarget("clear logcat") { terminal.clearLogcat(it) }

    fun saveToDesktop() = withSingleTarget("save the logs") {
        val file = terminal.saveLogcatToDesktop(it)
        log(if (file != null) "Logs saved to ${file.absolutePath}" else "Saving logs failed")
    }

    fun saveBugreport() = withSingleTarget("save bugreport") { terminal.saveBugReport(it) }

    private fun withSingleTarget(action: String, block: suspend (String) -> Unit) {
        if (state().selectedTargetsList.size != 1) {
            log("Please select only one target to $action")
            return
        }
        val target = state().selectedTargetsList[0]
        scope.launch { block(target) }
    }

    private fun toStartActivityCommand(line: String): String? {
        val match = Regex("act=([^ ]+) .* cmp=([^ ]+)").find(line) ?: return null
        val act = match.groupValues[1]
        val cmp = match.groupValues[2]
        if (!ShellQuote.isSafeComponent(act) || !ShellQuote.isSafeComponent(cmp)) return null
        return "adb shell am start -a '$act' -n '$cmp'"
    }

    private fun onLine(line: String) {
        detectCrash(line)
        batcher.add(line)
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
}

package store

import java.awt.Desktop
import kotlinx.coroutines.launch

interface LogcatOps : StoreContext {
    // Logcat (see LogcatController)
    fun startStopLogcat(buffer: String, format: String, priorityLevel: String, tag: String) =
        logcat.startStop(buffer, format, priorityLevel, tag)

    fun onListenForActivities() = logcat.listenForActivities()
    fun stopLogcatActivities() = logcat.stopActivities()
    fun clearLocalLogcatLogs() = logcat.clearLocal()
    fun clearTargetLogcatLogs() = logcat.clearOnTarget()
    fun saveLogcatLogsToDesktop() = logcat.saveToDesktop()
    fun saveBugreport() = logcat.saveBugreport()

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
}

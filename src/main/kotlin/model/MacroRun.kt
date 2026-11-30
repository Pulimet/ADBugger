package model

enum class MacroRunStatus(val label: String) {
    RUNNING("Running"),
    PASSED("Passed"),
    FAILED("Failed"),
    STOPPED("Stopped"),
}

/** Result of the last macro run on one device. [failedStepIndex] is the first failing step (0 based). */
data class MacroRunResult(
    val serial: String,
    val status: MacroRunStatus = MacroRunStatus.RUNNING,
    val failedStepIndex: Int? = null,
    val durationMs: Long = 0,
    val lastOutput: List<String> = emptyList(),
)

/** Asks for the `${text:Label}` values of [steps] before they are played. */
data class MacroPrompt(val steps: List<MacroStep>, val labels: List<String>)

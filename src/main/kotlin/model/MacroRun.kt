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
    /** Completed passes through the macro, see [MacroPlayOptions.repeat]. */
    val runs: Int = 0,
    /** The pass (1 based) in which [failedStepIndex] failed. */
    val failedRun: Int? = null,
)

/** How a macro is played: [repeat] times (0 means until stopped), with waits divided by [speed]. */
data class MacroPlayOptions(val repeat: Int = 1, val speed: Float = 1f) {
    val loop: Boolean get() = repeat == 0

    fun delayMs(ms: Long): Long = Math.round(ms / speed.toDouble())

    companion object {
        val REPEATS = listOf(1, 2, 3, 5, 10, 20, 50, 100, 0)
        val SPEEDS = listOf(0.5f, 1f, 2f)

        fun repeatLabel(repeat: Int) = when (repeat) {
            0 -> "Until stopped"
            1 -> "Once"
            else -> "$repeat times"
        }

        fun speedLabel(speed: Float) = "${if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()}x"
    }
}

/** Asks for the `${text:Label}` values of [steps] before they are played. */
/** Imported macros with steps that run on this computer, waiting for the user to approve them. */
data class MacroImportReview(val path: String, val macros: List<Macro>, val hostSteps: List<String>)

data class MacroPrompt(val steps: List<MacroStep>, val labels: List<String>)

package terminal.process

/** Outcome of a finished process. [exitCode] is -1 when the process could not run or timed out. */
data class CommandResult(val exitCode: Int, val output: List<String>, val error: List<String> = emptyList()) {
    val isSuccess get() = exitCode == 0

    /** Output and error lines without blanks, error first since it explains a failure. */
    val lines get() = (error + output).map { it.trim() }.filter { it.isNotEmpty() }
}

package model

sealed interface MacroStep {
    data class Command(val command: String) : MacroStep
    data class Delay(val ms: Long) : MacroStep

    fun encode(): String = when (this) {
        is Command -> "$CMD_PREFIX$command"
        is Delay -> "$DELAY_PREFIX$ms"
    }

    fun label(): String = when (this) {
        is Command -> command
        is Delay -> "Wait $ms ms"
    }

    companion object {
        private const val CMD_PREFIX = "cmd:"
        private const val DELAY_PREFIX = "delay:"

        fun decode(line: String): MacroStep? = when {
            line.startsWith(CMD_PREFIX) -> line.removePrefix(CMD_PREFIX).takeIf { it.isNotBlank() }?.let(::Command)
            line.startsWith(DELAY_PREFIX) -> line.removePrefix(DELAY_PREFIX).toLongOrNull()
                ?.takeIf { it >= 0 }?.let(::Delay)

            else -> null
        }
    }
}

data class Macro(val name: String, val steps: List<MacroStep>) {
    fun encodeSteps(): String = steps.joinToString("\n") { it.encode() }

    companion object {
        fun decodeSteps(name: String, raw: String) =
            Macro(name, raw.lines().mapNotNull { MacroStep.decode(it) })
    }
}

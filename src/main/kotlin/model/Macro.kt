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

object MacroFile {
    private const val HEADER = "# ADBugger macros v1"
    private const val NAME_PREFIX = "@macro "

    fun encode(macros: List<Macro>): String =
        (listOf(HEADER) + macros.flatMap { listOf(NAME_PREFIX + it.name) + it.steps.map(MacroStep::encode) })
            .joinToString("\n") + "\n"

    fun decode(text: String): List<Macro> {
        val result = mutableListOf<Macro>()
        var name: String? = null
        var steps = mutableListOf<MacroStep>()
        fun flush() {
            name?.let { result.add(Macro(it, steps)) }
            steps = mutableListOf()
        }
        text.lines().forEach { line ->
            if (line.startsWith(NAME_PREFIX)) {
                flush()
                name = line.removePrefix(NAME_PREFIX).trim().takeIf { it.isNotEmpty() }
            } else {
                MacroStep.decode(line)?.let { steps.add(it) }
            }
        }
        flush()
        return result.filter { it.steps.isNotEmpty() }
    }
}

data class Macro(val name: String, val steps: List<MacroStep>) {
    fun encodeSteps(): String = steps.joinToString("\n") { it.encode() }

    companion object {
        fun decodeSteps(name: String, raw: String) =
            Macro(name, raw.lines().mapNotNull { MacroStep.decode(it) })
    }
}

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

    fun toCliCommand(serials: List<String> = emptyList()): String = MacroCli.oneLiner(steps, serials)

    companion object {
        fun decodeSteps(name: String, raw: String) =
            Macro(name, raw.lines().mapNotNull { MacroStep.decode(it) })
    }
}

object MacroCli {
    private const val ALL_DEVICES = "S=\$(adb devices | awk 'NR>1 && \$2==\"device\"{print \$1}')"

    /**
     * Builds a POSIX shell one-liner that replays [steps] the same way the app does:
     * each command runs on every serial at the same time, then waits are slept.
     * With no serials it runs on every connected device, like the app does when no target is selected.
     */
    fun oneLiner(steps: List<MacroStep>, serials: List<String> = emptyList()): String {
        val hasCommands = steps.any { it is MacroStep.Command }
        val parts = steps.mapNotNull { step ->
            when (step) {
                is MacroStep.Command -> commandOn(serials, step.command)
                is MacroStep.Delay -> if (step.ms > 0) "sleep ${formatSeconds(step.ms)}" else null
            }
        }
        val prefix = if (serials.isEmpty() && hasCommands) listOf(ALL_DEVICES) else emptyList()
        return (prefix + parts).joinToString("; ")
    }

    private fun commandOn(serials: List<String>, command: String): String = when (serials.size) {
        0 -> "for s in \$S; do adb -s \$s shell $command & done; wait"
        1 -> "adb -s ${serials[0]} shell $command"
        else -> serials.joinToString(" & ", postfix = " & wait") { "adb -s $it shell $command" }
    }

    private fun formatSeconds(ms: Long): String =
        if (ms % 1000 == 0L) "${ms / 1000}" else "%d.%03d".format(ms / 1000, ms % 1000).trimEnd('0')
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

package model

sealed interface MacroStep {
    data class Command(val command: String) : MacroStep
    data class Delay(val ms: Long) : MacroStep

    /** A tap at a position given in hundredths of a percent of the screen (0..9999), so it fits any resolution. */
    data class Tap(val x: Int, val y: Int) : MacroStep

    /** A swipe with positions in hundredths of a percent of the screen (0..9999), see [Tap]. */
    data class Swipe(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val ms: Int) : MacroStep

    fun encode(): String = when (this) {
        is Command -> "$CMD_PREFIX$command"
        is Delay -> "$DELAY_PREFIX$ms"
        is Tap -> "$TAP_PREFIX${editText()}"
        is Swipe -> "$SWIPE_PREFIX${editText()}"
    }

    fun label(): String = when (this) {
        is Command -> command
        is Delay -> "Wait $ms ms"
        is Tap -> "Tap ${percent(x)}%, ${percent(y)}%"
        is Swipe -> "Swipe ${percent(x1)}%, ${percent(y1)}% to ${percent(x2)}%, ${percent(y2)}% in $ms ms"
    }

    /** The text shown when editing the step; [withEditText] parses it back. */
    fun editText(): String = when (this) {
        is Command -> command
        is Delay -> ms.toString()
        is Tap -> "${percent(x)},${percent(y)}"
        is Swipe -> "${percent(x1)},${percent(y1)},${percent(x2)},${percent(y2)},$ms"
    }

    fun withEditText(text: String): MacroStep? {
        val trimmed = text.trim()
        return when (this) {
            is Command -> trimmed.takeIf { it.isNotEmpty() }?.let(::Command)
            is Delay -> decode(DELAY_PREFIX + trimmed)
            is Tap -> decode(TAP_PREFIX + trimmed.replace(" ", ""))
            is Swipe -> decode(SWIPE_PREFIX + trimmed.replace(" ", ""))
        }
    }

    /** The shell command for this step on a screen of [screen] size, or null for steps that are not commands. */
    fun shellCommand(screen: ScreenSize?): String? = when (this) {
        is Command -> command
        is Delay -> null
        is Tap -> screen?.let { "input tap ${it.xPx(x)} ${it.yPx(y)}" }
        is Swipe -> screen?.let { "input swipe ${it.xPx(x1)} ${it.yPx(y1)} ${it.xPx(x2)} ${it.yPx(y2)} $ms" }
    }

    val needsScreen: Boolean get() = this is Tap || this is Swipe

    companion object {
        private const val CMD_PREFIX = "cmd:"
        private const val DELAY_PREFIX = "delay:"
        private const val TAP_PREFIX = "tap:"
        private const val SWIPE_PREFIX = "swipe:"
        const val SCALE = 10_000

        fun decode(line: String): MacroStep? = when {
            line.startsWith(CMD_PREFIX) -> line.removePrefix(CMD_PREFIX).takeIf { it.isNotBlank() }?.let(::Command)
            line.startsWith(DELAY_PREFIX) -> line.removePrefix(DELAY_PREFIX).toLongOrNull()
                ?.takeIf { it >= 0 }?.let(::Delay)

            line.startsWith(TAP_PREFIX) -> positions(line.removePrefix(TAP_PREFIX), 2)
                ?.let { (x, y) -> Tap(x, y) }

            line.startsWith(SWIPE_PREFIX) -> {
                val parts = line.removePrefix(SWIPE_PREFIX).split(',')
                val ms = parts.lastOrNull()?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                val p = positions(parts.dropLast(1).joinToString(","), 4)
                if (ms == null || p == null) null else Swipe(p[0], p[1], p[2], p[3], ms)
            }

            else -> null
        }

        /**
         * Converts a pixel on a screen [size] pixels long into hundredths of a percent.
         * Uses the pixel center, so converting back on the same screen gives the same pixel.
         */
        fun fraction(px: Int, size: Int): Int =
            Math.round((px + 0.5) * SCALE / size.coerceAtLeast(1)).toInt().coerceIn(0, SCALE - 1)

        private fun positions(text: String, count: Int): List<Int>? {
            val values = text.split(',').map { it.trim().toBigDecimalOrNull() }
            if (values.size != count || values.any { it == null }) return null
            val scaled = values.map { it!!.movePointRight(2).toDouble() }
            if (scaled.any { it < 0 || it >= SCALE }) return null
            return scaled.map { Math.round(it).toInt().coerceAtMost(SCALE - 1) }
        }

        private fun percent(value: Int): String =
            java.math.BigDecimal(value).movePointLeft(2).stripTrailingZeros().toPlainString()
    }
}

/** A device screen in pixels, as reported by `wm size` (the override size when one is set). */
data class ScreenSize(val width: Int, val height: Int) {
    fun xPx(fraction: Int) = (width.toLong() * fraction / MacroStep.SCALE).toInt()
    fun yPx(fraction: Int) = (height.toLong() * fraction / MacroStep.SCALE).toInt()

    companion object {
        private val SIZE = Regex("""(\d+)x(\d+)""")

        /** Parses `wm size` output; the last line wins, so an override size beats the physical one. */
        fun parse(lines: List<String>): ScreenSize? = lines.mapNotNull { line ->
            SIZE.find(line)?.destructured?.let { (w, h) -> ScreenSize(w.toInt(), h.toInt()) }
        }.lastOrNull()?.takeIf { it.width > 0 && it.height > 0 }
    }
}

object MacroFile {
    private const val HEADER = "# ADBugger macros v2"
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

    // Reads the screen size on the device ($1 width, $2 height) so taps and swipes fit every resolution
    private const val READ_SIZE = "set -- \$(wm size | tail -n 1 | cut -d\" \" -f3 | tr x \" \")"

    /**
     * Builds a POSIX shell one-liner that replays [steps] the same way the app does:
     * each command runs on every serial at the same time, then waits are slept.
     * With no serials it runs on every connected device, like the app does when no target is selected.
     */
    fun oneLiner(steps: List<MacroStep>, serials: List<String> = emptyList()): String {
        val hasCommands = steps.any { it !is MacroStep.Delay }
        val parts = steps.mapNotNull { step ->
            when (step) {
                is MacroStep.Command -> commandOn(serials, step.command)
                is MacroStep.Delay -> if (step.ms > 0) "sleep ${formatSeconds(step.ms)}" else null
                is MacroStep.Tap -> commandOn(serials, "'$READ_SIZE; input tap ${px(1, step.x)} ${px(2, step.y)}'")
                is MacroStep.Swipe -> commandOn(
                    serials,
                    "'$READ_SIZE; input swipe ${px(1, step.x1)} ${px(2, step.y1)} " +
                        "${px(1, step.x2)} ${px(2, step.y2)} ${step.ms}'"
                )
            }
        }
        val prefix = if (serials.isEmpty() && hasCommands) listOf(ALL_DEVICES) else emptyList()
        return (prefix + parts).joinToString("; ")
    }

    private fun px(arg: Int, fraction: Int) = "\$((\$$arg*$fraction/${MacroStep.SCALE}))"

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

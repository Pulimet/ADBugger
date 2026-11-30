package model

sealed interface MacroStep {
    data class Command(val command: String) : MacroStep
    data class Delay(val ms: Long) : MacroStep

    /** A tap at a position given in hundredths of a percent of the screen (0..9999), so it fits any resolution. */
    data class Tap(val x: Int, val y: Int) : MacroStep

    /** A swipe with positions in hundredths of a percent of the screen (0..9999), see [Tap]. */
    data class Swipe(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val ms: Int) : MacroStep

    /** A host adb command run for each device, e.g. `install app.apk` becomes `adb -s <serial> install app.apk`. */
    data class Adb(val args: String) : MacroStep

    /** A command run on the computer, not on the device. */
    data class Local(val command: String) : MacroStep

    data class LaunchApp(val packageName: String) : MacroStep
    data class StopApp(val packageName: String) : MacroStep

    /** Saves a screenshot of each device to the Desktop; [name] is the file name prefix. */
    data class Screenshot(val name: String = "") : MacroStep {
        fun fileName(serial: String, stamp: Long) = "${safeName(name.ifBlank { "macro" })}_${safeName(serial)}_$stamp.png"
    }

    fun encode(): String = "${type.prefix}${editText()}"

    val type: MacroStepType
        get() = when (this) {
            is Command -> MacroStepType.SHELL
            is Delay -> MacroStepType.DELAY
            is Tap -> MacroStepType.TAP
            is Swipe -> MacroStepType.SWIPE
            is Adb -> MacroStepType.ADB
            is Local -> MacroStepType.LOCAL
            is LaunchApp -> MacroStepType.LAUNCH_APP
            is StopApp -> MacroStepType.STOP_APP
            is Screenshot -> MacroStepType.SCREENSHOT
        }

    fun label(): String = when (this) {
        is Command -> command
        is Delay -> "Wait $ms ms"
        is Tap -> "Tap ${percent(x)}%, ${percent(y)}%"
        is Swipe -> "Swipe ${percent(x1)}%, ${percent(y1)}% to ${percent(x2)}%, ${percent(y2)}% in $ms ms"
        is Adb -> "adb $args"
        is Local -> "Computer: $command"
        is LaunchApp -> "Launch $packageName"
        is StopApp -> "Stop $packageName"
        is Screenshot -> if (name.isBlank()) "Screenshot" else "Screenshot $name"
    }

    /** The text shown when editing the step; [withEditText] parses it back. */
    fun editText(): String = when (this) {
        is Command -> command
        is Delay -> ms.toString()
        is Tap -> "${percent(x)},${percent(y)}"
        is Swipe -> "${percent(x1)},${percent(y1)},${percent(x2)},${percent(y2)},$ms"
        is Adb -> args
        is Local -> command
        is LaunchApp -> packageName
        is StopApp -> packageName
        is Screenshot -> name
    }

    fun withEditText(text: String): MacroStep? = type.create(text)

    /** The adb shell command for this step on a screen of [screen] size, or null for steps that do not run in adb shell. */
    fun shellCommand(screen: ScreenSize?): String? = when (this) {
        is Command -> command
        is Delay, is Adb, is Local, is Screenshot -> null
        is Tap -> screen?.let { "input tap ${it.xPx(x)} ${it.yPx(y)}" }
        is Swipe -> screen?.let { "input swipe ${it.xPx(x1)} ${it.yPx(y1)} ${it.xPx(x2)} ${it.yPx(y2)} $ms" }
        is LaunchApp -> "monkey -p $packageName -c android.intent.category.LAUNCHER 1"
        is StopApp -> "am force-stop $packageName"
    }

    val needsScreen: Boolean get() = this is Tap || this is Swipe

    /** False for steps that only run on the computer. */
    val runsOnDevice: Boolean get() = this !is Delay && this !is Local

    companion object {
        const val SCALE = 10_000

        fun decode(line: String): MacroStep? {
            val type = MacroStepType.entries.firstOrNull { line.startsWith(it.prefix) } ?: return null
            val value = line.removePrefix(type.prefix)
            return when (type) {
                MacroStepType.SHELL -> value.takeIf { it.isNotBlank() }?.let(::Command)
                MacroStepType.DELAY -> value.toLongOrNull()?.takeIf { it >= 0 }?.let(::Delay)
                MacroStepType.TAP -> positions(value, 2)?.let { (x, y) -> Tap(x, y) }
                MacroStepType.SWIPE -> {
                    val parts = value.split(',')
                    val ms = parts.lastOrNull()?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                    val p = positions(parts.dropLast(1).joinToString(","), 4)
                    if (ms == null || p == null) null else Swipe(p[0], p[1], p[2], p[3], ms)
                }

                MacroStepType.ADB -> value.trim().takeIf { it.isNotEmpty() }?.let(::Adb)
                MacroStepType.LOCAL -> value.trim().takeIf { it.isNotEmpty() }?.let(::Local)
                MacroStepType.LAUNCH_APP -> value.trim().takeIf { it.isNotEmpty() }?.let(::LaunchApp)
                MacroStepType.STOP_APP -> value.trim().takeIf { it.isNotEmpty() }?.let(::StopApp)
                MacroStepType.SCREENSHOT -> Screenshot(value.trim())
            }
        }

        fun safeName(text: String) = text.replace(Regex("[^A-Za-z0-9._-]"), "_")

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

/** Step kinds, with the line prefix used in saved macros and the hint shown when adding one. */
enum class MacroStepType(val prefix: String, val title: String, val hint: String) {
    SHELL("cmd:", "adb shell", "adb shell command, e.g. input keyevent 4"),
    DELAY("delay:", "Wait", "Wait ms, e.g. 1000"),
    TAP("tap:", "Tap", "x %, y %, e.g. 50,25"),
    SWIPE("swipe:", "Swipe", "x1 %, y1 %, x2 %, y2 %, ms, e.g. 50,80,50,20,300"),
    ADB("adb:", "adb", "adb arguments per device, e.g. install /path/app.apk"),
    LOCAL("local:", "Computer", "Command on this computer, e.g. ./gradlew installDebug"),
    LAUNCH_APP("launchApp:", "Launch app", "Package, e.g. com.example.app"),
    STOP_APP("stopApp:", "Stop app", "Package, e.g. com.example.app"),
    SCREENSHOT("screenshot:", "Screenshot", "File name prefix (optional), saved to the Desktop");

    /** Builds a step of this type from editor text, or null when the text is not valid for it. */
    fun create(text: String): MacroStep? {
        val trimmed = text.trim()
        val value = if (this == TAP || this == SWIPE) trimmed.replace(" ", "") else trimmed
        return MacroStep.decode(prefix + value)?.takeIf { it !is MacroStep.Delay || it.ms > 0 }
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
        val hasDeviceSteps = steps.any { it.runsOnDevice }
        val parts = steps.mapNotNull { step ->
            when (step) {
                is MacroStep.Delay -> if (step.ms > 0) "sleep ${formatSeconds(step.ms)}" else null
                is MacroStep.Local -> step.command
                is MacroStep.Command, is MacroStep.LaunchApp, is MacroStep.StopApp ->
                    shellOn(serials, step.shellCommand(null)!!)

                is MacroStep.Tap -> shellOn(serials, "'$READ_SIZE; input tap ${px(1, step.x)} ${px(2, step.y)}'")
                is MacroStep.Swipe -> shellOn(
                    serials,
                    "'$READ_SIZE; input swipe ${px(1, step.x1)} ${px(2, step.y1)} " +
                        "${px(1, step.x2)} ${px(2, step.y2)} ${step.ms}'"
                )

                is MacroStep.Adb -> onDevices(serials) { "adb -s $it ${step.args}" }
                is MacroStep.Screenshot -> onDevices(serials) { serial ->
                    val prefix = MacroStep.safeName(step.name.ifBlank { "macro" })
                    "adb -s $serial exec-out screencap -p > ~/Desktop/${prefix}_${serial}_\$(date +%s).png"
                }
            }
        }
        val prefix = if (serials.isEmpty() && hasDeviceSteps) listOf(ALL_DEVICES) else emptyList()
        return (prefix + parts).joinToString("; ")
    }

    private fun px(arg: Int, fraction: Int) = "\$((\$$arg*$fraction/${MacroStep.SCALE}))"

    private fun shellOn(serials: List<String>, command: String) = onDevices(serials) { "adb -s $it shell $command" }

    // Runs the command built for each serial at the same time; with no serials it loops over $S
    private fun onDevices(serials: List<String>, build: (String) -> String): String = when (serials.size) {
        0 -> "for s in \$S; do ${build("\$s")} & done; wait"
        1 -> build(serials[0])
        else -> serials.joinToString(" & ", postfix = " & wait") { build(it) }
    }

    private fun formatSeconds(ms: Long): String =
        if (ms % 1000 == 0L) "${ms / 1000}" else "%d.%03d".format(ms / 1000, ms % 1000).trimEnd('0')
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

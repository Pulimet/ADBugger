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

    /** Waits until [condition] holds for [target] on the device, failing after [timeoutSec] seconds. */
    data class Wait(val condition: Condition, val target: String, val timeoutSec: Int = DEFAULT_WAIT_SECONDS) : MacroStep

    /**
     * Fails the step unless [condition] holds right now. For [Condition.LOG] it fails when a log line
     * matching [target] was written since the macro started.
     */
    data class Assert(val condition: Condition, val target: String) : MacroStep

    /** Plays the saved macro [name] in place of this step, see [MacroComposition]. */
    data class RunMacro(val name: String) : MacroStep

    enum class Condition { ACTIVITY, LOG, UI }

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
            is Wait -> when (condition) {
                Condition.ACTIVITY -> MacroStepType.WAIT_ACTIVITY
                Condition.LOG -> MacroStepType.WAIT_LOG
                Condition.UI -> MacroStepType.WAIT_UI
            }

            is Assert -> when (condition) {
                Condition.ACTIVITY -> MacroStepType.ASSERT_ACTIVITY
                Condition.LOG -> MacroStepType.ASSERT_LOG_ABSENT
                Condition.UI -> MacroStepType.ASSERT_UI
            }

            is RunMacro -> MacroStepType.RUN_MACRO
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
        is Wait -> when (condition) {
            Condition.ACTIVITY -> "Wait for activity $target"
            Condition.LOG -> "Wait for log /$target/"
            Condition.UI -> "Wait for \"$target\" on screen"
        } + " (up to $timeoutSec s)"

        is Assert -> when (condition) {
            Condition.ACTIVITY -> "Check activity $target is shown"
            Condition.LOG -> "Check no log /$target/ since the start"
            Condition.UI -> "Check \"$target\" is on screen"
        }

        is RunMacro -> "Run macro \"$name\""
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
        is Wait -> if (timeoutSec == DEFAULT_WAIT_SECONDS) target else "$target @${timeoutSec}s"
        is Assert -> target
        is RunMacro -> name
    }

    fun withEditText(text: String): MacroStep? = type.create(text)

    /** Applies [change] to the free text of the step (command, package, name); taps, swipes and waits stay as they are. */
    fun mapText(change: (String) -> String): MacroStep = when (this) {
        is Command -> Command(change(command))
        is Adb -> Adb(change(args))
        is Local -> Local(change(command))
        is LaunchApp -> LaunchApp(change(packageName))
        is StopApp -> StopApp(change(packageName))
        is Screenshot -> Screenshot(change(name))
        is Wait -> copy(target = change(target))
        is Assert -> copy(target = change(target))
        is Delay, is Tap, is Swipe, is RunMacro -> this
    }

    /** The free text of the step, see [mapText]. */
    val texts: List<String> get() = buildList { mapText { it.also(::add) } }

    /** The adb shell command for this step on a screen of [screen] size, or null for steps that do not run in adb shell. */
    fun shellCommand(screen: ScreenSize?): String? = when (this) {
        is Command -> command
        is Delay, is Adb, is Local, is Screenshot, is Wait, is Assert, is RunMacro -> null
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
        const val DEFAULT_WAIT_SECONDS = 10
        private val TIMEOUT_SUFFIX = Regex("""^(.*?)(?:^|\s+)@(\d+)s$""")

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
                MacroStepType.WAIT_ACTIVITY -> wait(Condition.ACTIVITY, value)
                MacroStepType.WAIT_LOG -> wait(Condition.LOG, value)
                MacroStepType.WAIT_UI -> wait(Condition.UI, value)
                MacroStepType.ASSERT_ACTIVITY -> value.trim().takeIf { it.isNotEmpty() }?.let { Assert(Condition.ACTIVITY, it) }
                MacroStepType.ASSERT_LOG_ABSENT -> value.trim().takeIf { it.isNotEmpty() }?.let { Assert(Condition.LOG, it) }
                MacroStepType.ASSERT_UI -> value.trim().takeIf { it.isNotEmpty() }?.let { Assert(Condition.UI, it) }
                MacroStepType.RUN_MACRO -> value.trim().takeIf { it.isNotEmpty() }?.let(::RunMacro)
            }
        }

        private fun wait(condition: Condition, value: String): Wait? {
            val match = TIMEOUT_SUFFIX.find(value.trim())
            val target = (match?.groupValues?.get(1) ?: value).trim()
            val timeout = match?.groupValues?.get(2)?.toIntOrNull() ?: DEFAULT_WAIT_SECONDS
            return if (target.isEmpty() || timeout <= 0) null else Wait(condition, target, timeout)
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
    SCREENSHOT("screenshot:", "Screenshot", "File name prefix (optional), saved to the Desktop"),
    WAIT_ACTIVITY("waitActivity:", "Wait for activity", "Activity, e.g. .MainActivity; add @20s for a longer timeout"),
    WAIT_LOG("waitLog:", "Wait for log", "Logcat regex, e.g. Login (ok|done); add @20s for a longer timeout"),
    WAIT_UI("waitUi:", "Wait for UI", "Text, resource id or content description; add @20s for a longer timeout"),
    ASSERT_UI("assertUi:", "Check UI", "Text, resource id or content description that must be on screen"),
    ASSERT_ACTIVITY("assertActivity:", "Check activity", "Activity that must be shown, e.g. .MainActivity"),
    ASSERT_LOG_ABSENT("assertLogAbsent:", "Check no log", "Logcat regex that must not appear since the start, e.g. FATAL EXCEPTION"),
    RUN_MACRO("macro:", "Run macro", "Name of a saved macro to play here");

    /** Builds a step of this type from editor text, or null when the text is not valid for it. */
    fun create(text: String): MacroStep? {
        val trimmed = text.trim()
        val value = if (this == TAP || this == SWIPE) trimmed.replace(" ", "") else trimmed
        return MacroStep.decode(prefix + value)?.takeIf { it !is MacroStep.Delay || it.ms > 0 }
    }
}

/**
 * Placeholders in step text: `${package}` (the selected package), `${serial}` (each device)
 * and `${text:Label}` (asked once before the run).
 */
object MacroVariables {
    const val PACKAGE = "\${package}"
    const val SERIAL = "\${serial}"
    private val TEXT = Regex("""\$\{text:([^}]*)}""")

    fun textLabels(steps: List<MacroStep>): List<String> =
        steps.flatMap { step -> step.texts.flatMap { t -> TEXT.findAll(t).map { it.groupValues[1].trim() } } }.distinct()

    fun usesPackage(steps: List<MacroStep>) = steps.any { step -> step.texts.any { PACKAGE in it } }

    fun usesSerial(step: MacroStep) = step.texts.any { SERIAL in it }

    /** Fills in `${package}` and the `${text:...}` values; `${serial}` is left for [withSerial]. */
    fun resolve(step: MacroStep, packageName: String?, texts: Map<String, String>): MacroStep = step.mapText { text ->
        val withPackage = if (packageName == null) text else text.replace(PACKAGE, packageName)
        TEXT.replace(withPackage) { m -> texts[m.groupValues[1].trim()] ?: m.value }
    }

    fun withSerial(step: MacroStep, serial: String): MacroStep = step.mapText { it.replace(SERIAL, serial) }
}

/** Device side POSIX scripts for waits and checks, shared by playback and the CLI one-liner. */
object MacroChecks {
    private const val UI_DUMP = "/sdcard/adbugger_ui.xml"
    private const val START_FILE = "/data/local/tmp/adbugger_macro_start"

    /** Saves the device time when the run starts, so "Check no log" only looks at newer lines. */
    const val MARK_START = "date '+%m-%d %H:%M:%S.000' > $START_FILE"

    fun needsStartMark(steps: List<MacroStep>) =
        steps.any { it is MacroStep.Assert && it.condition == MacroStep.Condition.LOG }

    fun quote(text: String) = "'${text.replace("'", "'\\''")}'"

    /** Seconds the host waits for the script before giving up, a bit more than the device side timeout. */
    fun hostTimeoutSeconds(step: MacroStep): Long = when (step) {
        is MacroStep.Wait -> step.timeoutSec + 15L
        else -> 30L
    }

    fun script(step: MacroStep): String? = when (step) {
        is MacroStep.Wait -> when (step.condition) {
            MacroStep.Condition.LOG ->
                "timeout ${step.timeoutSec} logcat -T \"\$(date '+%m-%d %H:%M:%S.000')\" -m 1 -e ${quote(step.target)} || " +
                    "{ echo ${quote("No log line matched ${step.target} within ${step.timeoutSec} s")}; exit 1; }"

            else -> {
                val check = check(step.condition, step.target)
                val what = if (step.condition == MacroStep.Condition.UI) "\"${step.target}\" on screen" else "activity ${step.target}"
                "end=\$((\$(date +%s)+${step.timeoutSec})); until $check; do " +
                    "if [ \$(date +%s) -ge \$end ]; then echo ${quote("No $what within ${step.timeoutSec} s")}; exit 1; fi; " +
                    "sleep 0.5; done"
            }
        }

        is MacroStep.Assert -> when (step.condition) {
            MacroStep.Condition.LOG ->
                "if logcat -d -t \"\$(cat $START_FILE)\" | grep -m 1 -E -- ${quote(step.target)}; then " +
                    "echo ${quote("Found a log line matching ${step.target} since the macro started")}; exit 1; fi"

            MacroStep.Condition.ACTIVITY -> "${check(step.condition, step.target)} || " +
                "{ echo ${quote("Activity ${step.target} is not shown")}; exit 1; }"

            MacroStep.Condition.UI -> "${check(step.condition, step.target)} || " +
                "{ echo ${quote("\"${step.target}\" is not on screen")}; exit 1; }"
        }

        else -> null
    }

    private fun check(condition: MacroStep.Condition, target: String): String = when (condition) {
        MacroStep.Condition.ACTIVITY ->
            "dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | grep -qF -- ${quote(target)}"

        MacroStep.Condition.UI -> {
            val value = target.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
            val patterns = listOf("text=\"$value\"", "resource-id=\"$value\"", ":id/$value\"", "content-desc=\"$value\"")
            "{ uiautomator dump $UI_DUMP >/dev/null 2>&1 && grep -qF ${patterns.joinToString(" ") { "-e ${quote(it)}" }} $UI_DUMP; }"
        }

        MacroStep.Condition.LOG -> error("Log lines are matched by logcat, not polled")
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

data class Macro(val name: String, val steps: List<MacroStep>, val shortcut: Shortcut? = null) {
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
    fun oneLiner(
        steps: List<MacroStep>,
        serials: List<String> = emptyList(),
        packageName: String? = null,
        options: MacroPlayOptions = MacroPlayOptions(),
    ): String {
        val hasDeviceSteps = steps.any { it.runsOnDevice }
        // Values that are not known up front are read from the user when the one-liner starts
        val prompts = mutableListOf<String>()
        val pkg = packageName ?: if (MacroVariables.usesPackage(steps)) {
            prompts += "printf 'Package: '; read -r P"
            "\u0001P"
        } else null
        val texts = MacroVariables.textLabels(steps).withIndex().associate { (i, label) ->
            prompts += "printf '%s: ' ${MacroChecks.quote(label)}; read -r T${i + 1}"
            label to "\u0001T${i + 1}"
        }
        // Variables read at the start are marked with \u0001 and become $NAME once quoting is done
        val parts = steps.map { MacroVariables.resolve(it, pkg, texts) }.mapNotNull { step ->
            when (step) {
                is MacroStep.Delay -> options.delayMs(step.ms).takeIf { it > 0 }?.let { "sleep ${formatSeconds(it)}" }
                is MacroStep.Local ->
                    if (MacroVariables.usesSerial(step)) onDevices(serials) { MacroVariables.withSerial(step, it).texts[0] }
                    else step.command

                is MacroStep.Command, is MacroStep.LaunchApp, is MacroStep.StopApp -> onDevices(serials) {
                    "adb -s $it shell ${MacroVariables.withSerial(step, it).shellCommand(null)}"
                }

                is MacroStep.Tap -> shellOn(serials, "'$READ_SIZE; input tap ${px(1, step.x)} ${px(2, step.y)}'")
                is MacroStep.Swipe -> shellOn(
                    serials,
                    "'$READ_SIZE; input swipe ${px(1, step.x1)} ${px(2, step.y1)} " +
                        "${px(1, step.x2)} ${px(2, step.y2)} ${step.ms}'"
                )

                is MacroStep.Adb -> onDevices(serials) { "adb -s $it ${step.args.replace(MacroVariables.SERIAL, it)}" }
                is MacroStep.Wait, is MacroStep.Assert -> onDevices(serials) { serial ->
                    // The script is single quoted for the host, so shell variables are spliced in outside the quotes
                    val withSerial = MacroVariables.withSerial(step, if (serial.startsWith("\$")) "\u0001s" else serial)
                    val quoted = MacroChecks.quote(MacroChecks.script(withSerial)!!)
                    "adb -s $serial shell " + quoted.replace(Regex("\u0001(\\w+)")) { "'\"\$${it.groupValues[1]}\"'" }
                }
                // Expanded by MacroComposition before building the one-liner
                is MacroStep.RunMacro -> null
                is MacroStep.Screenshot -> onDevices(serials) { serial ->
                    val prefix = step.name.replace(MacroVariables.SERIAL, "").ifBlank { "macro" }
                        .replace(Regex("[^A-Za-z0-9._\\-\$\u0001]"), "_")
                    "adb -s $serial exec-out screencap -p > ~/Desktop/${prefix}_${serial}_\$(date +%s).png"
                }
            }
        }
        val prefix = (if (serials.isEmpty() && hasDeviceSteps) listOf(ALL_DEVICES) else emptyList()) +
            if (MacroChecks.needsStartMark(steps)) listOf(onDevices(serials) { "adb -s $it shell ${MacroChecks.quote(MacroChecks.MARK_START)}" })
            else emptyList()
        val body = when {
            parts.isEmpty() || options.repeat == 1 -> parts
            options.loop -> listOf("while :; do " + parts.joinToString("; ") + "; done")
            else -> listOf("for i in \$(seq ${options.repeat}); do " + parts.joinToString("; ") + "; done")
        }
        return (prompts + prefix + body).joinToString("; ").replace("\u0001", "\$")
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

/** Inlines [MacroStep.RunMacro] steps with the steps of the saved macros they name. */
object MacroComposition {
    /** [steps] with nested macros inlined; [origins] holds the top-level step index of each expanded step. */
    data class Expanded(val steps: List<MacroStep>, val origins: List<Int>)

    class Error(message: String) : Exception(message)

    /** Expands [steps] using [lookup] to find saved macros; fails on a missing macro or a cycle. */
    fun expand(steps: List<MacroStep>, lookup: (String) -> List<MacroStep>?): Result<Expanded> = runCatching {
        val expanded = mutableListOf<MacroStep>()
        val origins = mutableListOf<Int>()
        fun inline(nested: List<MacroStep>, path: List<String>, origin: Int?) {
            nested.forEachIndexed { index, step ->
                if (step is MacroStep.RunMacro) {
                    if (step.name in path) throw Error("Macro cycle: ${(path + step.name).joinToString(" > ")}")
                    val inner = lookup(step.name) ?: throw Error("Macro \"${step.name}\" not found")
                    inline(inner, path + step.name, origin ?: index)
                } else {
                    expanded += step
                    origins += origin ?: index
                }
            }
        }
        inline(steps, emptyList(), null)
        Expanded(expanded, origins)
    }
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

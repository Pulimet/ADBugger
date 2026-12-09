package model

import model.ios.IosMacroCli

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

    /** Opens a URL or deep link on each target, on Android and on iOS. */
    data class OpenUrl(val url: String) : MacroStep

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
            is OpenUrl -> MacroStepType.OPEN_URL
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
        is OpenUrl -> "Open $url"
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
        is OpenUrl -> url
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
        is OpenUrl -> OpenUrl(change(url))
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
        is OpenUrl -> "am start -a android.intent.action.VIEW -d ${utils.ShellQuote.single(url)}"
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
                MacroStepType.OPEN_URL -> value.trim().takeIf { it.isNotEmpty() }?.let(::OpenUrl)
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
    OPEN_URL("openUrl:", "Open URL", "URL or deep link, e.g. https://example.com"),
    LAUNCH_APP("launchApp:", "Launch app", "Package or bundle id, e.g. com.example.app"),
    STOP_APP("stopApp:", "Stop app", "Package or bundle id, e.g. com.example.app"),
    SCREENSHOT("screenshot:", "Screenshot", "File name prefix (optional), saved to the Desktop"),
    WAIT_ACTIVITY("waitActivity:", "Wait for activity", "Activity, e.g. .MainActivity; add @20s for a longer timeout"),
    WAIT_LOG("waitLog:", "Wait for log", "Logcat regex, e.g. Login (ok|done); add @20s for a longer timeout"),
    WAIT_UI("waitUi:", "Wait for UI", "Text, resource id or content description; add @20s for a longer timeout"),
    ASSERT_UI("assertUi:", "Check UI", "Text, resource id or content description that must be on screen"),
    ASSERT_ACTIVITY("assertActivity:", "Check activity", "Activity that must be shown, e.g. .MainActivity"),
    ASSERT_LOG_ABSENT("assertLogAbsent:", "Check no log", "Logcat regex that must not appear since the start, e.g. FATAL EXCEPTION"),
    RUN_MACRO("macro:", "Run macro", "Name of a saved macro to play here");

    /** The steps that make sense on [platform]: iOS has no adb, activities or Android shell. */
    fun supportedOn(platform: Platform) = platform == Platform.ANDROID || this !in ANDROID_ONLY

    /** The title shown on [platform]; the shell step runs through simctl spawn on iOS. */
    fun titleOn(platform: Platform) = if (platform == Platform.IOS && this == SHELL) "Simulator shell" else title

    fun hintOn(platform: Platform) =
        if (platform == Platform.IOS && this == SHELL) "Command run inside the simulator, e.g. ls /" else hint

    /** Builds a step of this type from editor text, or null when the text is not valid for it. */
    fun create(text: String): MacroStep? {
        val trimmed = text.trim()
        val value = if (this == TAP || this == SWIPE) trimmed.replace(" ", "") else trimmed
        return MacroStep.decode(prefix + value)?.takeIf { it !is MacroStep.Delay || it.ms > 0 }
    }
}

private val ANDROID_ONLY = setOf(
    MacroStepType.ADB, MacroStepType.WAIT_ACTIVITY, MacroStepType.ASSERT_ACTIVITY,
)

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

data class Macro(
    val name: String,
    val steps: List<MacroStep>,
    val shortcut: Shortcut? = null,
    val platform: Platform = Platform.ANDROID,
) {
    /** An iOS macro starts with a platform line; older saved macros have none and stay Android. */
    fun encodeSteps(): String =
        (listOfNotNull(platformLine(platform)) + steps.map { it.encode() }).joinToString("\n")

    fun toCliCommand(serials: List<String> = emptyList()): String =
        if (platform == Platform.IOS) IosMacroCli.oneLiner(steps, serials) else MacroCli.oneLiner(steps, serials)

    companion object {
        const val PLATFORM_PREFIX = "@platform "

        fun platformLine(platform: Platform): String? = if (platform == Platform.ANDROID) null else "$PLATFORM_PREFIX${platform.name}"

        fun parsePlatform(line: String): Platform? =
            if (line.startsWith(PLATFORM_PREFIX)) Platform.fromName(line.removePrefix(PLATFORM_PREFIX).trim()) else null

        fun decodeSteps(name: String, raw: String): Macro {
            val lines = raw.lines()
            val platform = lines.firstNotNullOfOrNull(::parsePlatform) ?: Platform.ANDROID
            return Macro(name, lines.mapNotNull { MacroStep.decode(it) }, platform = platform)
        }
    }
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

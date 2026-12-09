package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import model.MacroPlayOptions
import model.MacroStep
import model.MacroVariables
import terminal.ios.IdeviceCommands
import utils.ShellQuote

/** How an iOS macro step reaches a target. */
enum class IosStepRoute {
    /** Runs on simulators and real devices. */
    BOTH,

    /** Needs AXe or simctl spawn, so it runs on simulators only. */
    SIMULATOR,

    /** Has no iOS counterpart, for example adb steps. */
    UNSUPPORTED,
}

object IosMacroRouting {
    const val DEVICE_SKIP_MESSAGE = "skipped: requires simulator or WebDriverAgent"
    const val UNSUPPORTED_MESSAGE = "not available on iOS"

    fun route(step: MacroStep): IosStepRoute = when (step) {
        is MacroStep.Delay, is MacroStep.OpenUrl, is MacroStep.LaunchApp, is MacroStep.StopApp,
        is MacroStep.Screenshot, is MacroStep.RunMacro -> IosStepRoute.BOTH

        is MacroStep.Local -> if (step.command.contains("axe ")) IosStepRoute.SIMULATOR else IosStepRoute.BOTH
        is MacroStep.Tap, is MacroStep.Swipe, is MacroStep.Command -> IosStepRoute.SIMULATOR
        is MacroStep.Adb -> IosStepRoute.UNSUPPORTED
        is MacroStep.Wait -> if (step.condition == MacroStep.Condition.ACTIVITY) IosStepRoute.UNSUPPORTED else IosStepRoute.SIMULATOR
        is MacroStep.Assert -> if (step.condition == MacroStep.Condition.ACTIVITY) IosStepRoute.UNSUPPORTED else IosStepRoute.SIMULATOR
    }
}

/** Searches the JSON of `axe describe-ui` for the text, label or identifier a UI step names. */
object IosUiTree {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val KEYS = setOf("AXLabel", "AXUniqueId", "AXValue", "label", "identifier", "value", "title")

    fun contains(lines: List<String>, target: String): Boolean {
        val wanted = target.trim()
        if (wanted.isEmpty()) return false
        val root = runCatching { json.parseToJsonElement(lines.joinToString("\n")) }.getOrNull() ?: return false
        return matches(root, wanted)
    }

    private fun matches(element: JsonElement, wanted: String): Boolean = when (element) {
        is JsonObject -> element.any { (key, value) ->
            if (key in KEYS && value is JsonPrimitive) value.contentOrNull?.contains(wanted, ignoreCase = true) == true
            else matches(value, wanted)
        }

        is JsonArray -> element.any { matches(it, wanted) }
        else -> false
    }
}

/** The POSIX one-liner of an iOS macro: simulators through `xcrun simctl` and `axe`, the same steps the app plays. */
object IosMacroCli {
    private const val BOOTED = "U=\$(xcrun simctl list devices booted | grep -Eo '[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}')"

    // Prints the point size of the simulator screen, which is what AXe taps use
    private const val POINTS = "P(){ awk -v w=\"\$(xcrun simctl getenv \"\$1\" SIMULATOR_MAINSCREEN_WIDTH)\" " +
        "-v h=\"\$(xcrun simctl getenv \"\$1\" SIMULATOR_MAINSCREEN_HEIGHT)\" " +
        "-v s=\"\$(xcrun simctl getenv \"\$1\" SIMULATOR_MAINSCREEN_SCALE)\" 'BEGIN{print int(w/s), int(h/s)}'; }"

    fun oneLiner(steps: List<MacroStep>, udids: List<String> = emptyList(), options: MacroPlayOptions = MacroPlayOptions()): String {
        val safe = udids.filter { ShellQuote.isSafeSerial(it) }
        val list = if (safe.isEmpty()) BOOTED else "U=\"${safe.joinToString(" ")}\""
        val parts = steps.mapNotNull { step -> part(step, options) }
        val prefix = listOf(IdeviceCommands.PATH_EXPORT.removeSuffix(" "), list) +
            if (steps.any { it is MacroStep.Tap || it is MacroStep.Swipe }) listOf(POINTS) else emptyList()
        val body = when {
            parts.isEmpty() || options.repeat == 1 -> parts
            options.loop -> listOf("while :; do " + parts.joinToString("; ") + "; done")
            else -> listOf("for i in \$(seq ${options.repeat}); do " + parts.joinToString("; ") + "; done")
        }
        return (prefix + body).joinToString("; ")
    }

    private fun each(body: String) = "for u in \$U; do ( $body ) & done; wait"

    private fun q(text: String) = ShellQuote.single(text)

    private fun px(arg: Int, fraction: Int) = "\$((\$$arg*$fraction/${MacroStep.SCALE}))"

    private fun part(step: MacroStep, options: MacroPlayOptions): String? = when (step) {
        is MacroStep.Delay -> options.delayMs(step.ms).takeIf { it > 0 }?.let { "sleep ${seconds(it)}" }
        is MacroStep.Local ->
            if (MacroVariables.usesSerial(step)) each(MacroVariables.withSerial(step, "\$u").texts[0]) else step.command

        is MacroStep.Command -> each("xcrun simctl spawn \"\$u\" /bin/sh -c ${q(step.command)}")
        is MacroStep.Tap -> each("set -- \$(P \"\$u\"); axe tap -x ${px(1, step.x)} -y ${px(2, step.y)} --udid \"\$u\"")
        is MacroStep.Swipe -> each(
            "set -- \$(P \"\$u\"); axe swipe --start-x ${px(1, step.x1)} --start-y ${px(2, step.y1)} " +
                "--end-x ${px(1, step.x2)} --end-y ${px(2, step.y2)} --duration ${seconds(step.ms.toLong())} --udid \"\$u\""
        )

        is MacroStep.OpenUrl -> each("xcrun simctl openurl \"\$u\" ${q(step.url)}")
        is MacroStep.LaunchApp -> each("xcrun simctl launch \"\$u\" ${q(step.packageName)}")
        is MacroStep.StopApp -> each("xcrun simctl terminate \"\$u\" ${q(step.packageName)}")
        is MacroStep.Screenshot -> {
            val prefix = MacroStep.safeName(step.name.replace(MacroVariables.SERIAL, "").ifBlank { "macro" })
            each("xcrun simctl io \"\$u\" screenshot ~/Desktop/${prefix}_\${u}_\$(date +%s).png")
        }

        is MacroStep.Wait ->
            if (step.condition == MacroStep.Condition.UI) {
                each("i=0; until axe describe-ui --udid \"\$u\" | grep -qiF ${q(step.target)}; do i=\$((i+1)); [ \$i -ge ${step.timeoutSec} ] && exit 1; sleep 1; done")
            } else "echo ${q("Skipped: ${step.type.title} is not available in the iOS one-liner")}"

        is MacroStep.Assert ->
            if (step.condition == MacroStep.Condition.UI) each("axe describe-ui --udid \"\$u\" | grep -qiF ${q(step.target)}")
            else "echo ${q("Skipped: ${step.type.title} is not available in the iOS one-liner")}"

        is MacroStep.Adb -> "echo 'Skipped: adb steps are not available on iOS'"
        is MacroStep.RunMacro -> null
    }

    private fun seconds(ms: Long) = if (ms % 1000 == 0L) "${ms / 1000}" else "%d.%03d".format(java.util.Locale.ROOT, ms / 1000, ms % 1000).trimEnd('0')
}

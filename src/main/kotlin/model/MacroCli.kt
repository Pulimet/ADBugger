package model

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

                is MacroStep.Command, is MacroStep.LaunchApp, is MacroStep.StopApp, is MacroStep.OpenUrl -> onDevices(serials) {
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

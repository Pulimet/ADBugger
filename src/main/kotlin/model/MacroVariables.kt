package model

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

    fun quote(text: String) = utils.ShellQuote.single(text)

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

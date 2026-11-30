package model

/** Finds app crashes and ANRs in logcat lines and cuts their stack traces out of the log. */
object CrashDetector {
    enum class Kind { CRASH, ANR }

    private const val MAX_TRACE_LINES = 200
    private val anrRegex = Regex("""ANR in (\S+)""")
    private val processRegex = Regex("""Process: ([^,\s]+)""")

    // threadtime and time: "11-30 08:40:01.120  1234  1250 E AndroidRuntime: msg", brief and tag: "E/AndroidRuntime(123): msg"
    private val threadtimeTag = Regex("""^\S+\s+\S+\s+\d+\s+\d+\s+[VDIWEFA]\s+(.+?)\s*:""")
    private val slashTag = Regex("""(?:^|\s)[VDIWEFA]/(.+?)\(""")

    fun detect(line: String): Kind? = when {
        line.contains("FATAL EXCEPTION") -> Kind.CRASH
        line.contains("ActivityManager") && anrRegex.containsMatchIn(line) -> Kind.ANR
        else -> null
    }

    /** The package named by an ANR line or by the `Process: pkg, PID: n` line after a crash header. */
    fun processOf(line: String): String? =
        (anrRegex.find(line) ?: processRegex.find(line))?.groupValues?.get(1)

    fun tag(line: String): String? =
        (threadtimeTag.find(line) ?: slashTag.find(line))?.groupValues?.get(1)

    /** The line at [index] and the lines after it that come from the same log tag, which is how a trace is printed. */
    fun stackTrace(lines: List<String>, index: Int): List<String> {
        if (index !in lines.indices) return emptyList()
        val tag = tag(lines[index]) ?: return listOf(lines[index])
        return lines.drop(index).takeWhile { tag(it) == tag }.take(MAX_TRACE_LINES)
    }

    /** What clicking [line] copies: the whole stack trace for a crash or ANR line, otherwise the line itself. */
    fun copyText(lines: List<String>, line: String): String {
        if (detect(line) == null) return line
        return stackTrace(lines, lines.indexOf(line)).ifEmpty { listOf(line) }.joinToString("\n")
    }
}

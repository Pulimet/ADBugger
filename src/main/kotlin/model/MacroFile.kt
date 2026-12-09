package model

object MacroFile {
    private const val HEADER = "# ADBugger macros v2"
    private const val NAME_PREFIX = "@macro "

    fun encode(macros: List<Macro>): String =
        (listOf(HEADER) + macros.flatMap { listOf(NAME_PREFIX + it.name) + listOfNotNull(Macro.platformLine(it.platform)) + it.steps.map(MacroStep::encode) })
            .joinToString("\n") + "\n"

    fun decode(text: String): List<Macro> {
        val result = mutableListOf<Macro>()
        var name: String? = null
        var steps = mutableListOf<MacroStep>()
        var platform = Platform.ANDROID
        fun flush() {
            name?.let { result.add(Macro(it, steps, platform = platform)) }
            steps = mutableListOf()
            platform = Platform.ANDROID
        }
        text.lines().forEach { line ->
            if (line.startsWith(NAME_PREFIX)) {
                flush()
                name = line.removePrefix(NAME_PREFIX).trim().takeIf { it.isNotEmpty() }
            } else if (line.startsWith(Macro.PLATFORM_PREFIX)) {
                platform = Macro.parsePlatform(line) ?: Platform.ANDROID
            } else {
                MacroStep.decode(line)?.let { steps.add(it) }
            }
        }
        flush()
        return result.filter { it.steps.isNotEmpty() }
    }
}

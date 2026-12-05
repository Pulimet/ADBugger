package terminal.process

/**
 * Splits a simple adb command line into arguments the way a POSIX shell would, so it can run without a shell.
 * Anything a shell would interpret (pipes, redirects, variables, globs, substitution) returns null.
 */
object ShellWords {
    private const val META = "|&;<>()$`*?~#!{}[]\n\r"

    fun adbArgv(command: String): List<String>? {
        val words = split(command) ?: return null
        val program = words.firstOrNull() ?: return null
        val name = program.substringAfterLast('/')
        return if (name == "adb") words else null
    }

    fun split(command: String): List<String>? {
        val words = mutableListOf<String>()
        val current = StringBuilder()
        var inWord = false
        var i = 0
        while (i < command.length) {
            val c = command[i]
            when {
                c == '\'' -> {
                    val end = command.indexOf('\'', i + 1)
                    if (end < 0) return null
                    current.append(command, i + 1, end)
                    inWord = true
                    i = end
                }
                c == '"' -> {
                    i++
                    while (i < command.length && command[i] != '"') {
                        val d = command[i]
                        if (d == '$' || d == '`') return null
                        if (d == '\\') {
                            val next = command.getOrNull(i + 1) ?: return null
                            if (next in "\\\"") { current.append(next); i += 2; continue }
                        }
                        current.append(d)
                        i++
                    }
                    if (i >= command.length) return null
                    inWord = true
                }
                c == '\\' -> {
                    current.append(command.getOrNull(i + 1) ?: return null)
                    inWord = true
                    i++
                }
                c == ' ' || c == '\t' -> {
                    if (inWord) words += current.toString()
                    current.clear()
                    inWord = false
                }
                c in META -> return null
                else -> { current.append(c); inWord = true }
            }
            i++
        }
        if (inWord) words += current.toString()
        return words
    }
}

package model

data class SettingsEntry(val key: String, val value: String) {
    companion object {
        private val keyRegex = Regex("^[A-Za-z0-9_.:/\\-]+$")

        /** Parses `settings list` output. Lines that are not key=value continue the previous value. */
        fun parseList(lines: List<String>): List<SettingsEntry> {
            val result = mutableListOf<SettingsEntry>()
            lines.forEach { raw ->
                val line = raw.trimEnd('\r')
                val index = line.indexOf('=')
                val key = if (index > 0) line.substring(0, index) else ""
                if (keyRegex.matches(key)) {
                    result += SettingsEntry(key, line.substring(index + 1))
                } else if (result.isNotEmpty() && line.isNotBlank()) {
                    val last = result.removeLast()
                    result += last.copy(value = last.value + "\n" + line)
                }
            }
            return result.sortedBy { it.key.lowercase() }
        }
    }
}

package model

/** One value of a SharedPreferences XML file. */
data class PrefEntry(val key: String, val type: String, val value: String)

/** What the App data tab shows for one package on one device. */
data class AppDataState(
    val serial: String = "",
    val packageName: String = "",
    val prefsFiles: List<String> = emptyList(),
    val databases: List<String> = emptyList(),
    val openFile: String = "",
    val prefs: List<PrefEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

object AppData {
    private val entry = Regex(
        """<(string|int|long|float|boolean|set)\s+name="([^"]*)"\s*(?:value="([^"]*)"\s*)?(?:/>|>(.*?)</\1>)""",
        RegexOption.DOT_MATCHES_ALL
    )
    private val setItem = Regex("""<string>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)

    fun dir(packageName: String, folder: String) = "/data/data/$packageName/$folder"

    /** Parses SharedPreferences XML; sets are shown as a comma separated list. */
    fun parsePrefs(xml: String): List<PrefEntry> = entry.findAll(xml).map { m ->
        val type = m.groupValues[1]
        val value = when {
            type == "set" -> setItem.findAll(m.groupValues[4]).joinToString(", ") { unescape(it.groupValues[1]) }
            type == "string" && m.groups[3] == null -> unescape(m.groupValues[4].trim())
            else -> unescape(m.groupValues[3])
        }
        PrefEntry(unescape(m.groupValues[2]), type, value)
    }.toList()

    /** Names of regular files in `ls -la` output; folders are skipped. */
    fun fileNames(lsOutput: List<String>, suffix: String? = null): List<String> =
        FileEntry.parse(lsOutput).filter { !it.isDirectory && (suffix == null || it.name.endsWith(suffix)) }.map { it.name }

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")
}

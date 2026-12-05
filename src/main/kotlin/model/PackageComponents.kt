package model

enum class ComponentKind(val label: String, val startVerb: String?) {
    ACTIVITY("Activities", "am start -n"),
    SERVICE("Services", "am startservice -n"),
    RECEIVER("Receivers", "am broadcast -n"),
    PROVIDER("Providers", null),
}

data class PackageComponent(val kind: ComponentKind, val packageName: String, val className: String) {
    /** Flattened `pkg/Class` form accepted by pm and am. */
    val flat get() = "$packageName/$className"
}

object PackageComponents {
    private val header = Regex("^\\s*(Activity|Receiver|Service|Provider)s? Resolver Table:|^\\s*Registered ContentProviders:|^\\s*ContentProvider Authorities:")

    /** Reads `dumpsys package <pkg>` and collects the package's own components, tolerant of vendor layout changes. */
    fun parse(lines: List<String>, packageName: String): List<PackageComponent> {
        val token = Regex("(?<![\\w.])" + Regex.escape(packageName) + "/([\\w.$]+)")
        var kind: ComponentKind? = null
        val found = linkedSetOf<PackageComponent>()
        for (line in lines) {
            header.find(line)?.let {
                kind = when {
                    it.groupValues[1] == "Activity" -> ComponentKind.ACTIVITY
                    it.groupValues[1] == "Receiver" -> ComponentKind.RECEIVER
                    it.groupValues[1] == "Service" -> ComponentKind.SERVICE
                    else -> ComponentKind.PROVIDER
                }
            }
            if (line.isNotEmpty() && !line[0].isWhitespace() && header.find(line) == null) kind = null
            val k = kind ?: continue
            token.findAll(line).forEach { m ->
                val raw = m.groupValues[1]
                val cls = if (raw.startsWith(".")) packageName + raw else raw
                found += PackageComponent(k, packageName, cls)
            }
        }
        return found.sortedWith(compareBy({ it.kind }, { it.className }))
    }
}

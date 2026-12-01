package model

import java.net.URLDecoder
import java.net.URLEncoder

enum class IntentMode(val label: String, val command: String) {
    START("Activity", "am start"),
    BROADCAST("Broadcast", "am broadcast"),
    SERVICE("Service", "am startservice"),
}

/** An editable `am start` / `am broadcast` / `am startservice` intent. */
data class IntentSpec(
    val mode: IntentMode = IntentMode.START,
    val action: String = "",
    val data: String = "",
    val mimeType: String = "",
    val categories: String = "",
    val component: String = "",
    val flags: String = "",
    val extras: List<Extras> = emptyList(),
) {
    /** Returns a message describing the first problem, or null when the intent can be sent. */
    fun validate(): String? {
        if (action.isBlank() && data.isBlank() && component.isBlank()) return "Enter an action, data or component"
        if (component.isNotBlank() && !component.trim().matches(COMPONENT)) return "Component must look like com.pkg/.Activity"
        parseFlags().second?.let { return it }
        if (extras.any { it.key.isBlank() || it.key.any(Char::isWhitespace) }) return "Extra keys cannot be empty or contain spaces"
        return null
    }

    /** The full shell command. Call [validate] first. */
    fun command(): String {
        val parts = mutableListOf(mode.command)
        action.trim().takeIf { it.isNotEmpty() }?.let { parts += "-a ${quote(it)}" }
        data.trim().takeIf { it.isNotEmpty() }?.let { parts += "-d ${quote(it)}" }
        mimeType.trim().takeIf { it.isNotEmpty() }?.let { parts += "-t ${quote(it)}" }
        splitList(categories).forEach { parts += "-c ${quote(it)}" }
        component.trim().takeIf { it.isNotEmpty() }?.let { parts += "-n ${quote(it)}" }
        parseFlags().first.takeIf { it != 0 }?.let { parts += "-f 0x${Integer.toHexString(it)}" }
        extras.forEach { parts += extraArgument(it.copy(value = quote(it.value))) }
        return parts.joinToString(" ")
    }

    // Pair of (OR of all flags, error)
    private fun parseFlags(): Pair<Int, String?> {
        var result = 0
        for (token in splitList(flags)) {
            val value = FLAGS[token.uppercase().removePrefix("FLAG_ACTIVITY_")]
                ?: token.removePrefix("0x").removePrefix("0X").toIntOrNull(if (token.startsWith("0x", true)) 16 else 10)
                ?: return 0 to "Unknown flag \"$token\""
            result = result or value
        }
        return result to null
    }

    fun encode(): String = listOf(
        mode.name, action, data, mimeType, categories, component, flags,
        extras.joinToString("&") { e -> listOf(e.key, e.value, e.type.name).joinToString(",") { enc(it) } },
    ).joinToString("|") { enc(it) }

    companion object {
        private val COMPONENT = Regex("[\\w.$]+/[\\w.$]+")

        val FLAGS = mapOf(
            "NEW_TASK" to 0x10000000,
            "CLEAR_TOP" to 0x04000000,
            "SINGLE_TOP" to 0x20000000,
            "CLEAR_TASK" to 0x00008000,
            "NO_ANIMATION" to 0x00010000,
            "NO_HISTORY" to 0x40000000,
            "MULTIPLE_TASK" to 0x08000000,
        )

        fun decode(text: String): IntentSpec {
            val f = text.split("|")
            fun at(i: Int) = dec(f.getOrElse(i) { "" })
            val extras = at(7).split("&").filter { it.isNotEmpty() }.mapNotNull {
                val p = it.split(",").map(::dec)
                if (p.size == 3) runCatching { Extras(p[0], p[1], ExtraType.fromName(p[2])) }.getOrNull() else null
            }
            return IntentSpec(
                mode = runCatching { IntentMode.valueOf(at(0)) }.getOrDefault(IntentMode.START),
                action = at(1), data = at(2), mimeType = at(3), categories = at(4),
                component = at(5), flags = at(6), extras = extras,
            )
        }

        private fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8)
        private fun dec(s: String) = URLDecoder.decode(s, Charsets.UTF_8)
        private fun splitList(s: String) = s.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }

        private fun quote(value: String): String =
            if (value.isNotEmpty() && value.none { it.isWhitespace() || it in "\"'&;|<>()$`\\*?" }) value
            else "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("`", "\\`") + "\""

        private fun extraArgument(e: Extras) = when (e.type) {
            ExtraType.STRING -> "--es"
            ExtraType.INT -> "--ei"
            ExtraType.LONG -> "--el"
            ExtraType.FLOAT -> "--ef"
            ExtraType.BOOLEAN -> "--ez"
            ExtraType.URI -> "--eu"
        }.let { "$it ${e.key} ${e.value}" }
    }
}

data class SavedIntent(val title: String, val spec: IntentSpec) {
    fun matches(query: String): Boolean =
        query.isBlank() || title.contains(query.trim(), true) || spec.action.contains(query.trim(), true) ||
            spec.data.contains(query.trim(), true) || spec.component.contains(query.trim(), true)
}

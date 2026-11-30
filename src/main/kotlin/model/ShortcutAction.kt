package model

/** What a global [Shortcut] does when it fires. */
sealed interface ShortcutAction {
    data class CustomButton(val name: String) : ShortcutAction
    data class Macro(val name: String) : ShortcutAction
    data class BuiltIn(val id: String) : ShortcutAction

    fun encode(): String = when (this) {
        is CustomButton -> "button:$name"
        is Macro -> "macro:$name"
        is BuiltIn -> "builtin:$id"
    }

    /** Human readable owner, used in clash messages. */
    fun label(): String = when (this) {
        is CustomButton -> "button '$name'"
        is Macro -> "macro '$name'"
        is BuiltIn -> "action '$id'"
    }

    companion object {
        fun decode(raw: String): ShortcutAction? {
            val value = raw.substringAfter(':', "")
            if (value.isEmpty()) return null
            return when (raw.substringBefore(':')) {
                "button" -> CustomButton(value)
                "macro" -> Macro(value)
                "builtin" -> BuiltIn(value)
                else -> null
            }
        }
    }
}

/** Text format of the shortcuts export: one `action<TAB>shortcut` line per shortcut, `#` starts a comment. */
object ShortcutFile {
    fun encode(shortcuts: Map<Shortcut, ShortcutAction>): String =
        "# ADBugger shortcuts\n" + shortcuts.entries.sortedBy { it.value.encode() }
            .joinToString("") { "${it.value.encode()}\t${it.key}\n" }

    /** Returns the valid entries and the number of lines that could not be read. */
    fun decode(text: String): Pair<List<Pair<ShortcutAction, Shortcut>>, Int> {
        val entries = mutableListOf<Pair<ShortcutAction, Shortcut>>()
        var invalid = 0
        text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
            val action = ShortcutAction.decode(line.substringBefore('\t'))
            val shortcut = Shortcut.parse(line.substringAfter('\t', ""))
            if (action != null && shortcut != null) entries += action to shortcut else invalid++
        }
        return entries to invalid
    }
}

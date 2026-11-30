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

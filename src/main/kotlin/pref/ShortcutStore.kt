package pref

import model.CustomButton
import model.Shortcut
import model.ShortcutAction
import java.util.prefs.Preferences

/** Single owner of every global shortcut. Keys are shortcuts, values are encoded [ShortcutAction]s. */
class ShortcutStore(
    private val node: Preferences = Pref.prefs.node("shortcuts"),
    private val legacyMacroNode: Preferences = Pref.prefs.node("macroShortcuts"),
) {

    fun loadAll(): Map<Shortcut, ShortcutAction> =
        node.keys().mapNotNull { key ->
            val shortcut = Shortcut.parse(key) ?: return@mapNotNull null
            val action = ShortcutAction.decode(node.get(key, "")) ?: return@mapNotNull null
            shortcut to action
        }.toMap()

    /** Gives [action] the [shortcut], or removes its shortcut when null. An action has at most one shortcut. */
    fun set(action: ShortcutAction, shortcut: Shortcut?) {
        clear(action)
        if (shortcut != null) node.put(shortcut.toString(), action.encode())
    }

    fun clear(action: ShortcutAction) {
        val encoded = action.encode()
        node.keys().filter { node.get(it, "") == encoded }.forEach(node::remove)
    }

    fun clearAll() = node.keys().forEach(node::remove)

    fun rename(from: ShortcutAction, to: ShortcutAction) {
        val shortcut = loadAll().entries.firstOrNull { it.value == from }?.key ?: return
        set(to, shortcut)
    }

    /** One time import of shortcuts that used to live inside custom buttons and in the macroShortcuts node. */
    fun migrateLegacy(buttons: List<CustomButton>): Boolean {
        if (node.getBoolean(MIGRATED_KEY, false)) return false
        val existing = loadAll().keys.toMutableSet()
        fun import(action: ShortcutAction, shortcut: Shortcut?) {
            if (shortcut != null && existing.add(shortcut)) node.put(shortcut.toString(), action.encode())
        }
        buttons.forEach { import(ShortcutAction.CustomButton(it.name), it.shortcut) }
        legacyMacroNode.keys().forEach { name ->
            import(ShortcutAction.Macro(name), Shortcut.parse(legacyMacroNode.get(name, "")))
            legacyMacroNode.remove(name)
        }
        node.putBoolean(MIGRATED_KEY, true)
        return true
    }

    private companion object {
        // Not a valid shortcut text, so loadAll ignores it
        const val MIGRATED_KEY = "_migrated"
    }
}

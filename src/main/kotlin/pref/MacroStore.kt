package pref

import model.Macro
import model.Shortcut
import java.util.prefs.Preferences

class MacroStore(
    private val node: Preferences = Pref.prefs.node("macros"),
    private val shortcutNode: Preferences = Pref.prefs.node("macroShortcuts"),
) {

    // Preferences values are limited to Preferences.MAX_VALUE_LENGTH characters. The shortcut is kept as is
    fun save(macro: Macro): Boolean {
        val encoded = macro.encodeSteps()
        if (macro.name.length > Preferences.MAX_KEY_LENGTH || encoded.length > Preferences.MAX_VALUE_LENGTH) {
            return false
        }
        node.put(macro.name, encoded)
        return true
    }

    fun setShortcut(name: String, shortcut: Shortcut?) {
        if (shortcut == null) shortcutNode.remove(name) else shortcutNode.put(name, shortcut.toString())
    }

    fun delete(name: String) {
        node.remove(name)
        shortcutNode.remove(name)
    }

    fun loadAll(): List<Macro> =
        node.keys().sorted().map {
            Macro.decodeSteps(it, node.get(it, "")).copy(shortcut = Shortcut.parse(shortcutNode.get(it, "")))
        }
}

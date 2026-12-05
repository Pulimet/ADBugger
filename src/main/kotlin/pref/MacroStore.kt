package pref

import model.Macro
import java.util.prefs.Preferences

class MacroStore(private val node: Preferences = Pref.prefs.node("macros")) {

    fun save(macro: Macro): Boolean {
        val encoded = macro.encodeSteps()
        if (macro.name.length > Preferences.MAX_KEY_LENGTH || encoded.length > node.maxValueLength()) {
            return false
        }
        node.put(macro.name, encoded)
        return true
    }

    fun delete(name: String) {
        node.remove(name)
    }

    fun loadAll(): List<Macro> =
        node.keys().sorted().map { Macro.decodeSteps(it, node.get(it, "")) }
}

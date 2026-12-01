package pref

import model.IntentSpec
import model.SavedIntent
import java.util.prefs.Preferences

// The title is the key, so titles are unique
class IntentStore(private val node: Preferences = Pref.prefs.node("intents")) {

    fun save(intent: SavedIntent): Boolean {
        val encoded = intent.spec.encode()
        if (intent.title.length > Preferences.MAX_KEY_LENGTH || encoded.length > Preferences.MAX_VALUE_LENGTH) return false
        node.put(intent.title, encoded)
        return true
    }

    fun delete(title: String) {
        node.remove(title)
    }

    fun loadAll(): List<SavedIntent> =
        node.keys().sortedBy { it.lowercase() }.map { SavedIntent(it, IntentSpec.decode(node.get(it, ""))) }
}

package pref

import model.ClipboardEntry
import java.util.prefs.Preferences

class ClipboardStore(private val node: Preferences = Pref.prefs.node("sharedClipboard")) {

    fun save(entry: ClipboardEntry): Boolean {
        if (entry.label.length > Preferences.MAX_KEY_LENGTH || entry.text.length > Preferences.MAX_VALUE_LENGTH) {
            return false
        }
        node.put(entry.label, entry.text)
        return true
    }

    fun delete(label: String) {
        node.remove(label)
    }

    fun loadAll(): List<ClipboardEntry> =
        node.keys().sorted().map { ClipboardEntry(it, node.get(it, "")) }
}

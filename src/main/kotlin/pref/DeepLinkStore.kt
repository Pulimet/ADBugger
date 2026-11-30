package pref

import model.DeepLink
import java.util.prefs.Preferences

// The title is the key, so titles are unique
class DeepLinkStore(private val node: Preferences = Pref.prefs.node("deepLinks")) {

    fun save(link: DeepLink): Boolean {
        if (link.title.length > Preferences.MAX_KEY_LENGTH || link.url.length > Preferences.MAX_VALUE_LENGTH) {
            return false
        }
        node.put(link.title, link.url)
        return true
    }

    fun delete(title: String) {
        node.remove(title)
    }

    fun loadAll(): List<DeepLink> =
        node.keys().sortedBy { it.lowercase() }.map { DeepLink(it, node.get(it, "")) }
}

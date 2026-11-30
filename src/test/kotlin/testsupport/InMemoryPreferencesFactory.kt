package testsupport

import java.util.prefs.AbstractPreferences
import java.util.prefs.Preferences
import java.util.prefs.PreferencesFactory

class InMemoryPreferencesFactory : PreferencesFactory {
    private val root = Node(null, "")

    override fun systemRoot(): Preferences = root
    override fun userRoot(): Preferences = root

    private class Node(parent: AbstractPreferences?, name: String) : AbstractPreferences(parent, name) {
        private val values = mutableMapOf<String, String>()
        private val children = mutableMapOf<String, Node>()

        override fun putSpi(key: String, value: String) {
            values[key] = value
        }

        override fun getSpi(key: String): String? = values[key]
        override fun removeSpi(key: String) {
            values.remove(key)
        }

        override fun removeNodeSpi() {}
        override fun keysSpi(): Array<String> = values.keys.toTypedArray()
        override fun childrenNamesSpi(): Array<String> = children.keys.toTypedArray()
        override fun childSpi(name: String): AbstractPreferences = children.getOrPut(name) { Node(this, name) }
        override fun syncSpi() {}
        override fun flushSpi() {}
    }
}

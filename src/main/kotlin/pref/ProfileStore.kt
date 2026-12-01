package pref

import model.DeviceProfile
import java.util.prefs.Preferences

// The name is the key, so names are unique
class ProfileStore(private val node: Preferences = Pref.prefs.node("profiles")) {

    fun save(profile: DeviceProfile): Boolean {
        val encoded = profile.encode()
        if (profile.name.length > Preferences.MAX_KEY_LENGTH || encoded.length > Preferences.MAX_VALUE_LENGTH) return false
        node.put(profile.name, encoded)
        return true
    }

    fun delete(name: String) {
        node.remove(name)
    }

    fun loadAll(): List<DeviceProfile> =
        node.keys().sortedBy { it.lowercase() }.map { DeviceProfile.decode(it, node.get(it, "")) }
}

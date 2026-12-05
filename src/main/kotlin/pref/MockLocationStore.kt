package pref

import model.MockLocation
import java.util.prefs.Preferences

// The name is the key, the value is "lat,lon"
class MockLocationStore(private val node: Preferences = Pref.prefs.node("mockLocations")) {

    fun save(location: MockLocation): Boolean {
        if (location.name.isBlank() || location.name.length > Preferences.MAX_KEY_LENGTH) return false
        node.put(location.name, "${location.lat},${location.lon}")
        return true
    }

    fun delete(name: String) {
        node.remove(name)
    }

    fun loadAll(): List<MockLocation> = node.keys().sortedBy { it.lowercase() }.mapNotNull { name ->
        val parts = node.get(name, "").split(",")
        val lat = parts.getOrNull(0)?.toDoubleOrNull()
        val lon = parts.getOrNull(1)?.toDoubleOrNull()
        if (lat == null || lon == null) null else MockLocation(name, lat, lon)
    }
}

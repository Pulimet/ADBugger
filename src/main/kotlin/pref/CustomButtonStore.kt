package pref

import model.CustomButton
import java.util.prefs.Preferences

class CustomButtonStore(private val node: Preferences = Pref.prefs.node("customButtons")) {

    fun save(button: CustomButton): Boolean {
        val encoded = button.encode()
        if (button.name.length > Preferences.MAX_KEY_LENGTH || encoded.length > node.maxValueLength()) {
            return false
        }
        node.put(button.name, encoded)
        return true
    }

    fun delete(name: String) {
        node.remove(name)
    }

    fun loadAll(): List<CustomButton> =
        node.keys().sorted().mapNotNull { CustomButton.decode(it, node.get(it, "")) }

    // Samples are added once, so deleting them stays deleted
    fun seedSamples() {
        if (node.getBoolean(SEEDED_KEY, false)) return
        CustomButton.samples.forEach(::save)
        node.putBoolean(SEEDED_KEY, true)
    }

    fun seedIosSamples() {
        if (node.getBoolean(SEEDED_IOS_KEY, false)) return
        CustomButton.iosSamples.forEach(::save)
        node.putBoolean(SEEDED_IOS_KEY, true)
    }

    private companion object {
        const val SEEDED_KEY = "_seeded"
        const val SEEDED_IOS_KEY = "_seededIos"
    }
}

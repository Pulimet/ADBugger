package pref

import java.io.File
import java.util.prefs.Preferences

object Pref {
    private const val FACTORY_PROPERTY = "java.util.prefs.PreferencesFactory"

    // Tests choose their own store through the standard property; the app keeps data in a private file
    val prefs: Preferences by lazy {
        if (System.getProperty(FACTORY_PROPERTY) != null) Preferences.userNodeForPackage(Pref::class.java)
        else openFileStore()
    }

    private fun openFileStore(): Preferences {
        val file = File(System.getProperty("user.home"), ".adbugger/preferences.properties")
        val isFirstRun = !file.exists()
        val store = FilePreferences.open(file)
        if (isFirstRun) migrateFromSystemStore(store)
        return store
    }

    // One time move from the OS store (plist, registry, ~/.java); the old copy is removed once the new one is complete
    private fun migrateFromSystemStore(target: Preferences) = runCatching {
        val legacy = Preferences.userNodeForPackage(Pref::class.java)
        val copied = FilePreferences.copy(legacy, target)
        target.flush()
        if (copied > 0) {
            val migrated = FilePreferences.copy(target, legacy.node(MIGRATION_CHECK))
            legacy.node(MIGRATION_CHECK).removeNode()
            if (migrated >= copied) {
                legacy.keys().forEach { legacy.remove(it) }
                legacy.childrenNames().forEach { legacy.node(it).removeNode() }
                legacy.flush()
            }
        }
    }

    private const val MIGRATION_CHECK = "__migration_check"

    var s1: Boolean by preference("s1", false)
    // Example preference with delegation
    var setting: Int by preference("setting", -1)

    // Example preference without delegation
    const val SETTING = "x"
    var x: Boolean
        get() = prefs.getBoolean(SETTING, false)
        set(value) = prefs.putBoolean(SETTING, value)


}


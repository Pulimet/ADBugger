package model

/** Chooses which third-party apps "stop all" force-stops. */
object BackgroundApps {
    fun packagesToStop(installed: List<String>, favorites: List<String>, keep: List<String>): List<String> {
        val skip = (favorites + keep).toSet()
        return installed.map { it.trim() }.filter { it.isNotEmpty() && it !in skip }.distinct()
    }
}

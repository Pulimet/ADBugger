package model

/** Which kind of device the app works with. iOS mode is available on macOS only. */
enum class Platform {
    ANDROID, IOS;

    companion object {
        fun fromName(name: String): Platform = entries.firstOrNull { it.name == name } ?: ANDROID
    }
}

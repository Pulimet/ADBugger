package terminal.commands

object SettingsCommands {
    fun getGpdOn() = "settings put secure location_mode 3"
    fun getGpsOff() = "settings put secure location_mode 0"
    fun getChangeFontSize(d: Double) = "settings put system font_scale $d"

    /** Makes running apps re-read the debug.* system properties. */
    const val REFRESH_UI = "service call activity 1599295570"

    fun putSystem(key: String, value: Any) = "settings put system $key $value"
    fun putGlobal(key: String, value: Any) = "settings put global $key $value"
    fun setProp(key: String, value: Any) = "setprop $key $value"
}

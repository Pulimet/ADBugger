package terminal.commands

/** Locale, time and battery simulation. Callers validate the values with [model.Simulation] first. */
object SimulationCommands {
    fun getSetLocale(tag: String) = "settings put system system_locales $tag"

    fun getSetTimeZone(id: String) = listOf("settings put global auto_time_zone 0", "cmd alarm set-timezone $id")

    fun getSetTime(epochMillis: Long) = listOf("settings put global auto_time 0", "cmd alarm set-time $epochMillis")

    fun getAutoTimeOn() = listOf("settings put global auto_time 1", "settings put global auto_time_zone 1")

    fun getBatteryLevel(level: Int) = "dumpsys battery set level $level"
    fun getBatteryUnplug() = "dumpsys battery unplug"
    fun getBatteryReset() = "dumpsys battery reset"
}

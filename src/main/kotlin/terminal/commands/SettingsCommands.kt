package terminal.commands

object SettingsCommands {
    fun getGpdOn() = "settings put secure location_mode 3"
    fun getGpsOff() = "settings put secure location_mode 0"
    // Mock location. The emulator console takes longitude first.
    fun getEmuGeoFix(lat: Double, lon: Double) = "emu geo fix $lon $lat"
    fun getAllowMockLocation(packageName: String) = "appops set $packageName android:mock_location allow"
    fun getGrantFineLocation(packageName: String) = "pm grant $packageName android.permission.ACCESS_FINE_LOCATION"
    fun getGrantCoarseLocation(packageName: String) = "pm grant $packageName android.permission.ACCESS_COARSE_LOCATION"
    const val DEFAULT_MOCK_ACTION = "send.mock"
    fun getMockBroadcast(lat: Double, lon: Double, action: String = DEFAULT_MOCK_ACTION) =
        "am broadcast -a $action -e lon $lon -e lat $lat"

    fun getChangeFontSize(d: Double) = "settings put system font_scale $d"

    /** Makes running apps re-read the debug.* system properties. */
    const val REFRESH_UI = "service call activity 1599295570"

    fun putSystem(key: String, value: Any) = "settings put system $key $value"
    fun putGlobal(key: String, value: Any) = "settings put global $key $value"
    fun setProp(key: String, value: Any) = "setprop $key $value"
}

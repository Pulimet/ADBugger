package terminal.commands

object CmdCommands {
    // cmd
    fun getDarkModeOff() = "cmd uimode night no"
    fun getDarkModeOn() = "cmd uimode night yes"

    // Get airplane mode:  cmd connectivity airplane-mode
    fun getAirplaneOn() = "cmd connectivity airplane-mode enable"
    fun getAirplaneOff() = "cmd connectivity airplane-mode disable"

    fun getWifiOn() = "cmd -w wifi set-wifi-enabled enabled"
    fun getWifiOff() = "cmd -w wifi set-wifi-enabled disabled"

    fun getMobileDataOn() = "svc data enable"
    fun getMobileDataOff() = "svc data disable"

    // Default apps (roles need API 29+)
    fun getRoleHolders(roleId: String) = "cmd role get-role-holders --user 0 $roleId"
    fun addRoleHolder(roleId: String, packageName: String) = "cmd role add-role-holder --user 0 $roleId $packageName"
    fun setHomeActivity(component: String) = "cmd package set-home-activity $component"

    // Volume
    fun setVolume(stream: Int, level: Int) = "cmd media_session volume --stream $stream --set $level"
    fun getVolume(stream: Int) = "cmd media_session volume --stream $stream --get"
}

package terminal.commands

object PmCommands {
    fun getClearDataCommand(packageName: String) = "pm clear $packageName"
    fun getApkPathCommand(packageName: String) = "pm path $packageName"

    // Accepts "CAMERA", "android.permission.CAMERA" or a manifest line like
    // <uses-permission android:name="android.permission.CAMERA" />
    fun normalizePermission(input: String): String {
        val quoted = Regex("\"([^\"]+)\"").find(input)?.groupValues?.get(1)
        return (quoted ?: input).trim().removePrefix("android.permission.")
    }

    // Permissions
    fun addSpecificPermission(packageName: String, permission: String) =
        "pm grant $packageName android.permission.${normalizePermission(permission)}"

    fun revokeSpecificPermission(packageName: String, permission: String) =
        "pm revoke $packageName android.permission.${normalizePermission(permission)}"

    fun getRevokeAllPermissions(packageName: String) = "pm reset-permissions -p $packageName"

    // Device package list
    val optionsList = listOf(
        "-3",
        "",
        "-s",
        "-e",
        "-d",
        "-f",
        "--show-versioncode",
        "-a",
        "--apex-only",
        "-i",
        "-U",
        "-u",
    )
    val optionsListDetails = listOf(
        "Show only third party packages",
        "Show all packages",
        "Show only system packages",
        "Show only enabled packages",
        "Show only disabled packages",
        "Show associated APK file",
        "Show package version code",
        "All known packages excluding APEXes (Android Pony Express)",
        "Show only APEX packages",
        "Show installer from the packages",
        "Show packages UID",
        "Show uninstalled packages"
    )

    fun getPackageList(selectedOption: String) = "pm list packages $selectedOption"

    // App state
    const val PLAY_STORE_PACKAGE = "com.android.vending"
    fun disableUser(packageName: String) = "pm disable-user --user 0 $packageName"
    fun enable(packageName: String) = "pm enable $packageName"
    fun uninstallForUser(packageName: String) = "pm uninstall --user 0 $packageName"
    fun installExisting(packageName: String) = "pm install-existing $packageName"

    fun dumpPackage(packageName: String) = "dumpsys package $packageName"
    fun setComponentEnabled(flatName: String, enabled: Boolean) =
        "pm ${if (enabled) "enable" else "disable"} ${FileCommands.quote(flatName)}"
}

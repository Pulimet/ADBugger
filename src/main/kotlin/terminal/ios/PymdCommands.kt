package terminal.ios

/** Pure builders for pymobiledevice3 commands (real iOS devices). iOS 17 and newer need a running tunnel. */
object PymdCommands {
    /** One reading of every process, as JSON. The caller picks the app out of it. */
    fun sysmon() = IdeviceCommands.PATH_EXPORT + "pymobiledevice3 developer dvt sysmon process single"

    fun battery() = IdeviceCommands.PATH_EXPORT + "pymobiledevice3 diagnostics battery single"

    private fun p(udid: String) = " --udid ${utils.ShellQuote.single(udid)}"

    // AFC: the media area of a device (photos, downloads)

    fun afcList(udid: String, path: String) =
        IdeviceCommands.PATH_EXPORT + "pymobiledevice3 afc ls ${utils.ShellQuote.single(path)}" + p(udid)

    fun afcPull(udid: String, remote: String, local: String) =
        IdeviceCommands.PATH_EXPORT + "pymobiledevice3 afc pull ${utils.ShellQuote.single(remote)} ${utils.ShellQuote.single(local)}" + p(udid)

    fun afcPush(udid: String, local: String, remote: String) =
        IdeviceCommands.PATH_EXPORT + "pymobiledevice3 afc push ${utils.ShellQuote.single(local)} ${utils.ShellQuote.single(remote)}" + p(udid)

    fun afcRemove(udid: String, remote: String) =
        IdeviceCommands.PATH_EXPORT + "pymobiledevice3 afc rm ${utils.ShellQuote.single(remote)}" + p(udid)

    // Network conditions. iOS 17 and newer need a running tunnel (sudo pymobiledevice3 remote tunneld).

    fun conditionList(udid: String) = IdeviceCommands.PATH_EXPORT + "pymobiledevice3 developer dvt condition list" + p(udid)

    fun conditionSet(udid: String, profile: String) =
        IdeviceCommands.PATH_EXPORT + "pymobiledevice3 developer dvt condition set ${utils.ShellQuote.single(profile)}" + p(udid)

    fun conditionClear(udid: String) = IdeviceCommands.PATH_EXPORT + "pymobiledevice3 developer dvt condition clear" + p(udid)
}

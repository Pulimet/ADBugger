package terminal.ios

/** Pure builders for pymobiledevice3 commands (real iOS devices). iOS 17 and newer need a running tunnel. */
object PymdCommands {
    /** One reading of every process, as JSON. The caller picks the app out of it. */
    fun sysmon() = IdeviceCommands.PATH_EXPORT + "pymobiledevice3 developer dvt sysmon process single"

    fun battery() = IdeviceCommands.PATH_EXPORT + "pymobiledevice3 diagnostics battery single"
}

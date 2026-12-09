package terminal.ios

import utils.ShellQuote

/** Pure builders for libimobiledevice commands (real iOS devices). */
object IdeviceCommands {
    // A GUI app does not inherit the shell PATH, so the usual install folders are added
    const val PATH_EXPORT = "export PATH=\"\$PATH:/opt/homebrew/bin:/usr/local/bin:\$HOME/.local/bin\"; "

    /** Without a domain this prints the general device values. */
    fun info(udid: String, domain: String? = null) =
        PATH_EXPORT + "ideviceinfo -u ${ShellQuote.single(udid)}" + (domain?.let { " -q ${ShellQuote.single(it)}" } ?: "")

    const val BATTERY_DOMAIN = "com.apple.mobile.battery"
    const val DISK_DOMAIN = "com.apple.disk_usage"

    /** Fallback for when devicectl cannot capture the screen. */
    fun screenshot(udid: String, file: String) =
        PATH_EXPORT + "idevicescreenshot -u ${ShellQuote.single(udid)} ${ShellQuote.single(file)}"

    /** Streams the syslog of the device, optionally limited to one process or to lines that contain [match]. */
    fun syslog(udid: String, process: String? = null, match: String? = null) =
        PATH_EXPORT + "exec idevicesyslog -u ${ShellQuote.single(udid)}" +
            (process?.let { " -p ${ShellQuote.single(it)}" } ?: "") +
            (match?.let { " -m ${ShellQuote.single(it)}" } ?: "")

    /** Copies the crash reports of the device into [dir] and removes them from the device. */
    fun crashReports(udid: String, dir: String) =
        PATH_EXPORT + "idevicecrashreport -u ${ShellQuote.single(udid)} -e -k ${ShellQuote.single(dir)}"

    /** Keeps a local port forwarded to a port of the device until the process ends. */
    fun proxy(udid: String, localPort: Int, devicePort: Int) =
        PATH_EXPORT + "exec iproxy $localPort:$devicePort -u ${ShellQuote.single(udid)}"
}

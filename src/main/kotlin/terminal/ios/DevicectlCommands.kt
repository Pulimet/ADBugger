package terminal.ios

import utils.ShellQuote

/** Pure builders for `xcrun devicectl` commands (real iOS devices). */
object DevicectlCommands {
    // "-" makes devicectl print the JSON to stdout instead of a file
    fun listDevices() = "xcrun devicectl list devices -j -"

    fun deviceDetails(udid: String) = "xcrun devicectl device info details --device ${ShellQuote.single(udid)} -j -"

    fun reboot(udid: String) = "xcrun devicectl device reboot --device ${ShellQuote.single(udid)}"
}

package terminal.ios

/** Pure builders for `xcrun devicectl` commands (real iOS devices). */
object DevicectlCommands {
    // "-" makes devicectl print the JSON to stdout instead of a file
    fun listDevices() = "xcrun devicectl list devices -j -"
}

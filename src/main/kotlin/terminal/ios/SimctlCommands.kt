package terminal.ios

/** Pure builders for `xcrun simctl` commands (iOS Simulator). */
object SimctlCommands {
    const val XCRUN_VERSION = "xcrun --version"

    fun listDevices() = "xcrun simctl list devices -j"
}

package terminal.ios

import utils.ShellQuote

/** Pure builders for `xcrun simctl` commands (iOS Simulator). */
object SimctlCommands {
    const val XCRUN_VERSION = "xcrun --version"

    fun listDevices() = "xcrun simctl list devices -j"

    val ENV_KEYS = listOf(
        "SIMULATOR_DEVICE_NAME", "SIMULATOR_MODEL_IDENTIFIER", "SIMULATOR_RUNTIME_VERSION",
        "SIMULATOR_RUNTIME_BUILD_VERSION", "SIMULATOR_ARCHS", "SIMULATOR_CAPABILITIES",
        "SIMULATOR_MAINSCREEN_WIDTH", "SIMULATOR_MAINSCREEN_HEIGHT", "SIMULATOR_MAINSCREEN_SCALE",
        "SIMULATOR_HOST_HOME",
    )

    /** Prints one `KEY: value` line for each of [ENV_KEYS]. */
    fun getenvAll(udid: String): String {
        val quoted = ShellQuote.single(udid)
        return "for k in ${ENV_KEYS.joinToString(" ")}; do echo \"\$k: \$(xcrun simctl getenv $quoted \$k 2>/dev/null)\"; done"
    }
}

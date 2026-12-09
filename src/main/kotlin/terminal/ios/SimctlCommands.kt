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

    const val SHUTDOWN_ALL = "xcrun simctl shutdown all"
    const val LIST_CATALOG = "xcrun simctl list devicetypes runtimes -j"
    const val DOWNLOAD_RUNTIME = "xcodebuild -downloadPlatform iOS"

    private val SAFE_ID = Regex("[A-Za-z0-9._\\-]+")
    private val SAFE_NAME = Regex("[A-Za-z0-9 ._()\\-]{1,60}")

    /** Device type and runtime identifiers, as printed by `simctl list`. */
    fun isValidId(value: String) = SAFE_ID.matches(value)

    fun isValidName(value: String) = SAFE_NAME.matches(value) && value.isNotBlank()

    fun boot(udid: String) = "xcrun simctl boot ${ShellQuote.single(udid)}"

    fun shutdown(udid: String) = "xcrun simctl shutdown ${ShellQuote.single(udid)}"

    fun erase(udid: String) = "xcrun simctl erase ${ShellQuote.single(udid)}"

    fun delete(udid: String) = "xcrun simctl delete ${ShellQuote.single(udid)}"

    fun clone(udid: String, name: String) = "xcrun simctl clone ${ShellQuote.single(udid)} ${ShellQuote.single(name)}"

    fun create(name: String, deviceType: String, runtime: String) =
        "xcrun simctl create ${ShellQuote.single(name)} ${ShellQuote.single(deviceType)} ${ShellQuote.single(runtime)}"

    /** Brings the Simulator app to the front showing this device. */
    fun openInSimulator(udid: String) = "open -a Simulator --args -CurrentDeviceUDID ${ShellQuote.single(udid)}"
}

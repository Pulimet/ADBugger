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

    /**
     * Brings the Simulator app to the front showing this device. Newer Xcode versions no longer ship
     * Simulator.app and host simulators in Device Hub, so fall back to that.
     */
    fun openInSimulator(udid: String) =
        "open -a Simulator --args -CurrentDeviceUDID ${ShellQuote.single(udid)} 2>/dev/null || " +
            "open \"\$(xcode-select -p)/../Applications/DeviceHub.app\""

    private val ENV_KEY = Regex("[A-Za-z_][A-Za-z0-9_]*")

    fun isValidEnvKey(key: String) = ENV_KEY.matches(key)

    /** Prints the installed apps as JSON. simctl prints an old style plist, plutil converts it. */
    fun listApps(udid: String) = "xcrun simctl listapps ${ShellQuote.single(udid)} | plutil -convert json -o - -"

    /** [env] is passed to the app with the SIMCTL_CHILD_ prefix that simctl strips. */
    fun launch(udid: String, bundleId: String, args: List<String> = emptyList(), env: Map<String, String> = emptyMap()): String {
        val prefix = env.entries.joinToString(" ") { "SIMCTL_CHILD_${it.key}=${ShellQuote.single(it.value)}" }
        val tail = args.joinToString("") { " " + ShellQuote.single(it) }
        return (if (prefix.isEmpty()) "" else "$prefix ") +
            "xcrun simctl launch --terminate-running-process ${ShellQuote.single(udid)} ${ShellQuote.single(bundleId)}$tail"
    }

    fun terminate(udid: String, bundleId: String) = "xcrun simctl terminate ${ShellQuote.single(udid)} ${ShellQuote.single(bundleId)}"

    fun uninstall(udid: String, bundleId: String) = "xcrun simctl uninstall ${ShellQuote.single(udid)} ${ShellQuote.single(bundleId)}"

    fun install(udid: String, path: String) = "xcrun simctl install ${ShellQuote.single(udid)} ${ShellQuote.single(path)}"

    fun openUrl(udid: String, url: String) = "xcrun simctl openurl ${ShellQuote.single(udid)} ${ShellQuote.single(url)}"

    /** Runs [command] with /bin/sh inside the simulator, which is the iOS shell mode. */
    fun spawn(udid: String, command: String) =
        "xcrun simctl spawn ${ShellQuote.single(udid)} /bin/sh -c ${ShellQuote.single(command)} 2>&1"

    /** Prints the data container folder of an app. */
    fun dataContainer(udid: String, bundleId: String) =
        "xcrun simctl get_app_container ${ShellQuote.single(udid)} ${ShellQuote.single(bundleId)} data"

    const val PRIVACY_HELP = "xcrun simctl privacy 2>&1"

    /** [action] is grant, revoke or reset. A reset may omit the app. */
    fun privacy(udid: String, action: String, service: String, bundleId: String?) =
        "xcrun simctl privacy ${ShellQuote.single(udid)} $action ${ShellQuote.single(service)}" +
            (bundleId?.let { " ${ShellQuote.single(it)}" } ?: "")

    /** Prints the Info.plist platforms of a built .app, for example iPhoneSimulator. */
    fun supportedPlatforms(appPath: String) =
        "plutil -extract CFBundleSupportedPlatforms json -o - ${ShellQuote.single("$appPath/Info.plist")}"

    /** Relative paths of the preference files and databases inside a data container. */
    fun listDataFiles(container: String) =
        "cd ${ShellQuote.single(container)} && find . -type f \\( -name '*.plist' -o -name '*.sqlite*' -o -name '*.db*' \\) | sed 's|^\\./||'"

    fun plistToJson(path: String) = "plutil -convert json -o - ${ShellQuote.single(path)}"

    fun screenshot(udid: String, file: String) = "xcrun simctl io ${ShellQuote.single(udid)} screenshot ${ShellQuote.single(file)}"

    /** Runs until it is interrupted, see [stopRecording]. */
    fun recordVideo(udid: String, file: String) =
        "xcrun simctl io ${ShellQuote.single(udid)} recordVideo --codec h264 --force ${ShellQuote.single(file)}"

    /** SIGINT makes simctl finish the movie file. The bracket keeps pkill from matching its own shell. */
    fun stopRecording(udid: String) = "pkill -INT -f ${ShellQuote.single("[s]imctl io $udid recordVideo")}"

    fun pasteboardCopy(udid: String, text: String) =
        "printf %s ${ShellQuote.single(text)} | xcrun simctl pbcopy ${ShellQuote.single(udid)}"

    fun pasteboardPaste(udid: String) = "xcrun simctl pbpaste ${ShellQuote.single(udid)}"

    /** Streams the unified log of the simulator. [predicate] is an NSPredicate string. The exec keeps the shell from outliving the stream. */
    fun logStream(udid: String, level: String, predicate: String?) =
        "exec xcrun simctl spawn ${ShellQuote.single(udid)} log stream --style compact --level $level" +
            (predicate?.let { " --predicate ${ShellQuote.single(it)}" } ?: "")

    /** Lists the launchd jobs of the simulator, which include the running apps. */
    fun launchctlList(udid: String) = "xcrun simctl spawn ${ShellQuote.single(udid)} launchctl list"

    /** The echo answers the "Press ENTER" consent prompt of simctl diagnose. */
    fun diagnose(outputDir: String) = "echo | xcrun simctl diagnose -l --output ${ShellQuote.single(outputDir)} 2>&1"

    /** The last lines of the recent unified log, for a bug report when no stream was running. */
    fun logShow(udid: String, lines: Int) =
        "xcrun simctl spawn ${ShellQuote.single(udid)} log show --last 5m --style compact | tail -n $lines"

    // Device controls

    private fun u(udid: String) = ShellQuote.single(udid)

    fun appearance(udid: String, dark: Boolean) = "xcrun simctl ui ${u(udid)} appearance ${if (dark) "dark" else "light"}"

    fun contentSize(udid: String, size: String) = "xcrun simctl ui ${u(udid)} content_size ${ShellQuote.single(size)}"

    fun increaseContrast(udid: String, enabled: Boolean) =
        "xcrun simctl ui ${u(udid)} increase_contrast ${if (enabled) "enabled" else "disabled"}"

    /** The Simulator app has no rotate command, so its Device menu is clicked. Needs the Accessibility permission. */
    fun rotate(left: Boolean) =
        "osascript -e 'tell application \"System Events\" to tell process \"Simulator\" to click menu item " +
            "\"${if (left) "Rotate Left" else "Rotate Right"}\" of menu 1 of menu bar item \"Device\" of menu bar 1'"

    // Location

    fun locationSet(udid: String, lat: Double, lon: Double) = "xcrun simctl location ${u(udid)} set $lat,$lon"

    fun locationStart(udid: String, speed: Int, waypoints: List<Pair<Double, Double>>) =
        "xcrun simctl location ${u(udid)} start --speed=$speed " + waypoints.joinToString(" ") { "${it.first},${it.second}" }

    fun locationClear(udid: String) = "xcrun simctl location ${u(udid)} clear"

    // Locale and settings

    private val DEFAULTS_DOMAIN = Regex("[A-Za-z0-9._\\-]+")
    private val LOCALE = Regex("[A-Za-z]{2,3}([_\\-][A-Za-z0-9]{2,8}){0,2}")

    fun isValidDomain(value: String) = DEFAULTS_DOMAIN.matches(value)

    fun isValidLocale(value: String) = LOCALE.matches(value)

    /** Sets the language and region globally. The simulator has to restart before apps see it. */
    fun setLocale(udid: String, language: String, locale: String) =
        "xcrun simctl spawn ${u(udid)} defaults write .GlobalPreferences AppleLanguages -array ${ShellQuote.single(language)} && " +
            "xcrun simctl spawn ${u(udid)} defaults write .GlobalPreferences AppleLocale -string ${ShellQuote.single(locale)}"

    /** [domain] is a preference domain such as .GlobalPreferences or com.apple.springboard. */
    fun defaultsRead(udid: String, domain: String) = "xcrun simctl spawn ${u(udid)} defaults read ${ShellQuote.single(domain)}"

    // iOS extras

    fun push(udid: String, bundleId: String, file: String) =
        "xcrun simctl push ${u(udid)} ${ShellQuote.single(bundleId)} ${ShellQuote.single(file)}"

    /** [overrides] are the flag and value pairs of simctl status_bar override, for example --batteryLevel to 50. */
    fun statusBarOverride(udid: String, overrides: List<Pair<String, String>>) =
        "xcrun simctl status_bar ${u(udid)} override " + overrides.joinToString(" ") { "${it.first} ${ShellQuote.single(it.second)}" }

    fun statusBarClear(udid: String) = "xcrun simctl status_bar ${u(udid)} clear"

    fun addMedia(udid: String, paths: List<String>) =
        "xcrun simctl addmedia ${u(udid)} " + paths.joinToString(" ") { ShellQuote.single(it) }

    fun addRootCert(udid: String, path: String) = "xcrun simctl keychain ${u(udid)} add-root-cert ${ShellQuote.single(path)}"

    /** The Face ID or Touch ID simulation is driven by Darwin notifications inside the simulator. */
    enum class Biometric(val notification: String) {
        ENROLL("com.apple.BiometricKit.enrollmentChanged"),
        FACE_MATCH("com.apple.BiometricKit_Sim.pearl.match"),
        FACE_FAIL("com.apple.BiometricKit_Sim.pearl.nomatch"),
        FINGER_MATCH("com.apple.BiometricKit_Sim.fingerTouch.match"),
        FINGER_FAIL("com.apple.BiometricKit_Sim.fingerTouch.nomatch"),
    }

    fun biometricEnroll(udid: String, enrolled: Boolean) =
        "xcrun simctl spawn ${u(udid)} notifyutil -s ${Biometric.ENROLL.notification} ${if (enrolled) 1 else 0} && " +
            "xcrun simctl spawn ${u(udid)} notifyutil -p ${Biometric.ENROLL.notification}"

    fun biometricEvent(udid: String, event: Biometric) = "xcrun simctl spawn ${u(udid)} notifyutil -p ${event.notification}"
}

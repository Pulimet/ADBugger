package model.ios

import model.DeepLink
import model.DeviceProfile
import model.PerfSample
import store.Status

/** An external program the iOS mode can use. Only the Xcode ones are required, the rest are optional and never bundled. */
enum class IosTool(
    val label: String,
    /** Shell command that prints the path of the program and fails when it is missing. */
    val locate: String,
    val versionCommand: String,
    val purpose: String,
    val installHint: String,
    val note: String = "",
) {
    SIMCTL("xcrun / simctl", "xcrun -f simctl", "xcrun --version", "Simulators", "Install Xcode, then run: xcode-select --install"),
    DEVICECTL("devicectl", "xcrun -f devicectl", "xcrun devicectl --version", "Real devices", "Needs Xcode 15 or newer"),
    AXE("AXe", "command -v axe", "axe --version", "Simulator input and UI tree", "brew install cameroncooke/axe/axe"),
    IDEVICE_ID("idevice_id", "command -v idevice_id", "idevice_id --version", "Real device list", "brew install libimobiledevice"),
    IDEVICEINFO("ideviceinfo", "command -v ideviceinfo", "ideviceinfo --version", "Real device info", "brew install libimobiledevice"),
    IDEVICESYSLOG("idevicesyslog", "command -v idevicesyslog", "idevicesyslog --version", "Real device logs", "brew install libimobiledevice"),
    IPROXY("iproxy", "command -v iproxy", "iproxy --version", "Real device port forwarding", "brew install libimobiledevice"),
    FFMPEG("ffmpeg", "command -v ffmpeg", "ffmpeg -version", "Saving the real device mirror as MP4", "brew install ffmpeg"),
    PYMOBILEDEVICE3(
        "pymobiledevice3", "command -v pymobiledevice3", "pymobiledevice3 version", "Real device performance, network conditions and files",
        "pipx install pymobiledevice3",
        note = "iOS 17 and newer also need a running tunnel: sudo pymobiledevice3 remote tunneld",
    ),
}

/** Result of looking for one [IosTool]. */
data class IosToolStatus(
    val tool: IosTool,
    val status: Status = Status.UNKNOWN,
    val path: String = "",
    val version: String = "",
)

object IosToolDetector {
    // A GUI app does not inherit the shell PATH, so the usual install folders are added
    private const val EXTRA_PATH = "/opt/homebrew/bin:/usr/local/bin:\$HOME/.local/bin"

    /** One shell script: prints the path on the first line and up to three lines of version output after it. */
    fun command(tool: IosTool) =
        "export PATH=\"\$PATH:$EXTRA_PATH\"; p=\$(${tool.locate}) || exit 127; echo \"\$p\"; ${tool.versionCommand} 2>&1 | head -n 3"

    private val versionRegex = Regex("""\d+(?:\.\d+)+""")

    /** First version number in the output, or an empty string. */
    fun parseVersion(lines: List<String>) = lines.firstNotNullOfOrNull { versionRegex.find(it)?.value }.orEmpty()

    fun parse(tool: IosTool, exitCode: Int, output: List<String>): IosToolStatus {
        val lines = output.map { it.trim() }.filter { it.isNotEmpty() }
        if (exitCode != 0 || lines.isEmpty()) return IosToolStatus(tool, Status.FAIL)
        return IosToolStatus(tool, Status.OK, path = lines.first(), version = parseVersion(lines.drop(1)))
    }
}

data class IosState(
    val tools: Map<IosTool, IosToolStatus> = IosTool.entries.associateWith { IosToolStatus(it) },
    val isCheckingTools: Boolean = false,
    val targets: List<IosTarget> = emptyList(),
    /** UDIDs. Empty means every connected target. */
    val selected: List<String> = emptyList(),
    val isLoadingTargets: Boolean = false,
    val profiles: List<DeviceProfile> = emptyList(),
    /** Every available simulator, booted or not. */
    val simulators: List<IosTarget> = emptyList(),
    val isLoadingSimulators: Boolean = false,
    val isSimulatorBusy: Boolean = false,
    val catalog: IosCatalog = IosCatalog(),
    val isDownloadingRuntime: Boolean = false,
    val runtimeStatus: String = "",
    /** Keyed by UDID. */
    val info: Map<String, IosDeviceInfo> = emptyMap(),
    val apps: List<IosApp> = emptyList(),
    val isLoadingApps: Boolean = false,
    val isAppBusy: Boolean = false,
    val favoriteApps: List<String> = emptyList(),
    /** Bundle id, empty when none. */
    val selectedApp: String = "",
    val savedDeepLinks: List<DeepLink> = emptyList(),
    val privacyServices: List<Pair<String, String>> = emptyList(),
    val appFiles: List<IosAppFiles.Entry> = emptyList(),
    val appFilesNote: String = "",
    val openFileName: String = "",
    val openFileContent: String = "",
    /** The last text read from a target's pasteboard. */
    val deviceClipboard: String = "",
    val logs: List<String> = emptyList(),
    val isLogRunning: Boolean = false,
    val crashes: List<IosCrash> = emptyList(),
    val isPerfRunning: Boolean = false,
    val perfSamples: List<PerfSample> = emptyList(),
    /** Why the last performance reading is incomplete, for example a missing tunnel. */
    val perfNote: String = "",
    val isDiagnosing: Boolean = false,
    val files: IosFilesState = IosFilesState(),
    val portForwards: List<IosPortForward> = emptyList(),
    val settingsDomain: String = ".GlobalPreferences",
    val settingsText: String = "",
    val controlsNote: String = "",
    /** WebDriverAgent state keyed by UDID. A missing entry means stopped. */
    val wda: Map<String, WdaState> = emptyMap(),
    val wdaIdentities: List<SigningIdentity> = emptyList(),
    val wdaDeveloperMode: Status = Status.UNKNOWN,
    /** Signing expiry of the last WebDriverAgent build for a real device. */
    val wdaSigning: String = "",
    val isWdaBuilding: Boolean = false,
    val wdaBuildLog: List<String> = emptyList(),
    /** The text of the alert on the device, empty when there is none. */
    val wdaAlert: String = "",
    val uiTree: UiNode? = null,
    val isUiTreeLoading: Boolean = false,
    val isRecordingMirror: Boolean = false,
)

data class IosPortForward(val udid: String, val local: Int, val device: Int)

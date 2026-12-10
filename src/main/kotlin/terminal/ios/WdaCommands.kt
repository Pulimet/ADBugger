package terminal.ios

import utils.ShellQuote

/** Pure builders for the commands that get WebDriverAgent onto a device. */
object WdaCommands {
    private const val SCHEME = "WebDriverAgentRunner"
    private const val PROJECT = "WebDriverAgent.xcodeproj"
    private const val PROFILE_RELATIVE = "Build/Products/Debug-iphoneos/WebDriverAgentRunner-Runner.app/embedded.mobileprovision"

    /** WebDriverAgent still asks for iOS 12, which current Xcode versions reject. */
    private const val MIN_DEPLOYMENT = "15.0"

    private fun q(value: String) = ShellQuote.single(value)

    /** Valid codesigning identities of this Mac. */
    const val LIST_IDENTITIES = "security find-identity -v -p codesigning"

    fun clone(repo: String, tag: String, dir: String) = "git clone --depth 1 --branch ${q(tag)} ${q(repo)} ${q(dir)}"

    /** Derived data folder per team, so a rebuild with another account does not mix products. */
    fun derivedData(root: String, tag: String, team: String) = "$root/$tag/derived-${team.ifEmpty { "simulator" }}"

    /** Builds the runner. A simulator needs no signing, a real device needs a team and a bundle id prefix. */
    fun build(projectDir: String, udid: String, derivedData: String, isSimulator: Boolean, teamId: String, bundlePrefix: String): String {
        val base = "cd ${q(projectDir)} && xcodebuild build-for-testing -project $PROJECT -scheme $SCHEME " +
            "-destination ${q("id=$udid")} -derivedDataPath ${q(derivedData)} IPHONEOS_DEPLOYMENT_TARGET=$MIN_DEPLOYMENT"
        if (isSimulator) return "$base CODE_SIGNING_ALLOWED=NO"
        return "$base -allowProvisioningUpdates DEVELOPMENT_TEAM=${q(teamId)} PRODUCT_BUNDLE_IDENTIFIER=${q("$bundlePrefix.WebDriverAgentRunner")}"
    }

    /**
     * Runs a built runner. With an [xctestrun] file that file is used, otherwise the project and the derived data.
     * [simulatorPorts] (API and MJPEG) make a simulator runner listen on its own ports. A real device uses the fixed ones and is reached through iproxy.
     */
    fun run(projectDir: String, udid: String, derivedData: String, xctestrun: String?, simulatorPorts: Pair<Int, Int>?): String {
        val env = simulatorPorts?.let { "TEST_RUNNER_USE_PORT=${it.first} TEST_RUNNER_MJPEG_SERVER_PORT=${it.second} " }.orEmpty()
        val target = if (xctestrun != null) "-xctestrun ${q(xctestrun)}"
        else "-project $PROJECT -scheme $SCHEME -derivedDataPath ${q(derivedData)}"
        return "cd ${q(projectDir)} && ${env}exec xcodebuild test-without-building $target -destination ${q("id=$udid")}"
    }

    /** Fallback when the Xcode run fails: pymobiledevice3 starts the installed runner. */
    fun pymobiledeviceRun(udid: String, bundlePrefix: String) =
        IdeviceCommands.PATH_EXPORT + "exec pymobiledevice3 developer dvt xcuitest ${q("$bundlePrefix.WebDriverAgentRunner.xctrunner")} --udid ${q(udid)}"

    fun profilePath(derivedData: String) = "$derivedData/$PROFILE_RELATIVE"

    fun readProfile(file: String) = "security cms -D -i ${q(file)}"

    /** Finds the xctestrun file the build produced, or prints nothing. */
    fun findXctestrun(derivedData: String) = "ls ${q("$derivedData/Build/Products")}/*.xctestrun 2>/dev/null | head -n 1"

    /** Saves the MJPEG stream as MP4 with wall clock timestamps, so playback runs at real speed. Stop it with [stopRecordMirror]. */
    fun recordMirror(url: String, file: String) =
        IdeviceCommands.PATH_EXPORT + "exec ffmpeg -y -loglevel error -f mpjpeg -use_wallclock_as_timestamps 1 -i ${q(url)} " +
            "-c:v libx264 -preset ultrafast -pix_fmt yuv420p -fps_mode vfr -g 30 -movflags frag_keyframe+empty_moov ${q(file)}"

    /** Interrupts the recording of the stream at [url] so ffmpeg finishes the MP4 instead of being killed. */
    fun stopRecordMirror(url: String) = "pkill -INT -f ${q("[f]fmpeg.*" + url)}"
}

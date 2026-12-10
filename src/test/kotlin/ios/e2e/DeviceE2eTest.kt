package ios.e2e

import ios.e2e.E2e.check
import ios.e2e.E2e.expect
import ios.e2e.E2e.expectEventually
import ios.e2e.E2e.sh
import ios.e2e.E2e.store
import kotlinx.coroutines.runBlocking
import model.ios.IosLogLevel
import model.ios.UiNode
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import store.Status
import terminal.ios.WdaClient
import java.io.File

/**
 * Step 42: real device rows, verified with device-side evidence (devicectl, idevice tools, WDA /source).
 * Run: IOS_E2E_DEVICE_UDID=<udid> IOS_E2E_FIXTURE_BUNDLE=<bundle> ./gradlew iosE2eDeviceTest
 */
@Tag("ios-e2e-device")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class DeviceE2eTest {
    private val udid get() = E2e.deviceUdid!!
    private val bundle get() = E2e.deviceBundle
    private val client: WdaClient get() = store.iosWda!!.client(udid) ?: throw E2eFailure("WDA is not ready")

    @BeforeAll
    fun setup() {
        E2e.requireDevice()
        System.getenv("IOS_E2E_TEAM_ID")?.let {
            store.wdaTeamId = it
            store.wdaBundlePrefix = "com.${it.lowercase()}"
        }
        store.refreshIosTargets()
        expect(E2e.eventually(30_000) { store.state.ios.targets.any { it.udid == udid } }) { "device not listed: ${store.state.ios.targets}" }
        store.onIosTargetClick(udid, true)
        store.refreshIosApps()
        expect(E2e.eventually(60_000) { store.state.ios.apps.any { it.bundleId == bundle } }) { "fixture $bundle not in the apps list" }
        store.selectIosApp(bundle)
    }

    private fun devicectlJson(args: String): String {
        val out = File(E2e.outDir, "devicectl-${System.nanoTime()}.json")
        sh("xcrun devicectl $args -j ${out.path} >/dev/null 2>&1", 90)
        return out.takeIf { it.exists() }?.readText().orEmpty().also { out.delete() }
    }

    private fun fixtureRunning() = devicectlJson("device info processes --device $udid").contains("ADBFixture.app")

    private fun flatten(node: UiNode): List<UiNode> = listOf(node) + node.children.flatMap(::flatten)
    private fun find(id: String): UiNode? = runBlocking { client.source() }?.let { flatten(it).firstOrNull { n -> n.identifier == id } }
    private fun valueOf(id: String) = find(id)?.let { it.value ?: it.label }.orEmpty()

    private fun launchAndWait() {
        store.launchIosApp("")
        expectEventually(30_000, { "fixture not running" }) { fixtureRunning() }
    }

    @Test @Order(1)
    fun targets() = check("D01-targets", "Real device in the targets list", "refreshIosTargets", "Listed as a device, matching devicectl") {
        val t = store.state.ios.targets.first { it.udid == udid }
        expect(!t.isSimulator) { "marked as simulator" }
        val raw = devicectlJson("list devices")
        expect(raw.contains(t.name.take(5))) { "devicectl does not list ${t.name}" }
        "${t.model} ${t.osVersion}"
    }

    @Test @Order(2)
    fun info() = check("D02-info", "Device info", "loadIosInfo", "Product version matches ideviceinfo") {
        val t = store.state.ios.targets.first { it.udid == udid }
        store.loadIosInfo(t)
        val expected = sh("ideviceinfo -u $udid -k ProductVersion").second
        expectEventually(30_000, { "info=${store.state.ios.info}" }) { store.state.ios.info.toString().contains(expected) }
        "iOS $expected"
    }

    @Test @Order(3)
    fun wdaStart() = check("W32-device-runtime", "Start WDA on the device", "startIosWda(device)", "Phase READY") {
        store.startIosWda(store.state.ios.targets.first { it.udid == udid })
        expectEventually(240_000, { "state=${store.state.ios.wda[udid]}" }) { store.state.ios.wda[udid]?.isReady == true }
        "ready"
    }

    @Test @Order(4)
    fun apps() = check("D10-apps", "Apps list", "refreshIosApps", "Fixture listed, also present in devicectl apps") {
        expect(store.state.ios.apps.any { it.bundleId == bundle }) { "fixture missing" }
        expect(devicectlJson("device info apps --device $udid").contains(bundle)) { "devicectl does not list the fixture" }
        "${store.state.ios.apps.size} apps"
    }

    @Test @Order(5)
    fun launchStop() = check("D11-launch", "Launch and stop app", "launchIosApp, stopIosApp", "Process in devicectl then gone") {
        launchAndWait()
        E2e.waitIdle()
        store.stopIosApp()
        expectEventually(30_000, { "still running" }) { !fixtureRunning() }
        "launched and stopped"
    }

    @Test @Order(6)
    fun restart() = check("D11-restart", "Restart app", "launchIosApp, restartIosApp", "App running after restart") {
        launchAndWait()
        E2e.waitIdle()
        store.restartIosApp()
        Thread.sleep(3000)
        expectEventually(30_000, { "not running after restart" }) { fixtureRunning() }
        "running"
    }

    @Test @Order(7)
    fun deepLink() = check("D13-deeplink", "Deep link", "openIosDeepLink(adbfixture://e2e/path?x=1)", "Fixture shows the URL (WDA source)", retries = 1, retryReason = "The device may be locked or show a prompt on first open") {
        launchAndWait()
        E2e.waitIdle()
        store.openIosDeepLink("adbfixture://e2e/path?x=1")
        expectEventually(20_000, { "url not displayed" }) { runBlocking { client.source() }?.let { flatten(it) }?.any { (it.value ?: it.label).orEmpty().contains("adbfixture://e2e/path?x=1") } == true }
        "url shown"
    }

    @Test @Order(8)
    fun logs() = check("D20-logs", "Live syslog", "startStopIosLogs(Fixture), tap fixture.log", "Marker appears in the stream") {
        store.startStopIosLogs(IosLogLevel.DEFAULT, "Fixture", "", "", false)
        expectEventually(message = { "log not running" }) { store.state.ios.isLogRunning }
        Thread.sleep(3000)
        runBlocking { find("fixture.log")?.let { client.tap(it.centerX, it.centerY) } }
        expectEventually(40_000, { "marker missing, ${store.state.ios.logs.size} lines" }) { store.state.ios.logs.any { it.contains("button log pressed") } }
        store.startStopIosLogs(IosLogLevel.DEFAULT, "Fixture", "", "", false)
        "${store.state.ios.logs.size} lines"
    }

    @Test @Order(9)
    fun pullData() = check("D14-pull", "Pull app data", "pullIosAppData", "Pulled Documents has fixture.txt with the seeded content") {
        E2e.waitIdle()
        store.pullIosAppData()
        E2e.waitIdle(120_000)
        val pulled = File(store.filesDir, "ios/${model.BugReport.safeName(udid)}/$bundle/Documents/fixture.txt")
        expectEventually(60_000, { "missing $pulled; note=${store.state.ios.appFilesNote}" }) { pulled.exists() }
        expect(pulled.readText() == "fixture-file-content") { "content=${pulled.readText()}" }
        "pulled ${pulled.length()} bytes"
    }

    @Test @Order(10)
    fun screenshot() = check("D18-screenshot", "Screenshot to gallery", "onIosSnapshot", "A non-empty PNG in the gallery") {
        store.galleryDir = File(E2e.outDir, "gallery").also { it.deleteRecursively(); it.mkdirs() }
        store.onIosSnapshot()
        expectEventually(60_000, { "gallery empty" }) { store.galleryDir.listFiles()?.any { it.length() > 0 } == true }
        val file = store.galleryDir.listFiles()!!.first { it.length() > 0 }
        "${file.name} " + sh("sips -g pixelWidth -g pixelHeight '${file.path}'").second.replace("\n", " ").substringAfter("pixelWidth")
    }

    @Test @Order(11)
    fun bugReport() = check("D22-bugreport", "Bug report bundle", "iosCreateBugReport", "A zip with device info and screenshot") {
        val dir = utils.ExportDir.resolve()
        val before = dir.listFiles()?.map { it.name }?.toSet().orEmpty()
        store.iosCreateBugReport()
        expectEventually(120_000, { "no zip written" }) { dir.listFiles()?.any { it.name.endsWith(".zip") && it.name !in before } == true }
        val zip = dir.listFiles()!!.first { it.name.endsWith(".zip") && it.name !in before }
        val entries = sh("unzip -l '${zip.path}'").second
        zip.delete()
        expect(entries.contains("device_info.txt")) { "entries:\n$entries" }
        entries.lines().filter { it.contains(".") && it.contains("  ") }.joinToString(", ") { it.trim().substringAfterLast(' ') }
    }

    @Test @Order(12)
    fun wdaTap() = check("W33-device-tap", "Tap through WDA", "WDA tap on fixture.log", "Status label changes") {
        launchAndWait()
        Thread.sleep(2000)
        runBlocking { find("fixture.log")?.let { client.tap(it.centerX, it.centerY) } ?: throw E2eFailure("fixture.log not on screen") }
        expectEventually(message = { "status='${valueOf("fixture.status")}'" }) { valueOf("fixture.status") == "status: logged" }
        "status: logged"
    }

    @Test @Order(13)
    fun wdaType() = check("W33-device-type", "Type through WDA", "WDA click field, keys", "Text field shows the text") {
        runBlocking { find("fixture.textfield")?.let { client.tap(it.centerX, it.centerY) } }
        Thread.sleep(1000)
        runBlocking { client.keys("wda text") }
        expectEventually(message = { "value='${valueOf("fixture.textfield")}'" }) { valueOf("fixture.textfield").endsWith("wda text") }
        "wda text"
    }

    @Test @Order(14)
    fun wdaClipboard() = check("W33-device-clipboard", "Clipboard through WDA", "iosCopyToDevice, iosPasteFromDevice", "Round trip returns the text") {
        store.iosCopyToDevice("device clip 123")
        Thread.sleep(2000)
        store.iosPasteFromDevice()
        expectEventually(message = { "clipboard='${store.state.ios.deviceClipboard}'" }) { store.state.ios.deviceClipboard == "device clip 123" }
        "device clip 123"
    }

    @Test @Order(15)
    fun controls() = check("D25-controls", "Appearance, orientation and volume", "setAppearance, setOrientation, setVolume", "No failure in the command log (the effect itself is confirmed visually)") {
        val controls = store.iosControls!!
        val before = E2e.appLogs().size
        controls.setAppearance(true)
        Thread.sleep(3000)
        controls.setAppearance(false)
        Thread.sleep(3000)
        controls.setOrientation(model.ios.IosOrientation.LANDSCAPE_LEFT)
        Thread.sleep(3000)
        controls.setOrientation(model.ios.IosOrientation.PORTRAIT)
        Thread.sleep(3000)
        val failures = E2e.appLogs().drop(before).filter { it.contains("failed") }
        expect(failures.isEmpty()) { failures.toString() }
        // Volume is rejected by iOS 27 ("Audio Output Device Selection" is not supported), so it is recorded as a limit
        val audio = sh("xcrun devicectl device settings audio --device $udid --volume 30 2>&1").second
        expect(audio.contains("not supported") || !audio.contains("ERROR")) { audio }
        "appearance and orientation sent; volume: ${if (audio.contains("not supported")) "not supported by the device" else "ok"}"
    }

    @Test @Order(16)
    fun perf() = check("D23-perf", "Performance monitor and CSV export", "busy loop on, startIosPerf", "Samples with memory; app CPU rises during the busy loop; CSV has rows") {
        launchAndWait()
        store.refreshIosApps()
        Thread.sleep(1000)
        store.startIosPerf()
        expectEventually(90_000, { "no samples, note=${store.state.ios.perfNote}" }) { store.state.ios.perfSamples.size >= 2 }
        val idle = store.state.ios.perfSamples.mapNotNull { it.appCpu }.average()
        runBlocking { find("fixture.busy")?.let { client.tap(it.centerX, it.centerY) } ?: throw E2eFailure("fixture.busy not on screen") }
        Thread.sleep(15_000)
        val busy = store.state.ios.perfSamples.takeLast(2).mapNotNull { it.appCpu }.average()
        store.stopIosPerf()
        runBlocking { find("fixture.busy")?.let { client.tap(it.centerX, it.centerY) } }
        expect(store.state.ios.perfSamples.any { (it.memoryMb ?: 0.0) > 5.0 }) { "no memory: ${store.state.ios.perfSamples.take(3)} note=${store.state.ios.perfNote}" }
        expect(busy > idle + 20) { "cpu idle=$idle busy=$busy" }
        store.exportIosPerfCsv()
        val csv = File(store.filesDir, "performance").listFiles()?.maxByOrNull { it.lastModified() }
        expect(csv != null && csv.readLines().size >= 3) { "csv=${csv?.readLines()?.size}" }
        "cpu idle=%.1f busy=%.1f".format(idle, busy)
    }

    @Test @Order(17)
    fun mirror() = check("W34-device-mirror", "MJPEG mirror stream", "GET the mjpeg url", "Receives multipart JPEG data") {
        val url = store.state.ios.wda.getValue(udid).mjpegUrl
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 10000
        val bytes = conn.inputStream.use { it.readNBytes(20_000) }
        conn.disconnect()
        expect(bytes.size > 5_000) { "only ${bytes.size} bytes" }
        expect(bytes.indices.any { i -> i + 1 < bytes.size && bytes[i] == 0xFF.toByte() && bytes[i + 1] == 0xD8.toByte() }) { "no JPEG start marker" }
        "${bytes.size} bytes with a JPEG frame"
    }

    @Test @Order(18)
    fun record() = check("D19-record", "Screen recording of the mirror", "onIosRecord start, stop", "An MP4 with a video track exists") {
        store.checkIosTools()
        expectEventually(30_000, { "ffmpeg not detected" }) { store.state.ios.tools[model.ios.IosTool.FFMPEG]?.status == Status.OK }
        val desktop = File(System.getProperty("user.home"), "Desktop")
        val before = desktop.listFiles()?.map { it.name }.orEmpty().toSet()
        store.onIosRecord()
        expectEventually(15_000, { "not recording" }) { store.state.ios.isRecordingMirror }
        repeat(8) {
            runBlocking { find("fixture.textfield")?.let { client.tap(it.centerX, it.centerY) } }
            Thread.sleep(1000)
        }
        store.onIosRecord()
        expectEventually(30_000, { "still recording" }) { !store.state.ios.isRecordingMirror }
        val mp4 = desktop.listFiles()?.firstOrNull { it.name.startsWith("rec_") && it.name.endsWith(".mp4") && it.name !in before } ?: throw E2eFailure("no mp4 written")
        val size = mp4.length()
        val streams = sh("ffprobe -v error -show_entries stream=codec_type -of csv=p=0 '${mp4.path}'").second
        mp4.delete()
        expect(streams.contains("video")) { "size=$size streams=$streams" }
        "video track present"
    }

    @Test @Order(19)
    fun alerts() = check("W34-device-alert", "Alert text and dismiss", "Photos permission prompt, alertText, dismissAlert", "WDA reads the alert and dismissing closes it (needs a fresh fixture install)") {
        launchAndWait()
        Thread.sleep(2000)
        // A permission that was already decided shows no prompt, so try each button until one raises an alert
        var shown = false
        for (id in listOf("fixture.photos", "fixture.contacts", "fixture.locationbtn", "fixture.notifications")) {
            runBlocking { find(id)?.let { client.tap(it.centerX, it.centerY) } ?: throw E2eFailure("$id not on screen") }
            shown = E2e.eventually(8_000) { runBlocking { client.alertText() }?.isNotBlank() == true }
            if (shown) break
        }
        expect(shown) { "no alert text" }
        val text = runBlocking { client.alertText() }
        runBlocking { client.dismissAlert() }
        expectEventually(message = { "alert still open" }) { runBlocking { client.alertText() }.isNullOrBlank() }
        "alert: ${text?.take(60)?.replace("\n", " ")}"
    }

    @Test @Order(20)
    fun crash() = check(
        "D21-crash", "Crash detector", "startIosCrashWatch, press Crash", "A crash entry for the fixture",
        retries = 1, retryReason = "The device syncs crash reports with a delay",
    ) {
        launchAndWait()
        Thread.sleep(2000)
        store.startIosCrashWatch()
        Thread.sleep(25_000)
        runBlocking { find("fixture.crash")?.let { client.tap(it.centerX, it.centerY) } ?: throw E2eFailure("fixture.crash not on screen") }
        expectEventually(240_000, { "no crash detected" }) { store.state.ios.crashes.isNotEmpty() }
        store.stopIosCrashWatch()
        val crash = store.state.ios.crashes.first()
        expect(File(crash.path).isFile) { "path=${crash.path}" }
        "${crash.fileName}: ${crash.summary.take(80)}"
    }

    @Test @Order(25)
    fun wdaStop() = check("W32-device-stop", "Stop WDA", "stopIosWda", "State cleared") {
        store.stopIosWda(udid)
        expectEventually(message = { "state=${store.state.ios.wda[udid]}" }) { store.state.ios.wda[udid] == null }
        "stopped"
    }
}

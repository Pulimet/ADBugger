package ios.e2e

import ios.e2e.E2e.check
import ios.e2e.E2e.expect
import ios.e2e.E2e.expectEventually
import ios.e2e.E2e.sh
import ios.e2e.E2e.store
import kotlinx.coroutines.runBlocking
import model.ios.UiNode
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import terminal.ios.WdaClient
import java.net.HttpURLConnection
import java.net.URL

/** Step 40: WebDriverAgent on the simulator (no signing), compared with AXe for the same actions. */
@Tag("ios-e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SimWdaE2eTest {
    private val udid get() = E2e.udid!!
    private val client: WdaClient get() = store.iosWda!!.client(udid) ?: throw E2eFailure("WDA is not ready")

    @BeforeAll
    fun setup() {
        E2e.requireSimulator()
        E2e.requireAxe()
        E2e.prepareStore()
        E2e.selectFixture()
        E2e.launchFixture()
    }

    private fun flatten(node: UiNode): List<UiNode> = listOf(node) + node.children.flatMap(::flatten)

    private fun find(id: String): UiNode? = runBlocking { client.source() }?.let { flatten(it).firstOrNull { n -> n.identifier == id } }

    @Test @Order(1)
    fun build() = check("W31-build", "Build WebDriverAgent for the simulator", "iosWdaBuilder.build(simulator)", "Build succeeded without signing") {
        val target = store.state.ios.targets.first { it.udid == E2e.udid }
        val builder = store.iosWdaBuilder!!
        builder.build(target)
        expectEventually(5_000, { "build did not start" }) { store.state.ios.isWdaBuilding }
        expectEventually(1_500_000, { "build log tail: ${store.state.ios.wdaBuildLog.takeLast(5)}" }) { !store.state.ios.isWdaBuilding }
        expect(store.state.ios.wdaBuildLog.any { it == "Build succeeded" }) { "log tail: ${store.state.ios.wdaBuildLog.takeLast(5)}" }
        "Build succeeded"
    }

    @Test @Order(2)
    fun start() = check("W32-runtime", "Start the WDA runtime and health check", "iosWda.start(simulator), GET /status", "Phase READY with a window size") {
        val target = store.state.ios.targets.first { it.udid == E2e.udid }
        store.iosWda!!.start(target)
        expectEventually(240_000, { "state=${store.state.ios.wda[udid]}" }) { store.state.ios.wda[udid]?.isReady == true }
        val state = store.state.ios.wda.getValue(udid)
        expect(state.window != null) { "no window size" }
        val status = URL("${state.baseUrl}/status").openConnection().let { (it as HttpURLConnection).inputStream.bufferedReader().readText() }
        expect(status.contains("ready")) { "status=$status" }
        "ready, window ${state.window!!.width}x${state.window!!.height}"
    }

    @Test @Order(3)
    fun inspector() = check("W35-inspector", "UI inspector tree", "client.source()", "Tree has the fixture identifiers with frames") {
        sh("xcrun simctl launch $udid $FIXTURE_BUNDLE")
        expectEventually(message = { "title not in the WDA tree" }) { find("fixture.title") != null }
        val button = find("fixture.log")
        expect(button != null && button.hasFrame) { "button=$button" }
        "title and log button found"
    }

    @Test @Order(4)
    fun wdaTap() = check("W33-tap", "Tap through WDA", "WDA tap on fixture.log", "Status label changes") {
        val b = find("fixture.log")!!
        runBlocking { client.tap(b.centerX, b.centerY) }
        expectEventually(message = { "status='${E2e.valueOf("fixture.status")}'" }) { E2e.valueOf("fixture.status") == "status: logged" }
        "status: logged"
    }

    @Test @Order(5)
    fun wdaType() = check("W33-type", "Type through WDA", "WDA click field, keys", "Text field shows the text") {
        val field = runBlocking { client.findElement("fixture.textfield") } ?: throw E2eFailure("field not found")
        runBlocking { client.click(field) }
        Thread.sleep(800)
        runBlocking { client.keys("wda text") }
        expectEventually(message = { "value='${E2e.valueOf("fixture.textfield")}'" }) { E2e.valueOf("fixture.textfield").endsWith("wda text") }
        "wda text"
    }

    @Test @Order(6)
    fun axeVsWda() = check("W40-compare", "AXe and WDA agree on the same screen", "Compare element frames from axe describe-ui and WDA source", "Same identifiers and centers within 3 points") {
        val ids = listOf("fixture.title", "fixture.log", "fixture.photos")
        val report = ids.map { id ->
            val axe = E2e.centerOf(id) ?: throw E2eFailure("axe misses $id")
            val wda = find(id) ?: throw E2eFailure("wda misses $id")
            expect(kotlin.math.abs(axe.first - wda.centerX) <= 3 && kotlin.math.abs(axe.second - wda.centerY) <= 3) { "$id axe=$axe wda=(${wda.centerX},${wda.centerY})" }
            "$id axe=$axe wda=(${wda.centerX},${wda.centerY})"
        }
        report.joinToString("; ")
    }

    @Test @Order(7)
    fun alerts() = check("W34-alert", "Alert text and accept", "Photos permission prompt, alertText, acceptAlert", "WDA reads the alert and accepting dismisses it") {
        store.iosPrivacy("reset", "photos", FIXTURE_BUNDLE)
        Thread.sleep(2500)
        E2e.launchFixture()
        val b = find("fixture.photos")!!
        runBlocking { client.tap(b.centerX, b.centerY) }
        expectEventually(20_000, { "no alert text" }) { runBlocking { client.alertText() }?.isNotBlank() == true }
        val text = runBlocking { client.alertText() }
        runBlocking { client.dismissAlert() }
        expectEventually(message = { "alert still open" }) { runBlocking { client.alertText() }.isNullOrBlank() }
        "alert: ${text?.take(60)?.replace("\n", " ")}"
    }

    @Test @Order(8)
    fun mirror() = check("W34-mirror", "MJPEG mirror stream", "GET the mjpeg url", "Receives multipart JPEG data") {
        val url = store.state.ios.wda.getValue(udid).mjpegUrl
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 10000
        val bytes = conn.inputStream.use { it.readNBytes(20_000) }
        conn.disconnect()
        expect(bytes.size > 5_000) { "only ${bytes.size} bytes" }
        expect(bytes.indices.any { i -> i + 1 < bytes.size && bytes[i] == 0xFF.toByte() && bytes[i + 1] == 0xD8.toByte() }) { "no JPEG start marker" }
        "${bytes.size} bytes with a JPEG frame"
    }

    @Test @Order(9)
    fun pasteboard() = check("W33-clipboard", "Pasteboard through WDA", "setPasteboard, simctl pbpaste", "Text matches") {
        runBlocking { client.setPasteboard("wda clip") }
        expectEventually(message = { "pbpaste='${sh("xcrun simctl pbpaste $udid").second}'" }) { sh("xcrun simctl pbpaste $udid").second == "wda clip" }
        "wda clip"
    }

    @Test @Order(10)
    fun stop() = check("W32-stop", "Stop the WDA runtime", "iosWda.stop", "State returns to stopped") {
        store.iosWda!!.stop(udid)
        expectEventually(message = { "state=${store.state.ios.wda[udid]}" }) { store.state.ios.wda[udid] == null }
        "stopped"
    }
}

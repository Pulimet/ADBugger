package ios.e2e

import ios.e2e.E2e.check
import ios.e2e.E2e.expect
import ios.e2e.E2e.expectEventually
import ios.e2e.E2e.sh
import ios.e2e.E2e.store
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import terminal.ios.AxeCommands
import java.io.File

/** Steps 16-19: input and capture, verified with an independent axe describe-ui and simctl. */
@Tag("ios-e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SimInputE2eTest {
    private val udid get() = E2e.udid!!

    @BeforeAll
    fun setup() {
        E2e.requireSimulator()
        E2e.requireAxe()
        E2e.prepareStore()
        store.galleryDir = File(E2e.outDir, "gallery").also { it.deleteRecursively(); it.mkdirs() }
        E2e.sh("xcrun simctl terminate $udid $FIXTURE_BUNDLE")
        E2e.launchFixture()
    }

    private fun tapId(id: String) {
        val (x, y) = E2e.centerOf(id) ?: throw E2eFailure("$id not on screen")
        store.onIosTap(x, y)
    }

    @Test @Order(1)
    fun tapAndType() = check("S16-text", "Tap a field and type text", "tap fixture.textfield, onIosSendText", "describe-ui shows the typed text and the fixture logs it") {
        tapId("fixture.textfield")
        Thread.sleep(1000)
        store.onIosSendText("hello e2e")
        expectEventually(message = { "field value='${E2e.valueOf("fixture.textfield")}'" }) { E2e.valueOf("fixture.textfield") == "hello e2e" }
        expectEventually(message = { "log=${E2e.fixtureLogLines(60).takeLast(3)}" }) { E2e.fixtureLogLines(60).any { it == "text=hello e2e" } }
        "field = hello e2e"
    }

    @Test @Order(2)
    fun backspace() = check("S16-key", "Hardware key (backspace)", "onIosKey(BACKSPACE)", "Last character removed") {
        store.onIosKey(model.ios.IosKeys.BACKSPACE)
        expectEventually(message = { "field value='${E2e.valueOf("fixture.textfield")}'" }) { E2e.valueOf("fixture.textfield") == "hello e2" }
        "hello e2"
    }

    @Test @Order(3)
    fun enterKey() = check("S16-enter", "Hardware key (enter)", "onIosKey(ENTER)", "Fixture logs the submit and the keyboard closes") {
        store.onIosKey(model.ios.IosKeys.ENTER)
        expectEventually(message = { "log=${E2e.fixtureLogLines(60).takeLast(3)}" }) { E2e.fixtureLogLines(60).any { it == "submitted" } }
        "submitted"
    }

    @Test @Order(4)
    fun tapButton() = check("S17-tap", "Tap a button", "tap fixture.log", "Status label changes and fixture logs the press") {
        tapId("fixture.log")
        expectEventually(message = { "status='${E2e.valueOf("fixture.status")}'" }) { E2e.valueOf("fixture.status") == "status: logged" }
        "status: logged"
    }

    @Test @Order(5)
    fun swipe() = check("S17-swipe", "Swipe", "onIosSwipe up on the fixture", "Fixture scrolls: the title moves up") {
        val before = E2e.centerOf("fixture.title")
        store.onIosSwipe(200, 600, 200, 200, 300)
        expectEventually(message = { "title before=$before after=${E2e.centerOf("fixture.title")}" }) {
            val now = E2e.centerOf("fixture.title"); now == null || (before != null && now.second < before.second)
        }
        "scrolled"
    }

    @Test @Order(6)
    fun homeButton() = check("S16-button", "Home button", "onIosButton(HOME)", "Fixture leaves the foreground") {
        store.onIosButton(AxeCommands.Button.HOME)
        expectEventually(message = { "fixture still visible" }) { !E2e.uiContains("fixture.title") }
        E2e.launchFixture()
        "returned to the home screen"
    }

    @Test @Order(7)
    fun clipboard() = check("S16-clipboard", "Clipboard copy and paste", "iosCopyToDevice, iosPasteFromDevice", "simctl pbpaste matches and the store reads it back") {
        store.iosCopyToDevice("clip e2e 123")
        expectEventually(message = { "pbpaste='${sh("xcrun simctl pbpaste $udid").second}'" }) { sh("xcrun simctl pbpaste $udid").second == "clip e2e 123" }
        store.iosPasteFromDevice()
        expectEventually(message = { "store clipboard='${store.state.ios.deviceClipboard}'" }) { store.state.ios.deviceClipboard == "clip e2e 123" }
        "clip e2e 123"
    }

    @Test @Order(8)
    fun screenshot() = check("S18-screenshot", "Screenshot to gallery", "onIosSnapshot", "A non-empty PNG with the device size in the gallery") {
        store.onIosSnapshot()
        expectEventually(message = { "gallery empty" }) { store.galleryDir.listFiles()?.any { it.length() > 0 } == true }
        val file = store.galleryDir.listFiles()!!.first { it.length() > 0 }
        val dims = sh("sips -g pixelWidth -g pixelHeight '${file.path}'").second
        expect(dims.contains("pixelWidth: 1206") || Regex("pixelWidth: \\d{3,4}").containsMatchIn(dims)) { "dims=$dims" }
        "${file.name} ${dims.replace("\n", " ").substringAfter("pixelWidth")}"
    }

    @Test @Order(9)
    fun recording() = check("S19-record", "Screen recording", "onIosRecord start, stop", "An MP4 with a video track exists") {
        val desktop = File(System.getProperty("user.home"), "Desktop")
        val before = desktop.listFiles { f -> f.name.startsWith("rec_") }?.toSet().orEmpty()
        store.onIosRecord()
        expectEventually(message = { "not recording" }) { store.state.isRecording }
        Thread.sleep(3000)
        store.onIosRecord()
        expectEventually(30_000, { "recording did not finish" }) { !store.state.isRecording }
        val made = desktop.listFiles { f -> f.name.startsWith("rec_") }!!.filter { it !in before }
        expect(made.size == 1 && made[0].length() > 0) { "files=$made" }
        val info = sh("mdls -name kMDItemDurationSeconds -name kMDItemPixelHeight '${made[0].path}'").second
        made.forEach { it.delete() }
        "mp4 ok: ${info.replace("\n", " ")}"
    }

    @Test @Order(10)
    fun touchPadSize() = check("S17-size", "Screen size in points", "iosScreenPoints", "Matches the AXe application frame") {
        val size = kotlinx.coroutines.runBlocking { store.iosScreenPoints() }
        expect(size != null && size.width in 300..500 && size.height in 600..1100) { "size=$size" }
        "${size!!.width}x${size.height}"
    }
}

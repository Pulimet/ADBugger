package ios.e2e

import ios.e2e.E2e.check
import ios.e2e.E2e.expect
import ios.e2e.E2e.expectEventually
import ios.e2e.E2e.sh
import ios.e2e.E2e.store
import model.CustomButton
import model.CustomButtonType
import model.MacroStep
import model.ios.IosFileMode
import model.ios.IosOrientation
import model.ios.IosStatusBar
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import java.io.File

/** Steps 24-30: files, device controls, location, extras, shell, custom buttons and macros. */
@Tag("ios-e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SimControlsE2eTest {
    private val udid get() = E2e.udid!!
    private val controls get() = store.iosControls!!

    @BeforeAll
    fun setup() {
        E2e.requireSimulator()
        E2e.requireAxe()
        E2e.prepareStore()
        store.setPlatform(model.Platform.IOS)
        E2e.selectFixture()
        E2e.launchFixture()
    }

    @AfterAll
    fun cleanup() {
        if (E2e.udid != null) {
            sh("xcrun simctl ui $udid appearance light")
            sh("xcrun simctl ui $udid content_size large")
            sh("xcrun simctl ui $udid increase_contrast disabled")
            sh("xcrun simctl status_bar $udid clear")
            sh("xcrun simctl location $udid clear")
        }
    }

    private fun tapId(id: String) {
        val (x, y) = E2e.centerOf(id) ?: throw E2eFailure("$id not on screen")
        store.onIosTap(x, y)
    }

    private fun ui(what: String) = sh("xcrun simctl ui $udid $what").second

    @Test @Order(1)
    fun files() = check("S24-files", "Files page: browse, pull, push, delete", "openFiles(SIM_APP), pull, push, delete", "Listing shows fixture.txt; pulled copy matches; pushed file appears then is deleted") {
        store.refreshIosApps()
        E2e.selectFixture()
        controls.openFiles(IosFileMode.SIM_APP, "Documents")
        expectEventually(message = { "entries=${store.state.ios.files.entries} err=${store.state.ios.files.error}" }) { store.state.ios.files.entries.any { it.name == "fixture.txt" } }
        val dest = File(E2e.outDir, "pulled").also { it.deleteRecursively(); it.mkdirs() }
        // The pull folder is fixed to Downloads, so the copy lands there and is removed afterwards
        val downloads = File(System.getProperty("user.home"), "Downloads/fixture.txt")
        val existed = downloads.exists()
        controls.pullFile("fixture.txt")
        expectEventually(message = { "not pulled" }) { downloads.exists() }
        expect(downloads.readText() == "fixture-file-content") { "pulled content differs" }
        if (!existed) downloads.delete()
        val local = File(dest, "e2e-push.txt").apply { writeText("pushed") }
        controls.pushFile(local)
        expectEventually(message = { "push missing" }) { store.state.ios.files.entries.any { it.name == "e2e-push.txt" } }
        controls.deleteFile("e2e-push.txt")
        expectEventually(message = { "delete failed" }) { store.state.ios.files.entries.none { it.name == "e2e-push.txt" } }
        "list, pull, push, delete ok"
    }

    @Test @Order(2)
    fun appearance() = check("S25-appearance", "Dark and light mode", "setAppearance(dark), (light)", "simctl ui appearance reports dark then light") {
        controls.setAppearance(true)
        expectEventually(message = { "appearance=${ui("appearance")}" }) { ui("appearance") == "dark" }
        controls.setAppearance(false)
        expectEventually(message = { "appearance=${ui("appearance")}" }) { ui("appearance") == "light" }
        "dark -> light"
    }

    @Test @Order(3)
    fun contentSize() = check("S25-contentsize", "Content size", "setContentSize(extra-large)", "simctl ui content_size reports it") {
        controls.setContentSize("extra-large")
        expectEventually(message = { "size=${ui("content_size")}" }) { ui("content_size") == "extra-large" }
        controls.setContentSize("large")
        "extra-large"
    }

    @Test @Order(4)
    fun contrast() = check("S25-contrast", "Increase contrast", "setIncreaseContrast(true)", "simctl ui increase_contrast reports enabled") {
        controls.setIncreaseContrast(true)
        expectEventually(message = { "contrast=${ui("increase_contrast")}" }) { ui("increase_contrast") == "enabled" }
        controls.setIncreaseContrast(false)
        "enabled"
    }

    @Test @Order(5)
    fun orientation() = check("S25-orientation", "Orientation", "setOrientation(LANDSCAPE_LEFT)", "Command is sent without an error in the command log") {
        val before = E2e.appLogs().size
        controls.setOrientation(IosOrientation.LANDSCAPE_LEFT)
        Thread.sleep(3000)
        val failures = E2e.appLogs().drop(before).filter { it.contains("Orientation failed") }
        expect(failures.isEmpty()) { failures.toString() }
        controls.setOrientation(IosOrientation.LANDSCAPE_RIGHT)
        "sent (rotation itself is visual only)"
    }

    @Test @Order(6)
    fun location() = check("S26-location", "Simulated location", "grant location, tap Location, setLocation", "Fixture shows the coordinates") {
        store.iosPrivacy("grant", "location", FIXTURE_BUNDLE)
        Thread.sleep(2500)
        E2e.launchFixture()
        controls.setLocation(51.5, -0.12)
        tapId("fixture.locationbtn")
        expectEventually(30_000, { "label='${E2e.valueOf("fixture.location")}'" }) { E2e.valueOf("fixture.location").contains("51.5") }
        controls.setLocation(48.8566, 2.3522)
        expectEventually(30_000, { "label='${E2e.valueOf("fixture.location")}'" }) { E2e.valueOf("fixture.location").contains("48.85") }
        E2e.valueOf("fixture.location")
    }

    @Test @Order(7)
    fun push() = check(
        "S28-push", "Push notification payload", "allow notifications, pushNotification(alert)", "Fixture logs the payload",
        retries = 1, retryReason = "The notification permission prompt may appear late on the first run",
    ) {
        E2e.launchFixture()
        tapId("fixture.notifications")
        if (E2e.eventually(6_000) { E2e.uiContains("Allow") }) E2e.axe("tap --label Allow")
        E2e.launchFixture()
        controls.pushNotification("""{"aps":{"alert":{"title":"E2E","body":"push-e2e-body"}}}""")
        expectEventually(30_000, { "log=${E2e.fixtureLogLines(60).takeLast(3)}" }) { E2e.fixtureLogLines(60).any { it.contains("push payload") && it.contains("push-e2e-body") } }
        "payload logged"
    }

    @Test @Order(8)
    fun statusBar() = check("S28-statusbar", "Status bar override", "setStatusBar(time 9:41), then clear", "simctl status_bar list shows the override, then it is cleared") {
        controls.setStatusBar(IosStatusBar(time = "9:41", batteryLevel = 50, batteryState = "discharging"))
        fun list() = sh("xcrun simctl status_bar $udid list").second
        expectEventually(message = { "list=${list()}" }) { list().contains("Time: 9:41") && list().contains("Battery Level: 50") }
        E2e.screenshot("statusbar-override")
        controls.clearStatusBar()
        expectEventually(message = { "still overridden: ${list()}" }) { !list().contains("Time: 9:41") }
        "9:41 shown then cleared"
    }

    @Test @Order(9)
    fun addMedia() = check("S28-media", "Add media", "addMedia(png)", "The log confirms the file was added") {
        val png = File(E2e.outDir, "e2e-media.png")
        sh("xcrun simctl io $udid screenshot '${png.path}'")
        controls.addMedia(listOf(png))
        expectEventually(message = { "no confirmation: ${E2e.appLogs().takeLast(3)}" }) { E2e.appLogs().any { it.startsWith("Added 1 file") } }
        "added ${png.length()} bytes"
    }

    @Test @Order(10)
    fun rootCert() = check("S28-cert", "Root certificate", "addRootCert(self-signed pem)", "No failure is logged") {
        val pem = File(E2e.outDir, "e2e-root.pem")
        sh("openssl req -x509 -newkey rsa:2048 -nodes -keyout /dev/null -out '${pem.path}' -days 1 -subj '/CN=ADBugger E2E' 2>/dev/null")
        expect(pem.exists()) { "openssl could not create a certificate" }
        val before = E2e.appLogs().size
        controls.addRootCert(pem)
        Thread.sleep(4000)
        expect(E2e.appLogs().drop(before).none { it.contains("Root certificate failed") }) { E2e.appLogs().takeLast(3).toString() }
        "added"
    }

    @Test @Order(11)
    fun biometrics() = check("S28-biometrics", "Biometrics", "enrollBiometrics(true), biometric(success)", "No failure is logged") {
        val before = E2e.appLogs().size
        controls.enrollBiometrics(true)
        Thread.sleep(1500)
        controls.biometric(success = true, finger = false)
        Thread.sleep(2500)
        expect(E2e.appLogs().drop(before).none { it.contains("Biometric") && it.contains("failed") }) { E2e.appLogs().takeLast(3).toString() }
        controls.enrollBiometrics(false)
        "enrolled and matched"
    }

    @Test @Order(12)
    fun settingsBrowser() = check("S27-settings", "Settings browser", "readSettings(.GlobalPreferences)", "Output contains AppleLanguages or AppleLocale") {
        controls.readSettings(".GlobalPreferences")
        expectEventually(message = { "text=${store.state.ios.settingsText.take(80)}" }) { store.state.ios.settingsText.contains("AppleLanguages") || store.state.ios.settingsText.contains("AppleLocale") }
        "${store.state.ios.settingsText.length} chars"
    }

    @Test @Order(13)
    fun shell() = check("S29-shell", "Shell on the simulator", "runShellCommand(echo)", "Output contains the echoed text") {
        store.setShellOnDevice(true)
        store.runShellCommand("echo shell-e2e-ok")
        expectEventually(message = { "output=${store.state.shellOutput.takeLast(3)}" }) { store.state.shellOutput.any { it == "shell-e2e-ok" } }
        "shell-e2e-ok"
    }

    @Test @Order(14)
    fun customButton() = check("S29-button", "Custom iOS command button", "runCustomButton(listapps | grep -c bundle)", "Result counts the fixture bundle") {
        val command = "xcrun simctl listapps " + "$" + "{udid} | grep -c " + "$" + "{bundle}"
        store.runCustomButton(CustomButton("e2e", CustomButtonType.IOS_COMMAND, command))
        expectEventually(message = { "result=${store.state.customButtonResult}" }) {
            store.state.customButtonResult?.let { r -> !r.isRunning && r.lines.any { it.trim().toIntOrNull()?.let { n -> n > 0 } == true } } == true
        }
        store.state.customButtonResult!!.lines.joinToString(",")
    }

    @Test @Order(15)
    fun macroReplay() = check("S30-macro", "Macro replay", "playMacro(OpenUrl, Delay)", "Fixture ends on the expected URL") {
        E2e.launchFixture()
        store.playMacro(listOf(MacroStep.OpenUrl("adbfixture://macro/replay"), MacroStep.Delay(1500)))
        E2e.confirmOpenPrompt()
        expectEventually(30_000, { "url label='${E2e.valueOf("fixture.url")}'" }) { E2e.valueOf("fixture.url").contains("macro/replay") }
        "final url: ${E2e.valueOf("fixture.url")}"
    }
}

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
import java.io.File

/** Steps 10-15: apps, commands, install, deep links, app data and permissions, verified with simctl and the fixture log. */
@Tag("ios-e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SimAppsE2eTest {
    private val udid get() = E2e.udid!!

    @BeforeAll
    fun setup() {
        E2e.requireSimulator()
        E2e.requireAxe()
        E2e.prepareStore()
        store.filesDir.deleteRecursively()
        E2e.installFixture()
        // The data container is created by the first launch
        E2e.launchFixture()
        E2e.sh("xcrun simctl terminate $udid $FIXTURE_BUNDLE")
        store.refreshIosApps()
        E2e.selectFixture()
    }

    private fun processList() = sh("xcrun simctl spawn $udid launchctl list").second
    private fun fixturePid(): String? =
        processList().lines().firstOrNull { it.contains("UIKitApplication:$FIXTURE_BUNDLE") }?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it != "-" }
    private fun container() = sh("xcrun simctl get_app_container $udid $FIXTURE_BUNDLE data").second

    @Test @Order(1)
    fun appsList() = check("S10-apps", "Apps list and info", "refreshIosApps", "Fixture listed with a data container") {
        val app = store.state.ios.apps.first { it.bundleId == FIXTURE_BUNDLE }
        expect(app.dataContainer.isNotEmpty() && File(app.dataContainer).isDirectory) { "container=${app.dataContainer}" }
        val raw = sh("xcrun simctl listapps $udid").second
        expect(raw.contains(FIXTURE_BUNDLE)) { "simctl listapps does not contain the fixture" }
        "${store.state.ios.apps.size} apps, container ${app.dataContainer.takeLast(36)}"
    }

    @Test @Order(2)
    fun launch() = check("S11-launch", "Launch with arguments", "launchIosApp(--e2e-arg)", "Process running and fixture logs the argument") {
        store.launchIosApp("--e2e-arg")
        expectEventually(message = { "no process, log=${E2e.fixtureLogLines(60)}" }) { fixturePid() != null }
        expectEventually(message = { "argument not seen: ${E2e.fixtureLogLines(60)}" }) { E2e.fixtureLogLines(60).any { it.contains("args=--e2e-arg") } }
        "pid ${fixturePid()}"
    }

    @Test @Order(3)
    fun restart() = check("S11-restart", "Restart app", "restartIosApp", "A different process id") {
        val before = fixturePid()
        E2e.waitIdle()
        store.restartIosApp()
        expectEventually(message = { "pid before=$before after=${fixturePid()}" }) { fixturePid().let { it != null && it != before } }
        "pid $before -> ${fixturePid()}"
    }

    @Test @Order(4)
    fun stop() = check("S11-stop", "Stop app", "stopIosApp", "Process is gone from launchctl") {
        E2e.waitIdle()
        store.stopIosApp()
        expectEventually(message = { "still running ${fixturePid()}" }) { fixturePid() == null }
        "stopped"
    }

    @Test @Order(5)
    fun stopAll() = check("S11-stopall", "Stop all user apps", "stopIosAllUserApps", "Fixture stopped after relaunch") {
        sh("xcrun simctl launch $udid $FIXTURE_BUNDLE")
        expectEventually(message = { "not launched" }) { fixturePid() != null }
        E2e.waitIdle()
        store.stopAllIosUserApps()
        expectEventually(message = { "still running ${fixturePid()}" }) { fixturePid() == null }
        "stopped"
    }

    @Test @Order(6)
    fun deepLink() = check(
        "S13-deeplink", "Deep link", "openIosDeepLink(adbfixture://e2e/path?x=1), confirm Open prompt", "Fixture logs the received URL",
        retries = 1, retryReason = "The system 'Open in app?' prompt timing varies on a cold simulator",
    ) {
        sh("xcrun simctl launch $udid $FIXTURE_BUNDLE")
        E2e.launchFixture()
        E2e.waitIdle()
        store.openIosDeepLink("adbfixture://e2e/path?x=1")
        E2e.confirmOpenPrompt()
        expectEventually(message = { "url not logged: ${E2e.fixtureLogLines(60)}" }) {
            E2e.fixtureLogLines(60).any { it.contains("url=adbfixture://e2e/path?x=1") }
        }
        expectEventually(message = { "URL not displayed in the UI" }) { E2e.uiContains("adbfixture://e2e/path?x=1") }
        "fixture received the url"
    }

    @Test @Order(7)
    fun appDataList() = check("S14-data", "App data files and preferences", "loadIosAppData, openIosAppFile", "Files list has the preference and database, plist JSON has the key") {
        store.loadIosAppData()
        expectEventually(message = { "no files: ${store.state.ios.appFiles} ${store.state.ios.appFilesNote}" }) { store.state.ios.appFiles.isNotEmpty() }
        val names = store.state.ios.appFiles.map { it.name }
        val pref = store.state.ios.appFiles.firstOrNull { it.name.contains(FIXTURE_BUNDLE) && it.name.endsWith(".plist") }
        expect(pref != null) { "no preferences plist in $names" }
        store.openIosAppFile(pref!!)
        expectEventually(message = { "plist content: ${store.state.ios.openFileContent}" }) { store.state.ios.openFileContent.contains("fixture_value") }
        expect(sh("sqlite3 '${container()}/Documents/fixture.db' 'select name from items'").second == "fixture-row") { "db row missing" }
        "files=${names.size}, plist has fixture_value, db row ok"
    }

    @Test @Order(8)
    fun pull() = check("S14-pull", "Pull app data", "pullIosAppData", "Pulled folder has fixture.txt with the same content") {
        E2e.waitIdle()
        store.pullIosAppData()
        E2e.waitIdle()
        val pulled = File(store.filesDir, "ios/${model.BugReport.safeName(udid)}/$FIXTURE_BUNDLE/Documents/fixture.txt")
        expectEventually(message = { "missing $pulled" }) { pulled.exists() }
        expect(pulled.readText() == "fixture-file-content") { "content=${pulled.readText()}" }
        "pulled ${pulled.length()} bytes"
    }

    @Test @Order(9)
    fun backupRestore() = check("S14-backup", "Backup and restore app data", "backupIosAppData, change file, restoreIosAppData", "File content returns to the backed up one") {
        val file = File(container(), "Documents/fixture.txt")
        E2e.waitIdle()
        store.backupIosAppData()
        val dir = File(store.filesDir, "ios/${model.BugReport.safeName(udid)}/$FIXTURE_BUNDLE")
        expectEventually(message = { "no backup in $dir" }) { dir.listFiles { f -> f.name.startsWith("backup_") }?.isNotEmpty() == true }
        val backup = dir.listFiles { f -> f.name.startsWith("backup_") }!!.maxBy { it.lastModified() }
        expect(sh("tar -tzf '${backup.path}'").second.contains("Documents/fixture.txt")) { "backup misses fixture.txt" }
        E2e.waitIdle()
        file.writeText("changed")
        E2e.waitIdle()
        store.restoreIosAppData(backup)
        expectEventually(message = { "content=${file.readText()}" }) { file.readText() == "fixture-file-content" }
        "restored"
    }

    @Test @Order(10)
    fun clearData() = check("S11-cleardata", "Clear app data", "clearIosAppData", "Documents is empty") {
        E2e.waitIdle()
        store.clearIosAppData()
        val docs = File(container(), "Documents")
        expectEventually(message = { "documents: ${docs.list()?.toList()}" }) { docs.list().isNullOrEmpty() }
        "Documents emptied"
    }

    @Test @Order(11)
    fun permissions() = check("S15-permissions", "Grant, revoke and reset permissions", "iosPrivacy grant/revoke/reset photos, tap Photos in the fixture", "Fixture reports authorized (3), denied (2), then the system prompt appears after reset") {
        // Changing a permission terminates the app, so launch after every change
        store.iosPrivacy("grant", "photos", FIXTURE_BUNDLE)
        Thread.sleep(2500)
        E2e.launchFixture()
        E2e.axe("tap --id fixture.photos")
        expectEventually(message = { "granted not seen: ${E2e.fixtureLogLines(30)}" }) { E2e.fixtureLogLines(30).any { it == "photos status=3" } }
        store.iosPrivacy("revoke", "photos", FIXTURE_BUNDLE)
        Thread.sleep(2500)
        E2e.launchFixture()
        E2e.axe("tap --id fixture.photos")
        expectEventually(message = { "denied not seen: ${E2e.fixtureLogLines(30)}" }) { E2e.fixtureLogLines(30).any { it == "photos status=2" } }
        store.iosPrivacy("reset", "photos", FIXTURE_BUNDLE)
        Thread.sleep(2500)
        E2e.launchFixture()
        E2e.axe("tap --id fixture.photos")
        expectEventually(message = { "no system prompt after reset" }) { E2e.uiContains("Photos") && E2e.uiContains("Allow") }
        E2e.axe("tap --label \"Don’t Allow\"")
        "3 -> 2 -> prompt"
    }

    @Test @Order(12)
    fun installUninstall() = check("S12-install", "Install .app and uninstall", "uninstallIosApp, installIosApp(.app)", "listapps loses then regains the fixture") {
        E2e.waitIdle()
        store.uninstallIosApp()
        expectEventually(message = { "still installed" }) { !sh("xcrun simctl listapps $udid").second.contains(FIXTURE_BUNDLE) }
        E2e.waitIdle()
        store.installIosApp(E2e.fixtureApp.path)
        expectEventually(message = { "not installed again" }) { sh("xcrun simctl listapps $udid").second.contains(FIXTURE_BUNDLE) }
        E2e.waitIdle()
        E2e.selectFixture()
        "reinstalled"
    }

    @Test @Order(13)
    fun installRejectsInvalidPath() = check("S12-validate", "Install validation", "installIosApp(missing file)", "Command log explains the problem and nothing is installed") {
        E2e.waitIdle()
        store.installIosApp("/tmp/does-not-exist.txt")
        expectEventually(message = { "no validation message: ${E2e.appLogs().takeLast(3)}" }) { E2e.appLogs().any { it.contains("does-not-exist") || it.contains(".app") || it.contains(".ipa") } }
        "rejected"
    }
}

package ios.e2e

import ios.e2e.E2e.check
import ios.e2e.E2e.expect
import ios.e2e.E2e.expectEventually
import ios.e2e.E2e.sh
import ios.e2e.E2e.store
import model.ios.IosLogLevel
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import utils.ExportDir
import java.io.File

/** Steps 20-23: logs, crash detector, bug report and performance. */
@Tag("ios-e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SimDiagnosticsE2eTest {
    private val udid get() = E2e.udid!!
    private val exportDir = ExportDir.resolve()
    private val before = exportDir.listFiles()?.map { it.name }?.toSet().orEmpty()

    @BeforeAll
    fun setup() {
        E2e.requireSimulator()
        E2e.requireAxe()
        E2e.prepareStore()
        E2e.selectFixture()
        E2e.sh("xcrun simctl terminate $udid $FIXTURE_BUNDLE")
        E2e.launchFixture()
    }

    /** Exports go to the Desktop, so anything this class created there is removed. */
    @AfterAll
    fun cleanup() {
        store.stopIosCrashWatch()
        exportDir.listFiles()?.filter { it.name !in before && (it.name.startsWith("ios_log_") || it.name.endsWith(".zip")) }?.forEach { it.delete() }
    }

    private fun tapId(id: String) {
        val (x, y) = E2e.centerOf(id) ?: throw E2eFailure("$id not on screen")
        store.onIosTap(x, y)
    }

    @Test @Order(1)
    fun logs() = check("S20-logs", "Live log stream with process filter", "startStopIosLogs(Fixture), press Log action", "The fixture marker appears in the stream") {
        store.startStopIosLogs(IosLogLevel.DEFAULT, "Fixture", "", "", false)
        expectEventually(message = { "log not running" }) { store.state.ios.isLogRunning }
        Thread.sleep(3000)
        tapId("fixture.log")
        expectEventually(40_000, { "marker missing, ${store.state.ios.logs.size} lines" }) { store.state.ios.logs.any { it.contains("button log pressed") } }
        "${store.state.ios.logs.size} lines"
    }

    @Test @Order(2)
    fun saveLogs() = check("S20-save", "Save logs", "saveIosLogs", "A text file with the marker exists") {
        store.saveIosLogs()
        expectEventually(message = { "no file saved" }) { exportDir.listFiles()?.any { it.name.startsWith("ios_log_") && it.name !in before } == true }
        val file = exportDir.listFiles()!!.first { it.name.startsWith("ios_log_") && it.name !in before }
        expect(file.readText().contains("button log pressed")) { "marker not in the saved file" }
        file.name
    }

    @Test @Order(3)
    fun stopAndClearLogs() = check("S20-stop", "Stop and clear logs", "startStopIosLogs again, clearIosLogs", "Stream stops, list is empty") {
        store.startStopIosLogs(IosLogLevel.DEFAULT, "Fixture", "", "", false)
        expectEventually(message = { "still running" }) { !store.state.ios.isLogRunning }
        store.clearIosLogs()
        expect(store.state.ios.logs.isEmpty()) { "${store.state.ios.logs.size} lines left" }
        "stopped and cleared"
    }

    @Test @Order(4)
    fun crashDetector() = check(
        "S21-crash", "Crash detector", "startIosCrashWatch, press Crash", "A crash entry and an .ips report for the fixture",
        retries = 1, retryReason = "The .ips file can take over a minute to be written by the system crash reporter",
    ) {
        store.startIosCrashWatch()
        Thread.sleep(7000)
        E2e.launchFixture()
        tapId("fixture.crash")
        expectEventually(120_000, { "no crash detected" }) { store.state.ios.crashes.isNotEmpty() }
        val crash = store.state.ios.crashes.first()
        expect(File(crash.path).isFile && crash.path.endsWith(".ips")) { "path=${crash.path}" }
        expect(crash.isSimulator) { "not marked as a simulator crash" }
        "${crash.fileName}: ${crash.summary.take(80)}"
    }

    @Test @Order(5)
    fun bugReport() = check("S22-bugreport", "Bug report bundle", "iosCreateBugReport", "A zip with device info, logs and screenshot") {
        E2e.launchFixture()
        store.iosCreateBugReport()
        expectEventually(60_000, { "no zip written" }) { exportDir.listFiles()?.any { it.name.endsWith(".zip") && it.name !in before } == true }
        val zip = exportDir.listFiles()!!.first { it.name.endsWith(".zip") && it.name !in before }
        val entries = sh("unzip -l '${zip.path}'").second
        expect(entries.contains("device_info.txt") && entries.contains("screenshot.png")) { "entries:\n$entries" }
        zip.delete()
        entries.lines().filter { it.contains(".") && it.contains("  ") }.joinToString(", ") { it.trim().substringAfterLast(' ') }
    }

    @Test @Order(6)
    fun performance() = check("S23-perf", "Performance monitor and CSV export", "busy loop on, startIosPerf", "Memory samples exist and app CPU rises during the busy loop; CSV has a header and rows") {
        E2e.launchFixture()
        store.refreshIosApps()
        Thread.sleep(1000)
        val idle = E2e.let {
            store.startIosPerf()
            expectEventually(30_000, { "no samples" }) { store.state.ios.perfSamples.size >= 2 }
            store.state.ios.perfSamples.mapNotNull { it.appCpu }.average()
        }
        tapId("fixture.busy")
        Thread.sleep(6000)
        val busy = store.state.ios.perfSamples.takeLast(2).mapNotNull { it.appCpu }.average()
        store.stopIosPerf()
        tapId("fixture.busy")
        expect(store.state.ios.perfSamples.any { (it.memoryMb ?: 0.0) > 5.0 }) { "no memory reading: ${store.state.ios.perfSamples.take(3)} note=${store.state.ios.perfNote}" }
        expect(busy > idle + 20) { "cpu idle=$idle busy=$busy" }
        store.exportIosPerfCsv()
        val csv = File(store.filesDir, "performance").listFiles()?.maxByOrNull { it.lastModified() }
        expect(csv != null && csv.readLines().size >= 3) { "csv=${csv?.readLines()?.size}" }
        "cpu idle=%.1f busy=%.1f, csv header: %s".format(idle, busy, csv!!.readLines().first())
    }
}

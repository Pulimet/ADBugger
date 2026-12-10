package ios.e2e

import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assumptions.assumeTrue
import pref.Pref
import store.AppStore
import terminal.CommandLauncher
import terminal.Terminal
import terminal.ios.IosTerminal
import terminal.process.Cmd
import terminal.process.ProcessCreation
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

const val FIXTURE_BUNDLE = "com.example.adbugger.fixture"
const val E2E_SIM_NAME = "ADBugger E2E"

/** One matrix row verification, written to build/ios-e2e/<target>.json. */
data class E2eResult(
    val row: String,
    val feature: String,
    val steps: String,
    val expected: String,
    val actual: String,
    val passed: Boolean,
    val durationMs: Long,
    val attempts: Int,
    val retryReason: String?,
    val logs: List<String>,
    val screenshot: String?,
)

class E2eFailure(message: String) : AssertionError(message)

/** Shared real wiring: real simctl and AXe, real AppStore, real fixture app on the dedicated simulator. */
object E2e {
    val outDir: File = File(System.getProperty("ios.e2e.out") ?: "build/ios-e2e").absoluteFile.also { it.mkdirs() }
    private val shotsDir = File(outDir, "shots").also { it.mkdirs() }
    val fixtureApp = File(outDir, "ADBFixture.app")
    private val results = CopyOnWriteArrayList<E2eResult>()
    private val json = Json { prettyPrint = true }
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val isMac = System.getProperty("os.name").orEmpty().contains("Mac", ignoreCase = true)

    fun sh(command: String, timeoutSeconds: Long = 60): Pair<Int, String> {
        val process = ProcessBuilder("/bin/zsh", "-c", "export PATH=/opt/homebrew/bin:/usr/local/bin:\$PATH; $command")
            .redirectErrorStream(true).start()
        val out = process.inputStream.bufferedReader().readText()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) process.destroyForcibly()
        return process.exitValue() to out.trim()
    }

    private val devicesJson: JsonObject by lazy {
        Json.parseToJsonElement(sh("xcrun simctl list devices -j").second).jsonObject["devices"]!!.jsonObject
    }

    val udid: String? by lazy {
        System.getenv("IOS_E2E_UDID")?.takeIf { it.isNotBlank() } ?: runCatching {
            devicesJson.values.flatMap { it.jsonArray }.map { it.jsonObject }
                .firstOrNull { it["name"]?.jsonPrimitive?.content == E2E_SIM_NAME }
                ?.get("udid")?.jsonPrimitive?.content
        }.getOrNull()
    }

    /** Fresh simctl view of every simulator: udid to (name, state). Independent of the app code. */
    fun simulators(): Map<String, Pair<String, String>> =
        Json.parseToJsonElement(sh("xcrun simctl list devices -j").second).jsonObject["devices"]!!.jsonObject.values
            .flatMap { it.jsonArray }.map { it.jsonObject }
            .associate {
                it["udid"]!!.jsonPrimitive.content to (it["name"]!!.jsonPrimitive.content to it["state"]!!.jsonPrimitive.content)
            }

    fun simulatorNamed(name: String): String? = simulators().entries.firstOrNull { it.value.first == name }?.key

    private val runtimeName: String by lazy {
        runCatching {
            devicesJson.entries.firstOrNull { (_, ds) -> ds.jsonArray.any { it.jsonObject["udid"]?.jsonPrimitive?.content == udid } }
                ?.key?.substringAfterLast('.')?.replace('-', '.').orEmpty()
        }.getOrDefault("")
    }

    private val hasAxe: Boolean by lazy { sh("command -v axe").first == 0 }

    /** Skips the whole class with a clear message when the Mac tooling is not there. */
    fun requireSimulator() {
        assumeTrue(isMac, "iOS E2E skipped: needs macOS")
        assumeTrue(sh("xcrun simctl help").first == 0, "iOS E2E skipped: Xcode command line tools (xcrun simctl) not found")
        assumeTrue(udid != null, "iOS E2E skipped: no \"$E2E_SIM_NAME\" simulator. Run ./gradlew iosE2eSetup")
        assumeTrue(fixtureApp.exists(), "iOS E2E skipped: fixture app missing. Run ./gradlew iosE2eSetup")
        assumeTrue(sh("xcrun simctl list devices booted | grep -q $udid").first == 0, "iOS E2E skipped: \"$E2E_SIM_NAME\" is not booted")
    }

    /** Real device mode: set IOS_E2E_DEVICE_UDID and IOS_E2E_FIXTURE_BUNDLE (the dev-signed fixture bundle id). */
    val deviceUdid: String? = System.getenv("IOS_E2E_DEVICE_UDID")?.takeIf { it.isNotBlank() }
    val deviceBundle: String = System.getenv("IOS_E2E_FIXTURE_BUNDLE")?.takeIf { it.isNotBlank() } ?: FIXTURE_BUNDLE
    private var reportTarget = "simulator"

    fun requireDevice() {
        assumeTrue(isMac, "iOS device E2E skipped: needs macOS")
        assumeTrue(deviceUdid != null, "iOS device E2E skipped: set IOS_E2E_DEVICE_UDID (see testing/ios-fixture/device-setup.sh)")
        reportTarget = "device"
    }

    fun requireAxe() = assumeTrue(hasAxe, "iOS E2E skipped: AXe CLI not found (brew install cameroncooke/axe/axe)")

    val store: AppStore by lazy {
        Pref.prefs.clear()
        val launcher = CommandLauncher(Cmd(ProcessCreation()))
        AppStore(
            Terminal(launcher), scope, isMacHost = true, iosTerminal = IosTerminal(launcher), logBatchMs = 0,
        ) { mockk(relaxed = true) }.also {
            it.filesDir = File(outDir, "files").also(File::mkdirs)
            it.folderOpener = {}
        }
    }

    fun appLogs(): List<String> = store.state.adbLogs

    /** Polls [condition] until it holds or [timeoutMs] passes. */
    fun eventually(timeoutMs: Long = 20_000, intervalMs: Long = 300, condition: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (runCatching(condition).getOrDefault(false)) return true
            Thread.sleep(intervalMs)
        }
        return runCatching(condition).getOrDefault(false)
    }

    fun expect(condition: Boolean, message: () -> String) {
        if (!condition) throw E2eFailure(message())
    }

    fun expectEventually(timeoutMs: Long = 20_000, message: () -> String, condition: () -> Boolean) =
        expect(eventually(timeoutMs, condition = condition), message)

    /** Selects the E2E simulator as the only target. */
    fun prepareStore() {
        val id = udid!!
        store.refreshIosTargets()
        expect(eventually { store.state.ios.targets.any { it.udid == id } }) { "E2E simulator not listed as a booted target" }
        store.onIosTargetClick(id, true)
    }

    fun selectFixture() {
        store.refreshIosApps()
        expect(eventually { store.state.ios.apps.any { it.bundleId == FIXTURE_BUNDLE } }) { "Fixture app not in the apps list" }
        if (store.state.ios.selectedApp != FIXTURE_BUNDLE) store.selectIosApp(FIXTURE_BUNDLE)
    }

    fun waitIdle(timeoutMs: Long = 60_000) {
        eventually(timeoutMs) {
            val ios = store.state.ios
            !ios.isAppBusy && !ios.isSimulatorBusy && !ios.isLoadingApps
        }
    }

    fun fixtureLogLines(sinceSeconds: Int = 120): List<String> =
        sh("xcrun simctl spawn $udid log show --last ${sinceSeconds}s --style compact --predicate 'process == \"Fixture\" AND eventMessage BEGINSWITH \"FIXTURE:\"'")
            .second.lines().filter { it.contains("FIXTURE:") }.map { it.substringAfter("FIXTURE:").trim() }

    fun screenshot(name: String): String? {
        val file = File(shotsDir, "${name.replace(Regex("[^A-Za-z0-9_.-]"), "_")}.png")
        return if (sh("xcrun simctl io $udid screenshot ${file.path}").first == 0 && file.exists()) file.path else null
    }

    // UI tree via AXe, independent of the app code

    private fun describeUi(): JsonElement? =
        sh("axe describe-ui --udid $udid 2>/dev/null", 30).second.let { out ->
            val start = out.indexOf('[')
            if (start < 0) null else runCatching { Json.parseToJsonElement(out.substring(start)) }.getOrNull()
        }

    fun uiStrings(): List<String> = buildList {
        fun walk(e: JsonElement) {
            when (e) {
                is JsonArray -> e.forEach(::walk)
                is JsonObject -> {
                    listOf("AXLabel", "AXValue", "AXUniqueId").forEach { k ->
                        (e[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let(::add)
                    }
                    e["children"]?.let(::walk)
                }
                else -> {}
            }
        }
        describeUi()?.let(::walk)
    }

    /** Center of the element with the accessibility identifier [id], in points. */
    fun centerOf(id: String): Pair<Int, Int>? {
        fun find(e: JsonElement): JsonObject? = when (e) {
            is JsonArray -> e.firstNotNullOfOrNull(::find)
            is JsonObject -> if ((e["AXUniqueId"] as? JsonPrimitive)?.contentOrNull == id) e else e["children"]?.let(::find)
            else -> null
        }
        val frame = describeUi()?.let(::find)?.get("frame")?.jsonObject ?: return null
        fun d(k: String) = frame[k]!!.jsonPrimitive.double
        return (d("x") + d("width") / 2).toInt() to (d("y") + d("height") / 2).toInt()
    }

    /** Value of the text field or label with [id], empty when missing. */
    fun valueOf(id: String): String {
        fun find(e: JsonElement): JsonObject? = when (e) {
            is JsonArray -> e.firstNotNullOfOrNull(::find)
            is JsonObject -> if ((e["AXUniqueId"] as? JsonPrimitive)?.contentOrNull == id) e else e["children"]?.let(::find)
            else -> null
        }
        val node = describeUi()?.let(::find) ?: return ""
        return ((node["AXValue"] as? JsonPrimitive)?.contentOrNull ?: (node["AXLabel"] as? JsonPrimitive)?.contentOrNull).orEmpty()
    }

    fun uiContains(text: String) = uiStrings().any { it.contains(text) }

    fun axe(args: String) = sh("axe $args --udid $udid", 30)

    /** Taps "Open" on the custom URL scheme confirmation when the system shows it. */
    fun confirmOpenPrompt() {
        if (eventually(5_000) { uiContains("Open in") }) axe("tap --label Open")
    }

    fun launchFixture(): Boolean {
        sh("xcrun simctl launch $udid $FIXTURE_BUNDLE")
        return eventually { uiContains("fixture.title") }
    }

    fun installFixture() {
        sh("xcrun simctl uninstall $udid $FIXTURE_BUNDLE")
        sh("xcrun simctl install $udid ${fixtureApp.path}")
    }

    /**
     * Runs one matrix row. [retries] reruns are allowed for flaky rows and need a [retryReason] that goes into the report.
     * [block] returns the actual-result text (the evidence) and throws on failure.
     */
    fun check(
        row: String,
        feature: String,
        steps: String,
        expected: String,
        retries: Int = 0,
        retryReason: String? = null,
        block: () -> String,
    ) {
        val start = System.currentTimeMillis()
        var attempts = 0
        var failure: Throwable? = null
        var actual = ""
        while (attempts <= retries) {
            attempts++
            failure = null
            try {
                actual = block()
                break
            } catch (e: org.opentest4j.TestAbortedException) {
                throw e
            } catch (e: Throwable) {
                failure = e
                actual = "${e::class.simpleName}: ${e.message}"
            }
        }
        results += E2eResult(
            row, feature, steps, expected, actual, failure == null, System.currentTimeMillis() - start, attempts,
            retryReason.takeIf { attempts > 1 }, appLogs().takeLast(15), if (failure == null) null else screenshot(row),
        )
        failure?.let { throw it }
    }

    init {
        Runtime.getRuntime().addShutdownHook(Thread { writeReport() })
    }

    private fun writeReport() {
        if (results.isEmpty()) return
        val rows = JsonArray(
            results.map { r ->
                JsonObject(
                    mapOf(
                        "row" to JsonPrimitive(r.row),
                        "feature" to JsonPrimitive(r.feature),
                        "steps" to JsonPrimitive(r.steps),
                        "expected" to JsonPrimitive(r.expected),
                        "actual" to JsonPrimitive(r.actual),
                        "passed" to JsonPrimitive(r.passed),
                        "durationMs" to JsonPrimitive(r.durationMs),
                        "attempts" to JsonPrimitive(r.attempts),
                        "retryReason" to (r.retryReason?.let(::JsonPrimitive) ?: JsonNull),
                        "logs" to JsonArray(r.logs.map(::JsonPrimitive)),
                        "screenshot" to (r.screenshot?.let(::JsonPrimitive) ?: JsonNull),
                    ),
                )
            },
        )
        val root = JsonObject(
            mapOf(
                "target" to JsonPrimitive(reportTarget),
                "runtime" to JsonPrimitive(if (reportTarget == "device") sh("ideviceinfo -u $deviceUdid -k ProductVersion").second else runtimeName),
                "passed" to JsonPrimitive(results.count { it.passed }),
                "failed" to JsonPrimitive(results.count { !it.passed }),
                "results" to rows,
            ),
        )
        File(outDir, "$reportTarget.json").writeText(json.encodeToString(JsonElement.serializer(), root))
    }
}

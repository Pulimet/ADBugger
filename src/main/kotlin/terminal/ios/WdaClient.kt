package terminal.ios

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import model.ScreenSize
import model.ios.UiNode
import model.ios.UiNodeParser
import model.ios.WdaRequests
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64
import kotlin.math.roundToInt

/** A failed WebDriverAgent call. */
class WdaException(message: String) : Exception(message)

/** Talks to the WebDriverAgent HTTP API of one device through its forwarded port. Every call is echoed to [echo]. */
class WdaClient(
    private val baseUrl: String,
    private val echo: (String) -> Unit = {},
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_S)).build(),
    private val retries: Int = DEFAULT_RETRIES,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    var sessionId: String = ""
        private set

    private suspend fun call(method: String, path: String, body: String? = null, timeoutS: Long = REQUEST_TIMEOUT_S): JsonElement =
        withContext(Dispatchers.IO) {
            val builder = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(timeoutS))
                .header("Content-Type", "application/json")
            val request = when (method) {
                "GET" -> builder.GET().build()
                else -> builder.method(method, HttpRequest.BodyPublishers.ofString(body ?: "{}")).build()
            }
            echo("WDA $method $path")
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            val parsed = runCatching { json.parseToJsonElement(response.body()) }.getOrDefault(JsonNull)
            if (response.statusCode() !in HTTP_OK) {
                throw WdaException(errorMessage(parsed) ?: "HTTP ${response.statusCode()} for $path")
            }
            parsed
        }

    private fun errorMessage(element: JsonElement): String? {
        val value = (element as? JsonObject)?.get("value") as? JsonObject ?: return null
        return (value["message"] as? JsonPrimitive)?.contentOrNull ?: (value["error"] as? JsonPrimitive)?.contentOrNull
    }

    private fun JsonElement.value(): JsonElement = (this as? JsonObject)?.get("value") ?: this

    private suspend fun <T> withRetry(block: suspend () -> T): T {
        var last: Exception? = null
        repeat(retries + 1) { attempt ->
            try {
                return block()
            } catch (e: java.io.IOException) {
                last = e
                if (attempt < retries) delay(RETRY_DELAY_MS)
            }
        }
        throw WdaException(last?.message ?: "WebDriverAgent is not reachable")
    }

    private fun session(path: String): String {
        if (sessionId.isEmpty()) throw WdaException("No WebDriverAgent session")
        return "/session/$sessionId$path"
    }

    /** True when the runner answers /status. */
    suspend fun isUp(): Boolean = runCatching { withRetry { call("GET", "/status", timeoutS = STATUS_TIMEOUT_S) } }.isSuccess

    suspend fun createSession(bundleId: String? = null): String {
        val response = withRetry { call("POST", "/session", WdaRequests.session(bundleId)) }
        val id = ((response as? JsonObject)?.get("sessionId") as? JsonPrimitive)?.contentOrNull
            ?: ((response.value() as? JsonObject)?.get("sessionId") as? JsonPrimitive)?.contentOrNull
            ?: throw WdaException("WebDriverAgent did not return a session")
        sessionId = id
        return id
    }

    /** Size of the screen in points. */
    suspend fun windowSize(): ScreenSize {
        val value = call("GET", session("/window/size")).value() as? JsonObject ?: throw WdaException("No window size")
        val w = (value["width"] as? JsonPrimitive)?.doubleOrNull ?: throw WdaException("No window size")
        val h = (value["height"] as? JsonPrimitive)?.doubleOrNull ?: throw WdaException("No window size")
        return ScreenSize(w.roundToInt(), h.roundToInt())
    }

    /** Pixels per point. */
    suspend fun screenScale(): Double =
        ((call("GET", session("/wda/screen")).value() as? JsonObject)?.get("scale") as? JsonPrimitive)?.doubleOrNull ?: 1.0

    suspend fun keys(text: String) { call("POST", session("/wda/keys"), WdaRequests.keys(text)) }

    suspend fun tap(x: Int, y: Int) { call("POST", session("/wda/tap/0"), WdaRequests.tap(x, y)) }

    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) {
        call("POST", session("/wda/dragfromtoforduration"), WdaRequests.drag(x1, y1, x2, y2, durationMs))
    }

    suspend fun longPress(x: Int, y: Int, durationMs: Int) {
        call("POST", session("/wda/touchAndHold"), WdaRequests.touchAndHold(x, y, durationMs))
    }

    suspend fun pressButton(name: String) { call("POST", session("/wda/pressButton"), WdaRequests.pressButton(name)) }

    suspend fun lock() { call("POST", session("/wda/lock")) }

    suspend fun unlock() { call("POST", session("/wda/unlock")) }

    suspend fun siri(text: String) { call("POST", session("/wda/siri/activate"), WdaRequests.siri(text)) }

    suspend fun setPasteboard(text: String) { call("POST", session("/wda/setPasteboard"), WdaRequests.setPasteboard(text)) }

    suspend fun getPasteboard(): String {
        val encoded = (call("POST", session("/wda/getPasteboard"), WdaRequests.getPasteboard()).value() as? JsonPrimitive)?.contentOrNull.orEmpty()
        return runCatching { String(Base64.getDecoder().decode(encoded)) }.getOrDefault(encoded)
    }

    /** The text of the alert on screen, or null when there is none. */
    suspend fun alertText(): String? = try {
        (call("GET", session("/alert/text")).value() as? JsonPrimitive)?.contentOrNull
    } catch (_: WdaException) {
        null
    }

    suspend fun acceptAlert(button: String? = null) { call("POST", session("/alert/accept"), WdaRequests.alertButton(button)) }

    suspend fun dismissAlert(button: String? = null) { call("POST", session("/alert/dismiss"), WdaRequests.alertButton(button)) }

    suspend fun source(): UiNode? = UiNodeParser.fromWda(call("GET", "/source?format=json", timeoutS = SOURCE_TIMEOUT_S).toString())

    /** The id of the first element whose accessibility id or label matches. */
    suspend fun findElement(text: String): String? {
        for ((using, value) in listOf("accessibility id" to text, "predicate string" to "label CONTAINS[c] '${text.replace("'", "\\'")}'")) {
            val found = try {
                call("POST", session("/element"), WdaRequests.find(using, value)).value() as? JsonObject
            } catch (_: WdaException) {
                null
            }
            val id = found?.values?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull }
            if (id != null) return id
        }
        return null
    }

    suspend fun click(elementId: String) { call("POST", session("/element/$elementId/click")) }

    suspend fun typeInto(elementId: String, text: String) { call("POST", session("/element/$elementId/value"), WdaRequests.elementValue(text)) }

    suspend fun setMirrorQuality(framerate: Int, scalingPercent: Int, quality: Int) {
        call("POST", session("/appium/settings"), WdaRequests.settings(framerate, scalingPercent, quality))
    }

    companion object {
        const val CONNECT_TIMEOUT_S = 3L
        const val REQUEST_TIMEOUT_S = 20L
        const val STATUS_TIMEOUT_S = 3L
        const val SOURCE_TIMEOUT_S = 60L
        const val DEFAULT_RETRIES = 2
        const val RETRY_DELAY_MS = 300L
        private val HTTP_OK = 200..299
    }
}

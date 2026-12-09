package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import model.ScreenSize
import java.io.InputStream
import java.net.ServerSocket
import java.time.Instant
import java.util.Base64
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where a WebDriverAgent runner is in its life. */
enum class WdaPhase { STOPPED, BUILDING, STARTING, READY, ERROR }

/** WebDriverAgent state of one device. */
data class WdaState(
    val phase: WdaPhase = WdaPhase.STOPPED,
    val reason: String = "",
    /** Local ports that forward to the WDA API (8100) and the MJPEG stream (9100). */
    val apiPort: Int = 0,
    val mjpegPort: Int = 0,
    val sessionId: String = "",
    /** Size of the screen in points, read from /window/size. */
    val window: ScreenSize? = null,
    /** Pixels per point. */
    val scale: Double = 1.0,
) {
    val isReady get() = phase == WdaPhase.READY
    val baseUrl get() = "http://127.0.0.1:$apiPort"
    val mjpegUrl get() = "http://127.0.0.1:$mjpegPort"
}

/** Settings that build and run WebDriverAgent. */
data class WdaConfig(
    val teamId: String = "",
    val bundlePrefix: String = "com.adbugger",
    /** An existing WebDriverAgent checkout. Empty clones the pinned tag into the ADBugger folder. */
    val path: String = "",
    val tag: String = WdaDefaults.TAG,
)

object WdaDefaults {
    const val TAG = "v9.15.1"
    const val REPO = "https://github.com/appium/WebDriverAgent.git"
    const val DEVICE_API_PORT = 8100
    const val DEVICE_MJPEG_PORT = 9100
    const val READY_MARKER = "ServerURLHere"
}

/** One signing identity from `security find-identity`. */
data class SigningIdentity(val name: String, val teamId: String)

object WdaParsers {
    private val identity = Regex("""\d+\)\s+[0-9A-F]+\s+"([^"]+)"""")
    private val team = Regex("""\(([A-Z0-9]{10})\)\s*$""")
    private val expiry = Regex("""<key>ExpirationDate</key>\s*<date>([^<]+)</date>""")

    /** Names and team ids of the valid codesigning identities. Duplicates are dropped. */
    fun signingIdentities(lines: List<String>): List<SigningIdentity> = lines.mapNotNull { line ->
        val name = identity.find(line)?.groupValues?.get(1) ?: return@mapNotNull null
        val id = team.find(name)?.groupValues?.get(1) ?: return@mapNotNull null
        SigningIdentity(name, id)
    }.distinctBy { it.teamId }

    /** The expiry of a provisioning profile from the plist that `security cms -D` prints, or null. */
    fun profileExpiry(lines: List<String>): Instant? =
        expiry.find(lines.joinToString("\n"))?.groupValues?.get(1)?.trim()?.let { runCatching { Instant.parse(it) }.getOrNull() }

    /** Whole days until [expiry], negative once it has passed. */
    fun daysLeft(expiry: Instant, now: Instant): Long = Math.floorDiv(java.time.Duration.between(now, expiry).seconds, SECONDS_PER_DAY)

    const val EXPIRY_WARNING_DAYS = 2L
    private const val SECONDS_PER_DAY = 86_400L

    private val developerMode = Regex(""""developerModeStatus"\s*:\s*"([^"]*)"""")

    /** OK when the `devicectl device info details` JSON says Developer Mode is enabled, FAIL when it says otherwise, UNKNOWN when absent. */
    fun developerMode(lines: List<String>): store.Status {
        val value = developerMode.find(lines.joinToString("\n"))?.groupValues?.get(1) ?: return store.Status.UNKNOWN
        return if (value == "enabled") store.Status.OK else store.Status.FAIL
    }

    fun expiryMessage(expiry: Instant?, now: Instant): String {
        if (expiry == null) return "Signing expiry unknown"
        val days = daysLeft(expiry, now)
        return when {
            days < 0 -> "Signing expired, rebuild WebDriverAgent"
            days <= EXPIRY_WARNING_DAYS -> "Signing expires in $days day(s), rebuild soon"
            else -> "Signing valid for $days more day(s)"
        }
    }
}

/** Json bodies of the WebDriverAgent requests. */
object WdaRequests {
    private fun obj(build: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) = buildJsonObject(build).toString()

    private fun seconds(ms: Int) = ms / MS_PER_SECOND.toDouble()

    fun session(bundleId: String? = null) = obj {
        putJsonObject("capabilities") {
            putJsonObject("alwaysMatch") { if (bundleId != null) put("bundleId", bundleId) }
        }
    }

    /** WDA types the characters one by one. */
    fun keys(text: String) = obj { put("value", buildJsonArray { text.codePoints().forEach { add(JsonPrimitive(String(Character.toChars(it)))) } }) }

    fun tap(x: Int, y: Int) = obj { put("x", x); put("y", y) }

    fun drag(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) =
        obj { put("fromX", x1); put("fromY", y1); put("toX", x2); put("toY", y2); put("duration", seconds(durationMs)) }

    fun touchAndHold(x: Int, y: Int, durationMs: Int) = obj { put("x", x); put("y", y); put("duration", seconds(durationMs)) }

    fun pressButton(name: String) = obj { put("name", name) }

    fun siri(text: String) = obj { put("text", text) }

    fun setPasteboard(text: String) =
        obj { put("content", Base64.getEncoder().encodeToString(text.toByteArray())); put("contentType", "plaintext") }

    fun getPasteboard() = obj { put("contentType", "plaintext") }

    fun alertButton(name: String?) = obj { if (name != null) put("name", name) }

    fun find(using: String, value: String) = obj { put("using", using); put("value", value) }

    fun elementValue(text: String) = obj { put("value", buildJsonArray { add(JsonPrimitive(text)) }) }

    fun settings(framerate: Int, scalingPercent: Int, quality: Int) = obj {
        putJsonObject("settings") {
            put("mjpegServerFramerate", framerate)
            put("mjpegScalingFactor", scalingPercent)
            put("mjpegServerScreenshotQuality", quality)
        }
    }

    /** Hardware buttons WebDriverAgent can press. */
    val BUTTONS = listOf("home", "volumeUp", "volumeDown")

    private const val MS_PER_SECOND = 1000
}

/** Keys WebDriverAgent can type, as the characters it expects. Arrow keys have no equivalent. */
object WdaKeys {
    fun forHid(hidCode: Int): String? = when (hidCode) {
        IosKeys.ENTER -> "\n"
        IosKeys.BACKSPACE -> "\b"
        IosKeys.TAB -> "\t"
        IosKeys.SPACE -> " "
        else -> null
    }
}

/** An input a macro recorded as an AXe command, so it can also be sent through WebDriverAgent. */
sealed interface WdaAction {
    data class Type(val text: String) : WdaAction
    data class Button(val name: String) : WdaAction
    data class Key(val hidCode: Int) : WdaAction

    companion object {
        private val type = Regex("""axe type '((?:[^']|'\\'')*)'""")
        private val button = Regex("""axe button ([a-z-]+)""")
        private val key = Regex("""axe key (\d+)""")

        fun fromAxe(command: String): WdaAction? {
            type.find(command)?.let { return Type(it.groupValues[1].replace("'\\''", "'")) }
            button.find(command)?.let { return Button(it.groupValues[1]) }
            key.find(command)?.let { return Key(it.groupValues[1].toInt()) }
            return null
        }
    }
}

/** How input reaches a target. */
enum class IosInputRoute { AXE, WDA, DISABLED }

object IosInputRouting {
    fun route(isSimulator: Boolean, wdaReady: Boolean): IosInputRoute = when {
        isSimulator -> IosInputRoute.AXE
        wdaReady -> IosInputRoute.WDA
        else -> IosInputRoute.DISABLED
    }
}

/** Conversion between screenshot pixels, view coordinates and device points. */
object WdaCoordinates {
    fun pixelsToPoints(px: Int, scale: Double): Int = if (scale <= 0.0) px else (px / scale).roundToInt()

    /** A position on a view that shows the whole screen, as points of the [window]. */
    fun viewToPoints(x: Float, y: Float, viewWidth: Float, viewHeight: Float, window: ScreenSize): Pair<Int, Int> {
        if (viewWidth <= 0f || viewHeight <= 0f) return 0 to 0
        val px = (x / viewWidth * window.width).roundToInt().coerceIn(0, window.width)
        val py = (y / viewHeight * window.height).roundToInt().coerceIn(0, window.height)
        return px to py
    }
}

/** What a pointer gesture on the mirror means. */
sealed interface MirrorGesture {
    data class Tap(val x: Float, val y: Float) : MirrorGesture
    data class Swipe(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val durationMs: Int) : MirrorGesture
    data class LongPress(val x: Float, val y: Float, val durationMs: Int) : MirrorGesture

    companion object {
        const val MOVE_THRESHOLD = 12f
        const val LONG_PRESS_MS = 600L
        private const val MIN_SWIPE_MS = 80L
        private const val MAX_SWIPE_MS = 1500L

        fun classify(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): MirrorGesture {
            val moved = abs(x2 - x1) > MOVE_THRESHOLD || abs(y2 - y1) > MOVE_THRESHOLD
            return when {
                moved -> Swipe(x1, y1, x2, y2, durationMs.coerceIn(MIN_SWIPE_MS, MAX_SWIPE_MS).toInt())
                durationMs >= LONG_PRESS_MS -> LongPress(x1, y1, durationMs.toInt())
                else -> Tap(x1, y1)
            }
        }

        /** A mouse wheel step becomes a swipe from the middle: scrolling down moves the finger up. */
        fun scroll(x: Float, y: Float, deltaY: Float, viewHeight: Float): Swipe {
            val distance = viewHeight * SCROLL_FRACTION * if (deltaY > 0) -1 else 1
            return Swipe(x, y, x, (y + distance).coerceIn(0f, viewHeight), SCROLL_MS)
        }

        private const val SCROLL_FRACTION = 0.25f
        private const val SCROLL_MS = 250
    }
}

/** Presets for the MJPEG stream: frame rate, scaling in percent and JPEG quality. */
enum class MirrorQuality(val framerate: Int, val scaling: Int, val quality: Int) {
    LOW(10, 25, 25),
    MEDIUM(20, 50, 50),
    HIGH(30, 100, 80),
}

/** Reads the frames of a WebDriverAgent MJPEG stream: multipart parts with a Content-Length, or bare JPEGs. */
object MjpegParser {
    private const val MAX_FRAME = 16 * 1024 * 1024

    /** Calls [onFrame] with each JPEG until the stream ends or [onFrame] returns false. */
    fun read(input: InputStream, onFrame: (ByteArray) -> Boolean) {
        while (true) {
            val frame = nextFrame(input) ?: return
            if (!onFrame(frame)) return
        }
    }

    private fun readLine(input: InputStream): String? {
        val out = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.isEmpty()) null else out.toString()
            if (b == '\n'.code) return out.toString().trimEnd('\r')
            out.append(b.toChar())
            if (out.length > MAX_HEADER) return out.toString()
        }
    }

    private fun nextFrame(input: InputStream): ByteArray? {
        var length = -1
        while (true) {
            val line = readLine(input) ?: return null
            if (line.startsWith("Content-Length", ignoreCase = true)) {
                length = line.substringAfter(':').trim().toIntOrNull() ?: -1
            } else if (line.isEmpty() && length >= 0) {
                break
            }
        }
        if (length <= 0 || length > MAX_FRAME) return nextFrame(input)
        val data = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(data, read, length - read)
            if (n < 0) return null
            read += n
        }
        return data
    }

    private const val MAX_HEADER = 4096
}

/** One element of a screen hierarchy, the same shape for WebDriverAgent and AXe. */
data class UiNode(
    val type: String,
    val label: String = "",
    val identifier: String = "",
    val value: String = "",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val width: Double = 0.0,
    val height: Double = 0.0,
    val children: List<UiNode> = emptyList(),
) {
    val hasFrame get() = width > 0 && height > 0
    val centerX get() = (x + width / 2).roundToInt()
    val centerY get() = (y + height / 2).roundToInt()

    /** Short text for lists: type, then the best name. */
    val title: String get() = listOf(type, label.ifEmpty { identifier }.ifEmpty { value }).filter { it.isNotEmpty() }.joinToString("  ")

    fun flatten(depth: Int = 0): List<Pair<Int, UiNode>> = listOf(depth to this) + children.flatMap { it.flatten(depth + 1) }

    fun attributes(): List<Pair<String, String>> = listOf(
        "type" to type, "label" to label, "identifier" to identifier, "value" to value,
        "frame" to "%.0f, %.0f, %.0f x %.0f".format(java.util.Locale.ROOT, x, y, width, height),
    ).filter { it.second.isNotEmpty() }
}

object UiNodeParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** The hierarchy of `GET /source?format=json`, with or without the `value` wrapper. */
    fun fromWda(text: String): UiNode? {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        return wdaNode((root["value"] as? JsonObject) ?: root)
    }

    private fun wdaNode(o: JsonObject): UiNode {
        val rect = o["rect"] as? JsonObject
        return UiNode(
            type = o.str("type").removePrefix("XCUIElementType"),
            label = o.str("label"),
            identifier = o.str("name").ifEmpty { o.str("identifier") },
            value = o.str("value"),
            x = rect.num("x"), y = rect.num("y"), width = rect.num("width"), height = rect.num("height"),
            children = (o["children"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::wdaNode) }.orEmpty(),
        )
    }

    /** The JSON of `axe describe-ui`: an object or a list of root objects. */
    fun fromAxe(lines: List<String>): UiNode? {
        val root = runCatching { json.parseToJsonElement(lines.joinToString("\n")) }.getOrNull() ?: return null
        val nodes = when (root) {
            is JsonArray -> root.mapNotNull { (it as? JsonObject)?.let(::axeNode) }
            is JsonObject -> listOf(axeNode(root))
            else -> return null
        }
        return nodes.singleOrNull() ?: UiNode("Screen", children = nodes).takeIf { nodes.isNotEmpty() }
    }

    private fun axeNode(o: JsonObject): UiNode {
        val frame = o["frame"] as? JsonObject
        return UiNode(
            type = o.str("type").ifEmpty { o.str("role") }.removePrefix("AX"),
            label = o.str("AXLabel").ifEmpty { o.str("label") },
            identifier = o.str("AXUniqueId").ifEmpty { o.str("identifier") },
            value = o.str("AXValue").ifEmpty { o.str("value") },
            x = frame.num("x"), y = frame.num("y"), width = frame.num("width"), height = frame.num("height"),
            children = (o["children"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::axeNode) }.orEmpty(),
        )
    }

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.contentOrNull.orEmpty()

    private fun JsonObject?.num(key: String) = (this?.get(key) as? JsonPrimitive)?.doubleOrNull ?: 0.0
}

/** Finds elements by label, identifier, value or type. One matcher serves the inspector, the macro player and WDA. */
object UiNodeMatcher {
    fun matches(node: UiNode, query: String, includeType: Boolean = true): Boolean {
        val wanted = query.trim()
        if (wanted.isEmpty()) return false
        return listOfNotNull(node.label, node.identifier, node.value, node.type.takeIf { includeType }).any { it.contains(wanted, ignoreCase = true) }
    }

    fun find(root: UiNode, query: String, includeType: Boolean = true): List<UiNode> =
        root.flatten().map { it.second }.filter { matches(it, query, includeType) }

    /** True when an element is named [query]. Macros leave the type out so "Button" does not match every screen. */
    fun contains(root: UiNode?, query: String, includeType: Boolean = false) = root != null && find(root, query, includeType).isNotEmpty()
}

/** Free local ports for the forwards of a device, so several devices work in parallel. */
object WdaPorts {
    /** [count] distinct ports from [pick], which by default asks the system for an unused one. */
    fun free(count: Int, pick: () -> Int = ::systemPort): List<Int> {
        val found = linkedSetOf<Int>()
        var attempts = 0
        while (found.size < count && attempts++ < count * MAX_ATTEMPTS) found += pick()
        return found.toList()
    }

    private fun systemPort() = ServerSocket(0).use { it.localPort }

    private const val MAX_ATTEMPTS = 10
}

package model.ios

import androidx.compose.ui.input.key.Key
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import model.ScreenSize
import kotlin.math.roundToInt

/** USB HID usage codes, which AXe takes for key presses. */
object IosKeys {
    const val ENTER = 40
    const val BACKSPACE = 42
    const val TAB = 43
    const val SPACE = 44
    const val RIGHT = 79
    const val LEFT = 80
    const val DOWN = 81
    const val UP = 82

    /** Letters a-z are 4-29, digits 1-9 are 30-38 and 0 is 39. */
    fun forChar(char: Char): Int? = when (char.lowercaseChar()) {
        in 'a'..'z' -> 4 + (char.lowercaseChar() - 'a')
        in '1'..'9' -> 30 + (char - '1')
        '0' -> 39
        ' ' -> SPACE
        else -> null
    }

    /** The HID code of a computer key that is not a printable character, or null. */
    fun forKey(key: Key): Int? = when (key) {
        Key.Enter, Key.NumPadEnter -> ENTER
        Key.Backspace -> BACKSPACE
        Key.Tab -> TAB
        Key.DirectionUp -> UP
        Key.DirectionDown -> DOWN
        Key.DirectionLeft -> LEFT
        Key.DirectionRight -> RIGHT
        else -> null
    }
}

/** Screen sizes and coordinate conversion. AXe and simctl taps use points, screenshots are in pixels. */
object IosScreen {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Points of the main screen from the `SIMULATOR_MAINSCREEN_*` values (pixels and scale), or null when missing. */
    fun pointsFromEnv(env: List<Pair<String, String>>): ScreenSize? {
        val values = env.toMap()
        val width = values["SIMULATOR_MAINSCREEN_WIDTH"]?.toDoubleOrNull() ?: return null
        val height = values["SIMULATOR_MAINSCREEN_HEIGHT"]?.toDoubleOrNull() ?: return null
        val scale = values["SIMULATOR_MAINSCREEN_SCALE"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        return ScreenSize((width / scale).roundToInt(), (height / scale).roundToInt()).takeIf { it.width > 0 && it.height > 0 }
    }

    /** The size of the first element that has a frame in the `axe describe-ui` JSON, which is the app window. */
    fun pointsFromDescribeUi(lines: List<String>): ScreenSize? {
        val root = runCatching { json.parseToJsonElement(lines.joinToString("\n")) }.getOrNull() ?: return null
        val frame = firstFrame(root) ?: return null
        val width = (frame["width"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val height = (frame["height"] as? JsonPrimitive)?.doubleOrNull ?: return null
        return ScreenSize(width.roundToInt(), height.roundToInt()).takeIf { it.width > 0 && it.height > 0 }
    }

    private fun firstFrame(element: JsonElement): JsonObject? = when (element) {
        is JsonObject -> (element["frame"] as? JsonObject) ?: element.values.firstNotNullOfOrNull(::firstFrame)
        is JsonArray -> element.firstNotNullOfOrNull(::firstFrame)
        else -> null
    }
}

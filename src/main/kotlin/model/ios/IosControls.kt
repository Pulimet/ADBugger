package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Dynamic Type sizes of simctl ui content_size. Real devices take the same names for devicectl --text-size, except the accessibility ones. */
object IosContentSizes {
    val all = listOf(
        "extra-small", "small", "medium", "large", "extra-large", "extra-extra-large", "extra-extra-extra-large",
        "accessibility-medium", "accessibility-large", "accessibility-extra-large",
        "accessibility-extra-extra-large", "accessibility-extra-extra-extra-large",
    )

    fun isAccessibility(size: String) = size.startsWith("accessibility-")

    /** devicectl names the accessibility sizes without the prefix and turns them on with a separate switch. */
    fun deviceSize(size: String) = size.removePrefix("accessibility-")
}

enum class IosOrientation(val label: String, val devicectl: String) {
    PORTRAIT("Portrait", "portrait"),
    UPSIDE_DOWN("Upside down", "portraitUpsideDown"),
    LANDSCAPE_LEFT("Landscape left", "landscapeLeft"),
    LANDSCAPE_RIGHT("Landscape right", "landscapeRight"),
}

/** Presets of the Network Link Conditioner, as named by `pymobiledevice3 developer dvt condition list`. */
enum class IosNetworkPreset(val label: String, val profile: String) {
    EDGE("Edge", "EdgeBest"),
    THREE_G("3G", "3GGood"),
    LTE("LTE", "LTE"),
    WIFI("Wi-Fi", "WiFi"),
    LOSS_100("100% loss", "100PercentLoss"),
    HIGH_LATENCY("High latency DNS", "HighLatencyDNS"),
}

data class IosStatusBar(
    val time: String = "9:41",
    val batteryLevel: Int = 100,
    val batteryState: String = "charged",
    val wifiBars: Int = 3,
    val cellularBars: Int = 4,
    val operatorName: String = "",
) {
    /** The flag and value pairs for `simctl status_bar override`, with values clamped to the ranges simctl accepts. */
    fun overrides(): List<Pair<String, String>> = buildList {
        if (time.isNotBlank()) add("--time" to time.trim())
        add("--batteryLevel" to batteryLevel.coerceIn(0, 100).toString())
        add("--batteryState" to batteryState)
        add("--wifiBars" to wifiBars.coerceIn(0, 3).toString())
        add("--cellularBars" to cellularBars.coerceIn(0, 4).toString())
        if (operatorName.isNotBlank()) add("--operatorName" to operatorName.trim())
    }

    companion object {
        val batteryStates = listOf("charging", "charged", "discharging")
    }
}

/** Checks a push notification payload before it is sent with simctl push. */
object IosPushPayload {
    const val MAX_BYTES = 4096

    val presets = mapOf(
        "Alert" to """{"aps":{"alert":{"title":"Title","body":"Message"},"sound":"default"}}""",
        "Badge" to """{"aps":{"badge":3}}""",
        "Silent" to """{"aps":{"content-available":1}}""",
    )

    /** Null when the payload is valid, otherwise the reason. */
    fun validate(text: String): String? {
        if (text.isBlank()) return "The payload is empty"
        if (text.toByteArray().size > MAX_BYTES) return "The payload is larger than $MAX_BYTES bytes"
        val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return "The payload is not a JSON object"
        return if ("aps" !in root) "The payload needs an \"aps\" key" else null
    }
}

object IosLocationInput {
    /** Waypoints written one `lat,lon` pair per line or separated by spaces. Null when any pair is invalid or fewer than two. */
    fun parseWaypoints(text: String): List<Pair<Double, Double>>? {
        val pairs = text.split('\n', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { token ->
            val parts = token.split(',')
            val lat = parts.getOrNull(0)?.let { model.MockLocations.parseLat(it) }
            val lon = parts.getOrNull(1)?.let { model.MockLocations.parseLon(it) }
            if (parts.size != 2 || lat == null || lon == null) return null
            lat to lon
        }
        return pairs.takeIf { it.size >= 2 }
    }
}

/** Language and region for the simulator. */
object IosLocales {
    val presets = listOf("en_US", "en_GB", "de_DE", "fr_FR", "es_ES", "he_IL", "ja_JP", "zh_CN", "ar_SA")

    /** AppleLanguages takes dashes, AppleLocale underscores. */
    fun language(locale: String) = locale.replace('_', '-')
}

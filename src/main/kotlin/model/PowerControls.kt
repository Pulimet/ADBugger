package model

/** Values and checks for the screen, power and volume controls. */
object PowerControls {
    const val MAX_TIMEOUT_MS = Int.MAX_VALUE
    val stayOnModes = listOf("true", "usb", "ac", "false")
    val timeoutPresets = listOf("15s" to 15_000, "30s" to 30_000, "1m" to 60_000, "10m" to 600_000, "Max" to MAX_TIMEOUT_MS)

    enum class VolumeStream(val label: String, val id: Int) { MEDIA("Media", 3), RING("Ring", 2), ALARM("Alarm", 4) }

    const val MAX_VOLUME = 25

    fun clampVolume(level: Int) = level.coerceIn(0, MAX_VOLUME)

    /** Seconds typed by the user to milliseconds, null when it is not a positive number. */
    fun parseTimeoutSeconds(text: String): Int? =
        text.trim().toLongOrNull()?.takeIf { it > 0 }?.times(1000)?.coerceAtMost(MAX_TIMEOUT_MS.toLong())?.toInt()

    /** `cmd media_session volume --get` prints a line like "volume is 7 in range [0..15]". */
    fun parseVolume(lines: List<String>): Int? =
        lines.firstNotNullOfOrNull { Regex("volume is (\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() }

    fun looksFailed(lines: List<String>) =
        lines.any { it.contains("Error", true) || it.contains("Exception", true) || it.contains("Unknown", true) || it.contains("not found", true) }
}

package model

/** Values and checks for the screen, power and volume controls. */
object PowerControls {
    const val MAX_TIMEOUT_MS = Int.MAX_VALUE
    val stayOnModes = listOf("true", "usb", "ac", "false")
    val timeoutPresets = listOf("15s" to 15_000, "30s" to 30_000, "1m" to 60_000, "10m" to 600_000, "Max" to MAX_TIMEOUT_MS)

    /** Default ranges are typical Android values; the real range is read from the device. */
    enum class VolumeStream(val label: String, val id: Int, val defaultMin: Int, val defaultMax: Int) {
        MEDIA("Media", 3, 0, 15), RING("Ring", 2, 0, 7), ALARM("Alarm", 4, 1, 7)
    }

    data class VolumeInfo(val level: Int, val min: Int, val max: Int)

    fun clampVolume(level: Int, min: Int, max: Int) = level.coerceIn(min, max)

    /** Seconds typed by the user to milliseconds, null when it is not a positive number. */
    fun parseTimeoutSeconds(text: String): Int? =
        text.trim().toLongOrNull()?.takeIf { it > 0 }?.times(1000)?.coerceAtMost(MAX_TIMEOUT_MS.toLong())?.toInt()

    /** `cmd media_session volume --get` prints a line like "volume is 7 in range [0..15]". */
    fun parseVolume(lines: List<String>): VolumeInfo? = lines.firstNotNullOfOrNull {
        Regex("volume is (\\d+) in range \\[(\\d+)\\.\\.(\\d+)]").find(it)?.destructured?.let { (v, lo, hi) ->
            VolumeInfo(v.toInt(), lo.toInt(), hi.toInt())
        }
    }

    fun looksFailed(lines: List<String>) =
        lines.any { it.contains("Error", true) || it.contains("Exception", true) || it.contains("Unknown", true) || it.contains("not found", true) }
}

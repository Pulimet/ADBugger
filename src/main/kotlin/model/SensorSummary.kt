package model

object SensorSummary {
    /** Reads the sensor count and a few names from `dumpsys sensorservice`, which varies a lot by vendor. */
    fun parse(lines: List<String>): String {
        val names = lines.mapNotNull { Regex("^0x[0-9a-fA-F]+\\) ([^|]+?)\\s*\\|").find(it.trim())?.groupValues?.get(1)?.trim() }
        if (names.isEmpty()) return "No sensor list available"
        val shown = names.take(6).joinToString(", ")
        return "${names.size} sensors: $shown" + if (names.size > 6) ", ..." else ""
    }
}

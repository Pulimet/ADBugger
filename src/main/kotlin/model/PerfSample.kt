package model

/** One reading of the performance monitor. A value is null when the device did not report it. */
data class PerfSample(
    val time: Long,
    val cpuTotal: Double? = null,
    val appCpu: Double? = null,
    val memoryMb: Double? = null,
    val jankPercent: Double? = null,
    val batteryLevel: Int? = null,
    val temperature: Double? = null,
) {
    companion object {
        const val MAX_SAMPLES = 120
        const val CSV_HEADER = "time,cpu_total_percent,app_cpu_percent,memory_mb,jank_percent,battery_level,temperature_c"

        private const val CPU = "#cpu"
        private const val MEM = "#mem"
        private const val GFX = "#gfx"
        private const val BAT = "#bat"

        /** One shell script that prints the dumps of every metric, each after a marker line. */
        fun script(packageName: String?): String {
            val pkg = packageName?.takeIf { it.isNotBlank() }
            return buildString {
                append("echo $CPU; dumpsys cpuinfo | head -n 60; ")
                if (pkg != null) {
                    append("echo $MEM; dumpsys meminfo $pkg | grep -E 'TOTAL'; ")
                    append("echo $GFX; dumpsys gfxinfo $pkg | grep -E 'Janky frames|Total frames'; ")
                }
                append("echo $BAT; dumpsys battery")
            }
        }

        private fun sections(lines: List<String>): Map<String, List<String>> {
            val map = mutableMapOf<String, MutableList<String>>()
            var current: MutableList<String>? = null
            for (line in lines) {
                if (line.trim() in listOf(CPU, MEM, GFX, BAT)) current = map.getOrPut(line.trim()) { mutableListOf() }
                else current?.add(line)
            }
            return map
        }

        fun parse(lines: List<String>, packageName: String?, time: Long): PerfSample {
            val s = sections(lines)
            val cpu = s[CPU].orEmpty()
            val total = cpu.firstNotNullOfOrNull { Regex("""([\d.]+)%\s+TOTAL""").find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
            val app = packageName?.takeIf { it.isNotBlank() }?.let { pkg ->
                cpu.filter { it.contains("/$pkg:") }.sumOf { Regex("""([\d.]+)%""").find(it)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0 }
                    .takeIf { v -> cpu.any { it.contains("/$pkg:") } }
            }
            val memKb = s[MEM].orEmpty().firstNotNullOfOrNull { Regex("""^\s*TOTAL(?: PSS:)?\s+(\d+)""").find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
            val gfx = s[GFX].orEmpty()
            val jank = gfx.firstNotNullOfOrNull { Regex("""Janky frames:\s*\d+\s*\(([\d.]+)%\)""").find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
            val bat = s[BAT].orEmpty()
            fun batteryValue(name: String) = bat.firstNotNullOfOrNull { Regex("""^\s*$name:\s*(-?\d+)""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
            return PerfSample(
                time = time,
                cpuTotal = total,
                appCpu = app,
                memoryMb = memKb?.let { it / 1024.0 },
                jankPercent = jank,
                batteryLevel = batteryValue("level"),
                temperature = batteryValue("temperature")?.let { it / 10.0 },
            )
        }

        fun csv(samples: List<PerfSample>): String = (listOf(CSV_HEADER) + samples.map { s ->
            listOf(s.time, s.cpuTotal, s.appCpu, s.memoryMb?.let { "%.1f".format(java.util.Locale.ROOT, it) }, s.jankPercent, s.batteryLevel, s.temperature)
                .joinToString(",") { it?.toString() ?: "" }
        }).joinToString("\n") + "\n"
    }
}

package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PerfSampleTest {
    private val output = listOf(
        "#cpu",
        "Load: 1.2 / 1.1 / 1.0",
        "CPU usage from 5000ms to 0ms ago:",
        "  12% 1234/com.example.app: 8% user + 4% kernel",
        "  3.5% 1250/com.example.app:sync: 2% user + 1.5% kernel",
        "  1.1% 99/system_server: 1% user + 0.1% kernel",
        "27% TOTAL: 15% user + 12% kernel",
        "#mem",
        "        TOTAL PSS:   204800            TOTAL RSS:   300000      TOTAL SWAP PSS:        0",
        "#gfx",
        "Total frames rendered: 200",
        "Janky frames: 10 (5.00%)",
        "#bat",
        "Current Battery Service state:",
        "  level: 81",
        "  temperature: 287",
    )

    @Test
    fun `parses every metric`() {
        val s = PerfSample.parse(output, "com.example.app", 5)
        assertEquals(27.0, s.cpuTotal)
        assertEquals(15.5, s.appCpu)
        assertEquals(200.0, s.memoryMb)
        assertEquals(5.0, s.jankPercent)
        assertEquals(81, s.batteryLevel)
        assertEquals(28.7, s.temperature)
    }

    @Test
    fun `missing metrics stay null and the csv has a row per sample`() {
        val s = PerfSample.parse(listOf("#cpu", "10% TOTAL: 5% user", "#bat", "  level: 50"), null, 7)
        assertNull(s.appCpu)
        assertNull(s.memoryMb)
        assertEquals(10.0, s.cpuTotal)
        val csv = PerfSample.csv(listOf(s)).lines()
        assertEquals(PerfSample.CSV_HEADER, csv[0])
        assertEquals("7,10.0,,,,50,", csv[1])
    }

    @Test
    fun `script only asks for package metrics when a package is selected`() {
        assertEquals(false, PerfSample.script(null).contains("meminfo"))
        assertEquals(true, PerfSample.script("com.example.app").contains("dumpsys meminfo com.example.app"))
    }
}

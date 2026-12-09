package model.ios

import terminal.ios.SimctlCommands
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosDiagnosticsTest {
    @Test
    fun predicateCombinesFiltersAndEscapes() {
        assertNull(IosLogs.predicate(IosLogLevel.DEBUG, "", " ", ""))
        val p = IosLogs.predicate(IosLogLevel.ERROR, "App", "com.x", "say \"hi\"")!!
        assertContains(p, "process == \"App\"")
        assertContains(p, "subsystem == \"com.x\"")
        assertContains(p, "CONTAINS[c] \"say \\\"hi\\\"\"")
        assertContains(p, "messageType == error")
    }

    @Test
    fun severityFromBothFormats() {
        assertEquals(IosLogs.Severity.ERROR, IosLogs.severity("2026-01-01 10:00:00.123 E  App[1:2] boom"))
        assertEquals(IosLogs.Severity.DEBUG, IosLogs.severity("2026-01-01 10:00:00.123 Db App[1:2] x"))
        assertEquals(IosLogs.Severity.WARNING, IosLogs.severity("Jan  1 10:00:00 iPhone App[1] <Warning>: x"))
        assertEquals(IosLogs.Severity.NORMAL, IosLogs.severity("plain"))
    }

    @Test
    fun crashParserReadsHeader() {
        val text = javaClass.getResource("/ios/crash_sample.ips")!!.readText()
        val crash = assertNotNull(IosCrashParser.parse("a.ips", text))
        assertEquals("ExampleApp", crash.app)
        assertEquals("com.example.app", crash.bundleId)
        assertEquals("EXC_CRASH (SIGABRT)", crash.exception)
        assertTrue(crash.isSimulator)
        assertTrue(IosCrashParser.belongsToSimulator(text, "AAAA-1111"))
        assertNull(IosCrashParser.parse("b.ips", "not json"))
    }

    @Test
    fun perfParsers() {
        assertEquals(42, IosPerf.simAppPid(listOf("PID Status Label", "42 0 UIKitApplication:com.example.app[abcd][rb-legacy]"), "com.example.app"))
        assertNull(IosPerf.simAppPid(listOf("-  0 UIKitApplication:com.other[x]"), "com.example.app"))
        assertEquals(12.5 to 2.0, IosPerf.parsePs(listOf("  12.5 2048")))
        val ps = listOf("5.0 /x/CoreSimulator/Devices/U1/data/a", "2.5 /x/CoreSimulator/Devices/U1/data/b", "9.0 /x/CoreSimulator/Devices/U2/data/c")
        assertEquals(7.5, IosPerf.simulatorCpu(ps, "U1"))
        assertNull(IosPerf.simulatorCpu(ps, "U3"))
        val sysmon = listOf("""[{"pid":7,"name":"ExampleApp","cpuUsage":3.5,"memResidentSize":10485760},{"pid":8,"name":"x","cpuUsage":1}]""")
        assertEquals(IosPerf.DeviceReading(3.5, 10.0), IosPerf.parseSysmon(sysmon, "ExampleApp", null))
        assertNull(IosPerf.parseSysmon(sysmon, "Nope", null))
        assertEquals(31.0, IosPerf.parseTemperature(listOf("\"Temperature\": 3100")))
        assertEquals(80, IosPerf.parseBatteryLevel(listOf("BatteryCurrentCapacity" to "80")))
    }

    @Test
    fun bugReportEntries() {
        val target = IosTarget("U1", "iPhone", IosTargetKind.SIMULATOR)
        val entries = IosBugReport.entries(target, listOf("1.0"), List(3000) { "l$it" }, listOf("OS" to "18"))
        assertEquals(setOf("device_info.txt", "app_version.txt", "log.txt", "target.txt"), entries.keys)
        assertContains(String(entries.getValue("log.txt")), "l2999")
        assertTrue("l0" !in String(entries.getValue("log.txt")).lines())
    }

    @Test
    fun commandBuilders() {
        assertContains(SimctlCommands.logStream("U1", "debug", "process == \"A\""), "log stream")
        assertTrue(SimctlCommands.diagnose("/tmp/d").startsWith("echo |"))
    }
}

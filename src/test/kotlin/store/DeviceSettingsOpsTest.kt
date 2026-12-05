package store

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import model.PowerControls
import model.TargetInfo
import pref.Pref
import terminal.Terminal
import terminal.commands.CmdCommands
import terminal.commands.ContentCommands
import terminal.commands.PmCommands
import terminal.commands.SettingsCommands
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceSettingsOpsTest {
    private val terminal = mockk<Terminal>(relaxed = true)
    private val scope = TestScope()
    private lateinit var store: AppStore

    @BeforeTest
    fun setup() {
        Pref.prefs.clear()
        store = AppStore(terminal, scope, logBatchMs = 0) { mockk(relaxed = true) }
    }

    private fun run(block: suspend TestScope.() -> Unit) = scope.runTest {
        block()
        advanceUntilIdle()
    }

    private fun selectTarget() = store.onTargetClick(TargetInfo("S1", "device"), true)

    @Test
    fun `reads need a selected target and report it`() = run {
        var called = false
        store.getSetting("global", "k") { called = true }
        store.loadSettings("global") { called = true }
        store.contentQuery("content://x") { called = true }
        store.readScreenTimeout { called = true }
        store.loadSensorSummary { called = true }
        store.readVolume(PowerControls.VolumeStream.entries.first()) { called = true }
        store.loadNetworkStatus { _, _ -> called = true }
        advanceUntilIdle()
        assertTrue(!called)
        assertTrue(store.state.adbLogs.any { it.contains("Select a target") })
    }

    @Test
    fun `putSetting ignores blank keys and trims others`() = run {
        selectTarget()
        var done = 0
        store.putSetting("global", "  ", "1") { done++ }
        store.putSetting("global", " k ", "1") { done++ }
        advanceUntilIdle()
        assertEquals(1, done)
        coVerify(exactly = 1) { terminal.runShellWithOutput(any(), SettingsCommands.put("global", "k", "1")) }
    }

    @Test
    fun `getSetting joins output lines`() = run {
        selectTarget()
        coEvery { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.get("global", "k")) } returns listOf("a", "b")
        var result = ""
        store.getSetting("global", " k ") { result = it }
        advanceUntilIdle()
        assertEquals("a\nb", result)
    }

    @Test
    fun `contentQuery skips blank uri`() = run {
        selectTarget()
        var called = false
        store.contentQuery("  ") { called = true }
        advanceUntilIdle()
        assertTrue(!called)
    }

    @Test
    fun `readScreenTimeout returns first line or empty`() = run {
        selectTarget()
        coEvery { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.GET_SCREEN_TIMEOUT) } returns listOf("30000")
        var result = ""
        store.readScreenTimeout { result = it }
        advanceUntilIdle()
        assertEquals("30000", result)
    }

    @Test
    fun `setVolume falls back to volume keys when command fails`() = run {
        selectTarget()
        val stream = PowerControls.VolumeStream.entries.first()
        coEvery { terminal.runShellWithOutput(any(), CmdCommands.setVolume(stream.id, 5)) } returns listOf("Error: unknown command")
        store.setVolume(stream, 5, 2, 0, 15)
        advanceUntilIdle()
        coVerify(exactly = 3) { terminal.runShell(any(), any()) }
    }

    @Test
    fun `setVolume does not use keys when command succeeds`() = run {
        selectTarget()
        val stream = PowerControls.VolumeStream.entries.first()
        coEvery { terminal.runShellWithOutput(any(), any()) } returns emptyList()
        store.setVolume(stream, 5, 2, 0, 15)
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.runShell(any(), any()) }
    }

    @Test
    fun `loadComponents requires a package`() = run {
        selectTarget()
        var called = false
        store.loadComponents { called = true }
        advanceUntilIdle()
        assertTrue(!called)
        assertTrue(store.state.adbLogs.any { it.contains("Select a package first") })
    }

    @Test
    fun `telephony logs invalid input instead of running`() = run {
        selectTarget()
        store.telephony(null, "Bad number")
        advanceUntilIdle()
        assertTrue(store.state.adbLogs.any { it.contains("Bad number") })
        coVerify(exactly = 0) { terminal.runShellWithOutput(any(), any()) }
    }

    @Test
    fun `startHotspot validates before running`() = run {
        selectTarget()
        store.startHotspot("", "wpa2", "")
        advanceUntilIdle()
        coVerify(exactly = 0) { terminal.runShellWithOutput(any(), match { it.contains("softap") }) }
        assertTrue(store.state.adbLogs.isNotEmpty())
    }

    @Test
    fun `simple setters run their shell command on the selection`() = run {
        selectTarget()
        store.putSetting("global", "k", "1") { }
        store.deleteSetting("global", "k") { }
        store.setStayAwake("3")
        store.setScreenTimeout(15000)
        store.setCarMode(true)
        store.setDoze(true)
        store.stopHotspot()
        store.startHotspot("Net", "wpa2", "password1")
        store.setSensorBlocked("camera", true)
        store.setSensorBlocked("bogus", true)
        store.telephony("service call phone 1", "invalid")
        store.setComponentEnabled(model.PackageComponent(model.ComponentKind.SERVICE, "p", "p.S"), false)
        advanceUntilIdle()
        coVerify { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.delete("global", "k")) }
        coVerify { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.stayOn("3")) }
        coVerify { terminal.runShellWithOutput(listOf("S1"), CmdCommands.sensorPrivacy("camera", true)!!) }
        coVerify(exactly = 0) { terminal.runShellWithOutput(any(), match { it.contains("bogus") }) }
    }

    @Test
    fun `reads pass parsed output to callbacks`() = run {
        selectTarget()
        coEvery { terminal.runShellWithOutput(listOf("S1"), SettingsCommands.list("global")) } returns listOf("a=1", "b=2")
        coEvery { terminal.runShellWithOutput(listOf("S1"), ContentCommands.query("content://x")) } returns listOf("row")
        var entries = 0
        var rows = emptyList<String>()
        var sensors: String? = null
        var volume: PowerControls.VolumeInfo? = PowerControls.VolumeInfo(-1, 0, 0)
        store.loadSettings("global") { entries = it.size }
        store.contentQuery(" content://x ") { rows = it }
        store.loadSensorSummary { sensors = it }
        store.readVolume(PowerControls.VolumeStream.entries.first()) { volume = it }
        advanceUntilIdle()
        assertEquals(2, entries)
        assertEquals(listOf("row"), rows)
        assertTrue(sensors != null)
        assertEquals(null, volume)
    }

    @Test
    fun `component actions use the selected package`() = run {
        selectTarget()
        store.onPackageClick(model.Package("com.example.app"))
        val dump = listOf("Activity Resolver Table:", "  abc com.example.app/com.example.app.Main filter")
        coEvery { terminal.runShellWithOutput(listOf("S1"), PmCommands.dumpPackage("com.example.app")) } returns dump
        var components = emptyList<model.PackageComponent>()
        store.loadComponents { components = it }
        advanceUntilIdle()
        assertEquals("com.example.app/com.example.app.Main", components.single().flat)
        store.startComponent(components.single())
        store.startComponent(model.PackageComponent(model.ComponentKind.PROVIDER, "p", "p.P"))
        advanceUntilIdle()
        coVerify(exactly = 1) { terminal.runShellWithOutput(any(), match { it.startsWith("am start -n") }) }
    }

    @Test
    fun `loadNetworkStatus builds a summary`() = run {
        selectTarget()
        coEvery { terminal.runShellWithOutput(listOf("S1"), any()) } returns emptyList()
        var summary = ""
        store.loadNetworkStatus { s, _ -> summary = s }
        advanceUntilIdle()
        assertTrue(summary.startsWith("Wi-Fi: "))
        assertTrue(summary.contains("IP: unknown"))
        assertTrue(summary.contains("SIM: "))
    }
}

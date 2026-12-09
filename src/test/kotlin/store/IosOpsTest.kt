package store

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import pref.Pref
import terminal.Terminal
import terminal.ios.IosTerminal
import terminal.process.CommandResult
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class IosOpsTest {
    private val scope = TestScope()
    private val iosTerminal = mockk<IosTerminal>()
    private lateinit var store: AppStore

    private fun fixture(name: String) = javaClass.getResource("/ios/$name")!!.readText().lines()
    private fun newStore() =
        AppStore(mockk<Terminal>(relaxed = true), scope, isMacHost = true, iosTerminal = iosTerminal, logBatchMs = 0) { mockk(relaxed = true) }

    @BeforeTest
    fun setup() {
        Pref.prefs.clear()
        Pref.prefs.node("iosProfiles").clear()
        coEvery { iosTerminal.listSimulators() } returns CommandResult(0, fixture("simctl_devices.json"))
        coEvery { iosTerminal.listDevices() } returns CommandResult(0, fixture("devicectl_devices.json"))
        store = newStore()
    }

    private fun run(block: suspend TestScope.() -> Unit) = scope.runTest {
        block()
        advanceUntilIdle()
    }

    @Test
    fun `refresh lists booted simulators and reachable devices`() = run {
        store.refreshIosTargets()
        advanceUntilIdle()
        assertEquals(listOf("iPhone 15", "Example iPhone", "Wi-Fi iPad"), store.state.ios.targets.map { it.name })
    }

    @Test
    fun `selection persists and unknown targets are dropped on refresh`() = run {
        store.onIosTargetClick("AAAAAAAA-0000-0000-0000-000000000001", true)
        store.onIosTargetClick("gone", true)
        assertEquals(2, store.state.ios.selected.size)
        store = newStore()
        store.refreshIosTargets()
        advanceUntilIdle()
        assertEquals(listOf("AAAAAAAA-0000-0000-0000-000000000001"), store.state.ios.selected)
    }

    @Test
    fun `resolve returns every target when nothing is selected`() = run {
        store.refreshIosTargets()
        advanceUntilIdle()
        assertEquals(3, store.resolveIosTargets().size)
        store.onIosTargetClick("00000000-0000000000000001", true)
        assertEquals(listOf("Example iPhone"), store.resolveIosTargets().map { it.name })
        store.onIosTargetClick(null, true)
        assertEquals(3, store.resolveIosTargets().size)
    }

    @Test
    fun `profiles are stored separately and applied`() = run {
        store.refreshIosTargets()
        advanceUntilIdle()
        store.onIosTargetClick("00000000-0000000000000001", true)
        assertEquals(true, store.saveIosProfile("Phone"))
        store.onIosTargetClick(null, true)
        store.setPlatform(model.Platform.IOS)
        store.stopIosCrashWatch()
        advanceUntilIdle()
        store.switchToNextProfile()
        assertEquals(listOf("00000000-0000000000000001"), store.state.ios.selected)
        assertEquals(emptyList(), store.state.profiles)
    }
}

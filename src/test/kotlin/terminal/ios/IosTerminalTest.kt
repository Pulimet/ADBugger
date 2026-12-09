package terminal.ios

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import terminal.CommandLauncher
import terminal.process.CommandResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IosTerminalTest {
    private val launcher = mockk<CommandLauncher>()

    @Test
    fun `command builders`() {
        assertEquals("xcrun simctl list devices -j", SimctlCommands.listDevices())
        assertEquals("xcrun devicectl list devices -j -", DevicectlCommands.listDevices())
    }

    @Test
    fun `xcrunAvailable follows the exit code`() = runBlocking {
        coEvery { launcher.runWithStatus("xcrun --version", any()) } returns CommandResult(0, listOf("xcrun version 70."))
        assertTrue(IosTerminal(launcher, isMac = true).xcrunAvailable())
        coEvery { launcher.runWithStatus("xcrun --version", any()) } returns CommandResult(1, emptyList())
        assertFalse(IosTerminal(launcher, isMac = true).xcrunAvailable())
    }

    @Test
    fun `xcrunAvailable is false off macOS without running anything`() = runBlocking {
        assertFalse(IosTerminal(launcher, isMac = false).xcrunAvailable())
        coVerify(exactly = 0) { launcher.runWithStatus(any(), any()) }
    }

    @Test
    fun `list calls send the expected commands`() = runBlocking {
        val ok = CommandResult(0, listOf("{}"))
        coEvery { launcher.runWithStatus(any(), any()) } returns ok
        val terminal = IosTerminal(launcher, isMac = true)
        assertEquals(ok, terminal.listSimulators())
        assertEquals(ok, terminal.listDevices())
        coVerify { launcher.runWithStatus("xcrun simctl list devices -j", any()) }
        coVerify { launcher.runWithStatus("xcrun devicectl list devices -j -", any()) }
    }
}

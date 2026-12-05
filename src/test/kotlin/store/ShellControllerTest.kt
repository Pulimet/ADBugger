package store

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import terminal.Terminal
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ShellControllerTest {
    private val terminal = mockk<Terminal>(relaxed = true)
    private val scope = TestScope()
    private var state = AppStore.AppState()
    private var zshPref: Boolean? = null
    private val controller = ShellController(terminal, scope, { state }, { state = state.it() }, { zshPref = it })

    private fun deviceState(vararg serials: String) {
        state = state.copy(isShellOnDevice = true, selectedTargetsList = serials.toList())
    }

    @Test
    fun `blank command and running shell are ignored`() = scope.runTest {
        controller.runShellCommand("   ")
        assertTrue(state.computerShellHistory.isEmpty())
        state = state.copy(isShellRunning = true)
        controller.runShellCommand("ls")
        assertTrue(state.computerShellHistory.isEmpty())
        coVerify(exactly = 0) { terminal.runShellStreaming(any(), any(), any(), any()) }
    }

    @Test
    fun `clear empties the output and is kept in history`() = scope.runTest {
        controller.appendShellLines(listOf("a", "b"))
        controller.runShellCommand("clear")
        assertTrue(state.computerShellOutput.isEmpty())
        assertEquals(listOf("clear"), state.computerShellHistory)
    }

    @Test
    fun `history moves a repeated command to the end`() = scope.runTest {
        coEvery { terminal.runShellStreaming(any(), any(), any(), any()) } returns 0
        listOf("a", "b", "a").forEach { controller.runShellCommand(it); advanceUntilIdle() }
        assertEquals(listOf("b", "a"), state.computerShellHistory)
    }

    @Test
    fun `computer command streams lines, adopts the persistent dir and reports exit code`() = scope.runTest {
        every { terminal.shellDir } returns "/work"
        coEvery { terminal.runShellStreaming("ls", any(), true, any()) } coAnswers {
            arg<(String) -> Unit>(3)("one")
            2
        }
        controller.runShellCommand(" ls ")
        advanceUntilIdle()
        assertEquals(listOf("$ ls", "one", "[exit code 2]"), state.computerShellOutput)
        assertEquals("/work", state.shellWorkDir)
        assertFalse(state.isShellRunning)
    }

    @Test
    fun `device command needs a target`() = scope.runTest {
        deviceState()
        controller.runShellCommand("ls")
        assertEquals(listOf("$ ls", "Error: select a target first (Devices page)"), state.deviceShellOutput)
        assertFalse(state.isShellRunning)
    }

    @Test
    fun `device command runs in the device dir on all targets`() = scope.runTest {
        deviceState("A", "B")
        coEvery { terminal.runDeviceShellStreaming(any(), any(), any()) } coAnswers {
            arg<(String) -> Unit>(2)("out")
            0
        }
        controller.runShellCommand("ls")
        advanceUntilIdle()
        coVerify { terminal.runDeviceShellStreaming(listOf("A", "B"), "cd '/sdcard' && ls", any()) }
        assertEquals(listOf("$ ls", "out"), state.deviceShellOutput)
    }

    @Test
    fun `device cd updates the dir on success and prints output on failure`() = scope.runTest {
        deviceState("A", "B")
        coEvery { terminal.runDeviceShellStreaming(listOf("A"), "cd '/sdcard' && cd /data && pwd", any()) } coAnswers {
            arg<(String) -> Unit>(2)(" /data ")
            0
        }
        controller.runShellCommand("cd /data")
        advanceUntilIdle()
        assertEquals("/data", state.shellDeviceDir)

        coEvery { terminal.runDeviceShellStreaming(listOf("A"), "cd '/data' && cd nope && pwd", any()) } coAnswers {
            arg<(String) -> Unit>(2)("cd: nope: No such file")
            1
        }
        controller.runShellCommand("cd nope")
        advanceUntilIdle()
        assertEquals("/data", state.shellDeviceDir)
        assertEquals(listOf("cd: nope: No such file", "[exit code 1]"), state.deviceShellOutput.takeLast(2))
    }

    @Test
    fun `bare device cd goes to sdcard`() = scope.runTest {
        deviceState("A")
        controller.runShellCommand("cd")
        advanceUntilIdle()
        coVerify { terminal.runDeviceShellStreaming(listOf("A"), "cd '/sdcard' && cd /sdcard && pwd", any()) }
    }

    @Test
    fun `computer cd changes dir locally without a persistent shell`() = scope.runTest {
        val dir = Files.createTempDirectory("shellcd").toFile().canonicalFile
        val sub = File(dir, "sub").apply { mkdir() }
        every { terminal.usesPersistentShell } returns false
        state = state.copy(shellWorkDir = dir.path)

        controller.runShellCommand("cd sub")
        assertEquals(sub.path, state.shellWorkDir)
        controller.runShellCommand("cd \"${dir.path}\"")
        assertEquals(dir.path, state.shellWorkDir)
        controller.runShellCommand("cd missing")
        assertEquals("cd: no such directory: missing", state.computerShellOutput.last())
        controller.runShellCommand("cd ~")
        assertEquals(File(System.getProperty("user.home")).canonicalPath, state.shellWorkDir)
        coVerify(exactly = 0) { terminal.runShellStreaming(any(), any(), any(), any()) }
        dir.deleteRecursively()
    }

    @Test
    fun `computer cd goes to the shell when it persists`() = scope.runTest {
        every { terminal.usesPersistentShell } returns true
        controller.runShellCommand("cd /")
        advanceUntilIdle()
        coVerify { terminal.runShellStreaming("cd /", any(), any(), any()) }
    }

    @Test
    fun `errors are reported and clear the running flag`() = scope.runTest {
        coEvery { terminal.runShellStreaming(any(), any(), any(), any()) } throws IllegalStateException("boom")
        controller.runShellCommand("x")
        advanceUntilIdle()
        assertEquals("Error: boom", state.computerShellOutput.last())
        assertFalse(state.isShellRunning)
    }

    @Test
    fun `stop cancels the running command`() = scope.runTest {
        val gate = CompletableDeferred<Int>()
        coEvery { terminal.runShellStreaming(any(), any(), any(), any()) } coAnswers { gate.await() }
        controller.runShellCommand("sleep")
        runCurrent()
        assertTrue(state.isShellRunning)
        controller.stopShellCommand()
        advanceUntilIdle()
        assertEquals("[stopped]", state.computerShellOutput.last())
        assertFalse(state.isShellRunning)
    }

    @Test
    fun `output is capped and cleared per side`() = scope.runTest {
        controller.appendShellLines(List(AppStore.MAX_SHELL_LINES + 5) { "$it" })
        assertEquals(AppStore.MAX_SHELL_LINES, state.computerShellOutput.size)
        controller.appendShellLines(listOf("d"), onDevice = true)
        controller.clearShellOutput()
        assertTrue(state.computerShellOutput.isEmpty())
        assertEquals(listOf("d"), state.deviceShellOutput)
        state = state.copy(isShellOnDevice = true)
        controller.clearShellOutput()
        assertTrue(state.deviceShellOutput.isEmpty())
    }

    @Test
    fun `zsh pref and side switch`() = scope.runTest {
        controller.setShellLoadingZsh(false)
        assertEquals(false, zshPref)
        assertFalse(state.isShellLoadingZsh)
        controller.setShellOnDevice(true)
        assertTrue(state.isShellOnDevice)
        state = state.copy(isShellRunning = true)
        controller.setShellOnDevice(false)
        assertTrue(state.isShellOnDevice)
    }
}

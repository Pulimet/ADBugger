package terminal

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import model.TargetInfo
import terminal.process.CommandResult
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShellAndLogTerminalTest {
    private val launcher = mockk<CommandLauncher>(relaxed = true)
    private val logs = mutableListOf<String>()
    private val shell = ShellTerminal(launcher) { logs += it }
    private val logTerminal = LogTerminal(launcher) { logs += it }

    @Test
    fun `runShell delegates to launcher`() = runBlocking {
        shell.runShell(listOf("S1"), "ls")
        coVerify { launcher.runAdbShell(listOf("S1"), "ls") }
    }

    @Test
    fun `parallel and per device runs map results by serial`() = runBlocking {
        coEvery { launcher.runAdbShellCommandWithStatus("A", any()) } returns CommandResult(0, listOf("a"))
        coEvery { launcher.runAdbShellCommandWithStatus("B", any()) } returns CommandResult(1, emptyList(), listOf("e"))
        val parallel = shell.runShellParallel(listOf("A", "B"), "id")
        assertTrue(parallel.getValue("A").isSuccess)
        assertEquals(1, parallel.getValue("B").exitCode)
        val perDevice = shell.runShellPerDevice(mapOf("A" to "x", "B" to "y"))
        assertEquals(setOf("A", "B"), perDevice.keys)
        coVerify { launcher.runAdbShellCommandWithStatus("B", "y") }
    }

    @Test
    fun `script and adb parallel runs use their launcher calls`() = runBlocking {
        coEvery { launcher.runAdbShellScriptWithStatus(any(), any(), any()) } returns CommandResult(0, listOf("ok"))
        coEvery { launcher.runAdbCommandWithStatus(any(), any(), any()) } returns CommandResult(0, listOf("done"))
        assertEquals(listOf("ok"), shell.runScriptPerDevice(mapOf("A" to "echo"), 9).getValue("A").output)
        assertEquals(listOf("done"), shell.runAdbParallel(listOf("A", "B"), "install a.apk").getValue("B").output)
        coVerify { launcher.runAdbShellScriptWithStatus("A", "echo", 9) }
    }

    @Test
    fun `local runs return results and log output`() = runBlocking {
        coEvery { launcher.runWithStatus("pwd", any()) } returns CommandResult(0, listOf("/x"))
        coEvery { launcher.run("ls", any(), any(), any()) } returns listOf("one", "two")
        assertEquals(listOf("/x"), shell.runLocalWithStatus("pwd").output)
        assertEquals(listOf("one", "two"), shell.runLocal("ls"))
    }

    @Test
    fun `runShellWithOutput reports no device and groups by serial`() = runBlocking {
        coEvery { launcher.devicesInfo() } returns emptyList()
        assertEquals(listOf("No device connected"), shell.runShellWithOutput(emptyList(), "ls"))

        coEvery { launcher.runAdbShellCommand(any(), any(), any()) } returns listOf("out")
        assertEquals(listOf("out"), shell.runShellWithOutput(listOf("A"), "ls"))
        assertEquals(listOf("[A]", "out", "[B]", "out"), shell.runShellWithOutput(listOf("A", "B"), "ls"))

        coEvery { launcher.devicesInfo() } returns listOf(TargetInfo("Z", "device"))
        assertEquals(listOf("out"), shell.runShellWithOutput(emptyList(), "ls"))
    }

    @Test
    fun `streaming a device command prefixes serials and keeps first failure`() = runBlocking {
        coEvery { launcher.streamAdbShell("A", any(), any()) } returns 0
        coEvery { launcher.streamAdbShell("B", any(), any()) } returns 3
        coEvery { launcher.streamAdbShell("C", any(), any()) } returns 5
        val lines = mutableListOf<String>()
        assertEquals(3, shell.runDeviceShellStreaming(listOf("A", "B", "C"), "x") { lines += it })
        assertEquals(listOf("[A]", "[B]", "[C]"), lines)
        lines.clear()
        assertEquals(0, shell.runDeviceShellStreaming(listOf("A"), "x") { lines += it })
        assertTrue(lines.isEmpty())
    }

    @Test
    fun `persistent shell keeps directory and can be closed`() = runBlocking {
        if (!shell.usesPersistentShell) return@runBlocking
        val dir = Files.createTempDirectory("shell-term").toFile().canonicalFile
        try {
            assertNull(shell.shellDir)
            val lines = mutableListOf<String>()
            val code = shell.runShellStreaming("echo hi", dir.path, loadZsh = false) { lines += it }
            assertEquals(0, code)
            assertTrue(lines.any { it.contains("hi") })
            assertNotNull(shell.shellDir)
            shell.runShellStreaming("echo again", dir.path, loadZsh = false) { }
            shell.closeShell()
            assertNull(shell.shellDir)
        } finally {
            shell.closeShell()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `openInTerminal launches detached with the command`() = runBlocking {
        val captured = slot<String>()
        coEvery { launcher.runDetached(capture(captured), any()) } returns Unit
        shell.openInTerminal("echo \"hi\"")
        assertTrue(captured.captured.contains("hi"))
    }

    @Test
    fun `logcat commands go through the launcher`() = runBlocking {
        val lines = mutableListOf<String>()
        logTerminal.logcat("S1", "main", "brief", "V", "", { lines += it })
        logTerminal.listenForActivities("S1") { lines += it }
        logTerminal.clearLogcat("S1")
        coVerify(exactly = 2) { launcher.executeAndGetData(any(), any(), any(), any()) }
        coVerify { launcher.runAdbCommand("S1", "logcat -c") }
    }

    @Test
    fun `saveLogcatToDesktop writes a file or returns null on failure`() = runBlocking {
        val dir = Files.createTempDirectory("logcat-save").toFile()
        try {
            coEvery { launcher.runAdbCommandWithStatus("S1", "logcat -d") } returns CommandResult(1, emptyList(), listOf("x"))
            assertNull(logTerminal.saveLogcatToDesktop("S1", dir))
            coEvery { launcher.runAdbCommandWithStatus("S1", "logcat -d") } returns CommandResult(0, listOf("a", "b"))
            val file = logTerminal.saveLogcatToDesktop("S1", dir)
            assertNotNull(file)
            assertEquals("a\nb", file.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `createBugReport builds a zip with collected entries`() = runBlocking {
        val desktop = Files.createTempDirectory("bugreport-out").toFile()
        try {
            coEvery { launcher.runAdbShellCommandWithStatus(any(), any()) } returns CommandResult(1, emptyList())
            coEvery { launcher.runAdbCommandWithStatus(any(), any(), any()) } returns CommandResult(0, listOf("log line"))
            coEvery { launcher.runAdbShellCommand(any(), any(), any()) } returns listOf("versionName=1.0")
            val result = logTerminal.createBugReport("S1", "com.example.app", includeRecording = true, desktop = desktop)
            assertTrue(result.isSuccess, result.lines.toString())
            assertTrue(File(result.output.single()).exists())
            val noPackage = logTerminal.createBugReport("S1", null, includeRecording = false, desktop = desktop)
            assertTrue(noPackage.isSuccess)
        } finally {
            desktop.deleteRecursively()
        }
    }

    @Test
    fun `createBugReport reports failures as a result`() = runBlocking {
        coEvery { launcher.runAdbCommandWithStatus(any(), any(), any()) } throws IllegalStateException("boom")
        val result = logTerminal.createBugReport("S1", null, false, File(Files.createTempDirectory("br").toFile(), "d"))
        assertEquals(-1, result.exitCode)
        assertEquals(listOf("boom"), result.error)
    }
}

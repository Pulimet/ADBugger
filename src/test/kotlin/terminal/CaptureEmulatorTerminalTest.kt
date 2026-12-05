package terminal

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import model.RunEmulatorParams
import model.TargetInfo
import pref.Pref
import terminal.process.Cmd
import terminal.process.CommandResult
import terminal.process.FinishedProcess
import terminal.process.ProcessCreation
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptureEmulatorTerminalTest {
    private val launcher = mockk<CommandLauncher>(relaxed = true)
    private val capture = CaptureTerminal(launcher)
    private val emulator = EmulatorTerminal(launcher)

    @BeforeTest
    fun setup() {
        Pref.prefs.clear()
        coEvery { launcher.run(any(), any(), any(), any()) } returns emptyList()
        coEvery { launcher.runAdbShellCommand(any(), any(), any()) } returns emptyList()
        coEvery { launcher.devicesInfo() } returns listOf(TargetInfo("S1", "device"))
    }

    @Test
    fun `snapshot pulls and removes a screenshot per target`() = runBlocking {
        capture.takeSnapshot(emptyList(), stamp = 5L)
        coVerify { launcher.runAdbShellCommand("S1", match { it.startsWith("screencap -p /sdcard/") }) }
        coVerify { launcher.runAdbShellCommand("S1", match { it.startsWith("rm /sdcard/") }) }
    }

    @Test
    fun `capturePreview returns null when nothing was pulled`() = runBlocking {
        assertNull(capture.capturePreview("S1"))
        coVerify { launcher.runAdbShellCommand("S1", match { it.startsWith("rm /sdcard/adbugger_preview_") }) }
    }

    @Test
    fun `recording starts per serial and stop sends the signal`() = runBlocking {
        capture.startRecording(listOf("S1", "10.0.0.1:5555"))
        coVerify { launcher.runAdbCommand("S1", match { it.startsWith("shell screenrecord") }, any(), any(), RECORDING_TIMEOUT_SECONDS) }
        coVerify { launcher.runAdbShellCommand("10.0.0.1:5555", match { it.startsWith("rm /sdcard/rec_10.0.0.1_5555") }) }
        capture.stopRecording(emptyList())
        coVerify { launcher.runAdbShellCommand("S1", "pkill -2 screenrecord") }
    }

    @Test
    fun `scrcpy helpers use the launcher`() = runBlocking {
        capture.checkScrcpy()
        coEvery { launcher.run(any(), any(), any(), any()) } returns listOf("", " /usr/bin/scrcpy ")
        assertEquals("/usr/bin/scrcpy", capture.locateScrcpy())
        capture.mirrorScreens(listOf("S1", "S2"))
        coVerify(exactly = 2) { launcher.runDetached(any(), any()) }
    }

    @Test
    fun `screenshots skip the pull when capture fails`() = runBlocking {
        coEvery { launcher.runAdbShellCommandWithStatus("A", any()) } returns CommandResult(1, emptyList(), listOf("no"))
        coEvery { launcher.runAdbShellCommandWithStatus("B", any()) } returns CommandResult(0, emptyList())
        coEvery { launcher.runAdbCommandWithStatus("B", any(), any()) } returns CommandResult(0, listOf("pulled"))
        val result = capture.screenshots(listOf("A", "B")) { "$it.png" }
        assertEquals(1, result.getValue("A").exitCode)
        assertEquals(listOf("pulled"), result.getValue("B").output)
        coVerify(exactly = 0) { launcher.runAdbCommandWithStatus("A", any(), any()) }
    }

    @Test
    fun `touch device and screen size are null for empty output`() = runBlocking {
        assertNull(capture.touchDevice("S1"))
        assertEquals(mapOf("S1" to null), capture.screenSizes(listOf("S1")))
    }

    @Test
    fun `emulator list hides crash data lines`() = runBlocking {
        coEvery { launcher.run(any(), any(), any(), any()) } returns listOf("Pixel_6", "crashdata", "Pixel_7")
        assertEquals(listOf("Pixel_6", "Pixel_7"), emulator.emulators())
    }

    @Test
    fun `emulator launch wipe and checks run through the launcher`() = runBlocking {
        emulator.launchEmulator("Pixel_6", RunEmulatorParams())
        emulator.wipeAndLaunchEmulator("Pixel_6")
        emulator.checkEmulators()
        emulator.deleteAvd("Pixel_6")
        emulator.createAvd("n", "system-images;android-34;google_apis;arm64-v8a", "pixel")
        coVerify(exactly = 2) { launcher.runDetached(any(), any()) }
    }

    @Test
    fun `avd devices keep only single word ids`() = runBlocking {
        coEvery { launcher.run(any(), any(), any(), any()) } returns listOf(" pixel_6 ", "", "Name: Pixel 6", "tv")
        assertEquals(listOf("pixel_6", "tv"), emulator.avdDevices())
    }

    @Test
    fun `installing a system image streams its output`() = runBlocking {
        coEvery { launcher.stream(any(), any(), any()) } returns 7
        assertEquals(7, emulator.installSystemImage("system-images;android-34;x;y") { })
    }

    @Test
    fun `system images are listed from the sdk folder`() {
        val sdk = Files.createTempDirectory("sdk").toFile()
        try {
            File(sdk, "system-images/android-34/google_apis/arm64-v8a").mkdirs()
            File(sdk, "emulator").mkdirs()
            Pref.prefs.put("emulatorPath", File(sdk, "emulator").path)
            assertEquals(listOf("system-images;android-34;google_apis;arm64-v8a"), EmulatorTerminal(launcher).systemImages())
        } finally {
            sdk.deleteRecursively()
        }
    }
}

class DefaultPathSdkTest {
    @Test
    fun `sdk root is parent of emulator dir and tilde expands`() {
        assertEquals(File("/sdk"), DefaultPath.getSdkRoot("/sdk/emulator"))
        val home = System.getProperty("user.home")
        assertEquals(File(home, "x").absoluteFile, DefaultPath.getSdkRoot("~/x/emulator"))
    }

    @Test
    fun `avd manager path prefers cmdline tools then falls back`() {
        val sdk = Files.createTempDirectory("sdk-avd").toFile()
        try {
            val emu = File(sdk, "emulator").path
            assertEquals(File(sdk, "cmdline-tools/latest/bin").path + File.separator, DefaultPath.getAvdManagerPath(emu))
            File(sdk, "tools/bin").mkdirs()
            assertEquals(File(sdk, "tools/bin").path + File.separator, DefaultPath.getAvdManagerPath(emu))
            File(sdk, "cmdline-tools/latest/bin").mkdirs()
            assertEquals(File(sdk, "cmdline-tools/latest/bin").path + File.separator, DefaultPath.getAvdManagerPath(emu))
        } finally {
            sdk.deleteRecursively()
        }
    }

    @Test
    fun `no system images folder gives an empty list`() {
        assertTrue(DefaultPath.getInstalledSystemImages("/definitely/missing/emulator").isEmpty())
    }
}

class CmdTest {
    private val creation = mockk<ProcessCreation>()
    private val cmd = Cmd(creation)

    private fun process(out: String, err: String = "", exit: Int = 0): Process {
        val delegate = mockk<Process>(relaxed = true)
        every { delegate.exitValue() } returns exit
        return FinishedProcess(delegate, out.toByteArray(), err.toByteArray())
    }

    @Test
    fun `execute returns stdout lines and logs the command`() = runBlocking {
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } returns process("a\nb\n")
        val logs = mutableListOf<String>()
        assertEquals(listOf("a", "b"), cmd.execute("adb x", { logs += it }, "p"))
        assertEquals(listOf("adb x"), logs)
    }

    @Test
    fun `execute explains empty output using the error stream`() = runBlocking {
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } returnsMany
            listOf(process("", "bad\n"), process(""))
        val logs = mutableListOf<String>()
        assertTrue(cmd.execute("c", { logs += it }, "").isEmpty())
        assertTrue(logs.contains(">>> bad"))
        assertTrue(cmd.execute("c", { logs += it }, "").isEmpty())
        assertTrue(logs.contains("No output. Error stream is also empty"))
    }

    @Test
    fun `execute turns exceptions into logged empty results`() = runBlocking {
        val logs = mutableListOf<String>()
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws IOException("io")
        assertTrue(cmd.execute("c", { logs += it }, "").isEmpty())
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws InterruptedException()
        assertTrue(cmd.execute("c", { logs += it }, "").isEmpty())
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws RuntimeException("rt")
        assertTrue(cmd.execute("c", null, "").isEmpty())
        assertTrue(logs.any { it.startsWith("Error executing command") })
        assertTrue(logs.any { it.startsWith("Command interrupted") })
    }

    @Test
    fun `executeWithStatus reports exit code and maps failures to minus one`() = runBlocking {
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } returns process("o", "e", 2)
        assertEquals(CommandResult(2, listOf("o"), listOf("e")), cmd.executeWithStatus("c", ""))
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws IOException("gone")
        assertEquals(listOf("Error executing command: gone"), cmd.executeWithStatus("c", "").error)
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws RuntimeException()
        assertEquals(listOf("Command failed"), cmd.executeWithStatus("c", "").error)
    }

    @Test
    fun `launchDetached logs and swallows io errors`() = runBlocking {
        val logs = mutableListOf<String>()
        every { creation.launchDetached(any(), any()) } throws IOException("nope")
        cmd.launchDetached("emu", { logs += it }, "p")
        assertEquals("emu", logs.first())
        assertTrue(logs.last().contains("nope"))
    }

    @Test
    fun `delegating helpers pass through to process creation`() = runBlocking {
        every { creation.joinPath("a", "b") } returns "a/b"
        every { creation.getEnvironmentVariables() } returns mapOf("K" to "V")
        coEvery { creation.streamCommand("c", null, any()) } returns 4
        coEvery { creation.executeAndGetData("a/b", any()) } returns Unit
        assertEquals("a/b", cmd.joinPath("a", "b"))
        assertEquals(mapOf("K" to "V"), cmd.getEnvironmentVariables())
        assertEquals(4, cmd.stream("c", null) { })
        cmd.executeAndGetData("b", "a", { }, { })
        coVerify { creation.executeAndGetData("a/b", any()) }
    }

    @Test
    fun `finished process replays buffered streams and delegates control`() {
        val delegate = mockk<Process>(relaxed = true)
        every { delegate.waitFor() } returns 3
        every { delegate.exitValue() } returns 3
        val p = FinishedProcess(delegate, "out".toByteArray(), "err".toByteArray())
        assertEquals("out", p.inputStream.bufferedReader().readText())
        assertEquals("err", p.errorStream.bufferedReader().readText())
        assertEquals(3, p.waitFor())
        assertEquals(3, p.exitValue())
        p.outputStream
        p.destroy()
        io.mockk.verify { delegate.destroy() }
    }
}

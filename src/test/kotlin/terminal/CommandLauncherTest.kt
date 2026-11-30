package terminal

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import model.TargetInfo
import terminal.process.Cmd
import terminal.process.ProcessCreation
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CommandLauncherTest {
    private val cmd = mockk<Cmd>()
    private val launcher = CommandLauncher(cmd)
    private val logs = mutableListOf<String>()
    private var targets: List<TargetInfo> = emptyList()

    @BeforeTest
    fun setup() {
        launcher.setupCallBacks({ logs += it }, { targets = it })
        coEvery { cmd.execute(any(), any(), any(), any()) } returns emptyList()
    }

    private fun devices(vararg lines: String) =
        coEvery { cmd.execute("adb devices", any(), any(), any()) } returns lines.toList()

    @Test
    fun `devicesInfo parses lines and skips noise`() = runBlocking {
        devices(
            "List of devices attached",
            "* daemon started successfully",
            "emulator-5554\tdevice",
            "192.168.1.5:5555 offline",
            "",
            "single"
        )
        val result = launcher.devicesInfo()
        assertEquals(listOf(TargetInfo("emulator-5554", "device"), TargetInfo("192.168.1.5:5555", "offline")), result)
        assertEquals(result, targets)
    }

    @Test
    fun `run delegates and prints results when asked`() = runBlocking {
        coEvery { cmd.execute("x", any(), "p", 7) } returns listOf(" a ", "", "b")
        assertEquals(listOf(" a ", "", "b"), launcher.run("x", "p", true, 7))
        assertEquals(listOf(">>> a", ">>> b"), logs)
    }

    @Test
    fun `run does not print when not asked or results empty`() = runBlocking {
        coEvery { cmd.execute("x", any(), "p", any()) } returns listOf("a")
        launcher.run("x", "p", false)
        coEvery { cmd.execute("y", any(), "p", any()) } returns listOf("  ")
        launcher.run("y", "p", true)
        coEvery { cmd.execute("z", any(), "p", any()) } returns emptyList()
        launcher.run("z", "p", true)
        assertEquals(emptyList(), logs)
    }

    @Test
    fun `runDetached delegates`() = runBlocking {
        coEvery { cmd.launchDetached("c", any(), "p") } returns Unit
        launcher.runDetached("c", "p")
        coVerify { cmd.launchDetached("c", any(), "p") }
    }

    @Test
    fun `runAdbCommand logs itself for default timeout`() = runBlocking {
        launcher.runAdbCommand("S", "devices", "p")
        assertEquals(listOf("adb -s S devices"), logs)
        coVerify { cmd.execute("adb -s S devices", null, "p", ProcessCreation.DEFAULT_TIMEOUT_SECONDS) }
    }

    @Test
    fun `runAdbCommand delegates logging for custom timeout`() = runBlocking {
        launcher.runAdbCommand("S", "install a", "p", timeoutSeconds = 300)
        assertEquals(emptyList(), logs)
        coVerify { cmd.execute("adb -s S install a", any(), "p", 300) }
    }

    @Test
    fun `runAdb uses selected targets`() = runBlocking {
        launcher.runAdb(listOf("A", "B"), "c", "p")
        coVerify { cmd.execute("adb -s A c", any(), "p", any()) }
        coVerify { cmd.execute("adb -s B c", any(), "p", any()) }
    }

    @Test
    fun `runAdb falls back to all devices`() = runBlocking {
        devices("X\tdevice")
        launcher.runAdb(emptyList(), "c", "p")
        coVerify { cmd.execute("adb -s X c", any(), "p", any()) }
    }

    @Test
    fun `runAdbShell uses selected targets or all devices`() = runBlocking {
        coEvery { cmd.execute("adb -s A shell c", null, any(), any()) } returns listOf("r")
        launcher.runAdbShell(listOf("A"), "c", true)
        assertEquals(listOf("adb -s A shell c", ">>> r"), logs)

        devices("Z\tdevice")
        launcher.runAdbShell(emptyList(), "c")
        coVerify { cmd.execute("adb -s Z shell c", null, any(), any()) }
    }

    @Test
    fun `executeAndGetData and environment delegate`() = runBlocking {
        coEvery { cmd.executeAndGetData("c", "p", any(), any()) } returns Unit
        coEvery { cmd.getEnvironmentVariables() } returns mutableMapOf("K" to "V")
        launcher.executeAndGetData("c", {}, {}, "p")
        coVerify { cmd.executeAndGetData("c", "p", any(), any()) }
        assertEquals(mapOf("K" to "V"), launcher.getEnvironmentVariables())
    }
}

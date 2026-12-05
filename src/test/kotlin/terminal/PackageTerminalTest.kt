package terminal

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import model.Package
import terminal.process.CommandResult
import kotlin.test.Test
import kotlin.test.assertEquals

class PackageTerminalTest {
    private val launcher = mockk<CommandLauncher>(relaxed = true)
    private val terminal = PackageTerminal(launcher)
    private val sel = listOf("S1")

    @Test
    fun `packages strips the prefix and drops empty rows`() = runBlocking {
        coEvery { launcher.runAdbShellCommand("S1", any(), any()) } returns listOf("package:com.example.app", "package:", "")
        assertEquals(listOf(Package("com.example.app")), terminal.packages("S1", "-3"))
    }

    @Test
    fun `package actions are forwarded to adb shell for the selection`() = runBlocking {
        terminal.openPackage("p", sel)
        terminal.getApkPath("p", sel)
        terminal.closePackage("p", sel)
        terminal.clearData("p", sel)
        terminal.killBackgroundProcesses(sel)
        terminal.disablePackage("p", sel)
        terminal.enablePackage("p", sel)
        terminal.uninstallPackageForUser("p", sel)
        terminal.restorePackage("p", sel)
        terminal.testLaunch(sel, "p/.Main")
        terminal.uninstall("p", sel)
        terminal.installApk("/tmp/a.apk", sel)
        coVerify(exactly = 10) { launcher.runAdbShell(sel, any(), any()) }
        coVerify(exactly = 2) { launcher.runAdb(sel, any(), any(), any(), any()) }
    }

    @Test
    fun `stopThirdPartyApps stops only apps outside favorites and keep list`() = runBlocking {
        coEvery { launcher.runAdbShellCommand("S1", match { it.startsWith("pm list") }, any()) } returns
            listOf("package:a.one", "package:b.two", "package:c.three")
        val result = terminal.stopThirdPartyApps(sel, favorites = listOf("a.one"), keep = listOf("c.three"))
        assertEquals(1, result.getValue("S1"))
        coVerify { launcher.runAdbShellCommand("S1", match { it.contains("force-stop") && it.contains("b.two") }) }
    }

    @Test
    fun `app file backup and restore use the launcher`() = runBlocking {
        coEvery { launcher.runAdbShellScriptWithStatus(any(), any(), any()) } returns CommandResult(0, listOf("data"))
        coEvery { launcher.runWithStatus(any(), any()) } returns CommandResult(0, emptyList())
        assertEquals(listOf("data"), terminal.readAppFile("S1", "p", "files/a.txt").output)
        assertEquals(0, terminal.backupApp("S1", "p", "/x/b.tar").exitCode)
        assertEquals(0, terminal.restoreApp("S1", "p", "/x/b.tar").exitCode)
        coVerify { launcher.runWithStatus(match { it.contains("tar -cf") && it.contains("/x/b.tar") }, any()) }
        coVerify { launcher.runWithStatus(match { it.contains("tar -xf") }, any()) }
    }
}

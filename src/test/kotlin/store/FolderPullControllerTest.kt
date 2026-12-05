package store

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import terminal.Terminal
import terminal.process.CommandResult
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FolderPullControllerTest {
    private val terminal = mockk<Terminal>(relaxed = true)
    private val scope = TestScope()
    private var state = AppStore.AppState()
    private val logs = mutableListOf<String>()
    private val controller = FolderPullController(terminal, scope, { state }, { state = state.it() }, { logs += it })
    private val local = Files.createTempDirectory("pull").toFile()

    private fun ls(vararg lines: String) = CommandResult(0, lines.toList())

    @Test
    fun `walks folders, skips links and pulls files keeping structure`() = scope.runTest {
        coEvery { terminal.listFiles("S", "/r", null) } returns ls(
            "drwxr-xr-x 2 u g 4096 2024-01-01 10:00 sub",
            "lrwxrwxrwx 1 u g 5 2024-01-01 10:00 lnk -> /x",
            "-rw-r--r-- 1 u g 7 2024-01-01 10:00 a.txt",
        )
        coEvery { terminal.listFiles("S", "/r/sub", null) } returns ls("-rw-r--r-- 1 u g 3 2024-01-01 10:00 b.txt")
        coEvery { terminal.pullFile("S", "/r/a.txt", any(), null) } returns CommandResult(0, emptyList())
        coEvery { terminal.pullFile("S", "/r/sub/b.txt", any(), null) } returns CommandResult(1, emptyList())

        controller.start("S", "/r", local, null)
        advanceUntilIdle()

        val pull = state.folderPull
        assertFalse(pull.running)
        assertEquals(2, pull.total)
        assertEquals(2, pull.done)
        assertEquals(1, pull.failed)
        assertEquals("Done: 1 pulled, 0 skipped, 1 failed of 2 files", pull.summary)
        assertTrue(logs.single().startsWith(pull.summary))
        coVerify { terminal.pullFile("S", "/r/sub/b.txt", java.io.File(local, "r/sub/b.txt").absolutePath, null) }
        local.deleteRecursively()
    }

    @Test
    fun `identical local copy is skipped`() = scope.runTest {
        val file = java.io.File(local, "r/a.txt").apply { parentFile.mkdirs(); writeText("1234567") }
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(java.util.Date(file.lastModified()))
        coEvery { terminal.listFiles("S", "/r", "app") } returns ls("-rw-r--r-- 1 u g 7 $stamp a.txt")

        controller.start("S", "/r", local, "app")
        advanceUntilIdle()

        assertEquals(1, state.folderPull.skipped)
        assertEquals("Done: 0 pulled, 1 skipped, 0 failed of 1 files", state.folderPull.summary)
        coVerify(exactly = 0) { terminal.pullFile(any(), any(), any(), any()) }
        local.deleteRecursively()
    }

    @Test
    fun `cancel stops the pull and reports it`() = scope.runTest {
        val gate = CompletableDeferred<CommandResult>()
        coEvery { terminal.listFiles("S", "/r", null) } coAnswers { gate.await() }

        controller.start("S", "/r", local, null)
        runCurrent()
        assertTrue(state.folderPull.running)
        controller.cancel()
        advanceUntilIdle()

        assertFalse(state.folderPull.running)
        assertTrue(state.folderPull.summary.startsWith("Cancelled: "))
        local.deleteRecursively()
    }
}

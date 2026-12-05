package store

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import model.FileEntry
import model.FileListing
import terminal.Terminal
import terminal.process.CommandResult
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FileExplorerControllerTest {
    private val terminal = mockk<Terminal>(relaxed = true)
    private val scope = TestScope()
    private var state = AppStore.AppState()
    private val logs = mutableListOf<String>()
    private val filesDir = Files.createTempDirectory("explorer").toFile()
    private val folderPull = mockk<FolderPullController>(relaxed = true)
    private val controller = FileExplorerController(terminal, scope, { state }, { state = state.it() }, { logs += it }, { filesDir }, folderPull)

    private val dir = FileEntry("sub", true, false, 0, "2024-01-01 10:00", "drwxr-xr-x")
    private val file = FileEntry("a.txt", false, false, 3, "2024-01-01 10:00", "-rw-r--r--")
    private val ok = CommandResult(0, emptyList())
    private val fail = CommandResult(1, listOf("denied"))

    @AfterTest
    fun cleanup() {
        filesDir.deleteRecursively()
    }

    private fun withFiles(files: FileListing) {
        state = state.copy(files = files)
    }

    @Test
    fun `list shows entries and keeps the path on success`() = scope.runTest {
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles("S1", "/sdcard/x", null) } returns
            CommandResult(0, listOf("drwxr-xr-x 2 u g 4096 2024-01-01 10:00 sub"))
        controller.listFiles("/sdcard/x")
        advanceUntilIdle()
        assertEquals("/sdcard/x", state.files.path)
        assertEquals("S1", state.files.serial)
        assertEquals(listOf("sub"), state.files.entries.map { it.name })
        assertNull(state.files.error)
    }

    @Test
    fun `list failure keeps the old path and reports the error`() = scope.runTest {
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles(any(), any(), any()) } returns fail
        controller.listFiles("/nope")
        advanceUntilIdle()
        assertEquals("/sdcard", state.files.path)
        assertEquals("denied", state.files.error)
        assertEquals(false, state.files.loading)
    }

    @Test
    fun `list without device or package is explained in the log`() = scope.runTest {
        coEvery { terminal.resolveTargets(any()) } returns emptyList()
        controller.listFiles()
        advanceUntilIdle()
        assertEquals(listOf("No device connected"), logs)
        logs.clear()
        withFiles(FileListing(runAs = true))
        controller.listFiles()
        assertEquals(listOf("Select a package to browse its sandbox"), logs)
    }

    @Test
    fun `open entry up and sandbox switch navigate`() = scope.runTest {
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles(any(), any(), any()) } returns ok
        withFiles(FileListing(path = "/sdcard/a"))
        controller.openFileEntry(file)
        controller.openFileEntry(dir)
        controller.filesUp()
        state = state.copy(selectedPackage = "com.example.app")
        controller.setFilesSandbox(true)
        advanceUntilIdle()
        coVerify { terminal.listFiles("S1", "/sdcard/a/sub", null) }
        coVerify { terminal.listFiles("S1", "/sdcard", null) }
        coVerify { terminal.listFiles("S1", "/data/data/com.example.app", "com.example.app") }
        assertTrue(state.files.runAs)
        controller.setFilesSandbox(false)
        assertEquals("/sdcard", state.files.path)
    }

    @Test
    fun `delete logs the result and refreshes`() = scope.runTest {
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles(any(), any(), any()) } returns ok
        controller.deleteFileEntry(file)
        assertTrue(logs.isEmpty())
        withFiles(FileListing(serial = "S1", path = "/sdcard"))
        coEvery { terminal.deleteFile("S1", "/sdcard/a.txt", null) } returns ok
        controller.deleteFileEntry(file)
        advanceUntilIdle()
        assertEquals("Deleted /sdcard/a.txt", logs.single())
        logs.clear()
        coEvery { terminal.deleteFile("S1", "/sdcard/a.txt", null) } returns fail
        controller.deleteFileEntry(file)
        advanceUntilIdle()
        assertEquals("Cannot delete /sdcard/a.txt: denied", logs.single())
    }

    @Test
    fun `pull handles missing device, folders, success and failure`() = scope.runTest {
        controller.pullFileEntry(file)
        withFiles(FileListing(serial = "S1", path = "/sdcard"))
        controller.pullFileEntry(dir)
        assertEquals(listOf("Folders cannot be pulled, choose a file"), logs)
        logs.clear()
        coEvery { terminal.pullFile("S1", "/sdcard/a.txt", any(), null) } returns ok
        controller.pullFileEntry(file)
        advanceUntilIdle()
        assertTrue(logs.single().startsWith("Pulled /sdcard/a.txt to "))
        logs.clear()
        coEvery { terminal.pullFile("S1", "/sdcard/a.txt", any(), null) } returns fail
        controller.pullFileEntry(file)
        advanceUntilIdle()
        assertEquals("Cannot pull /sdcard/a.txt: denied", logs.single())
    }

    @Test
    fun `folder pull starts only for idle folders and can be cancelled`() = scope.runTest {
        controller.pullFolderEntry(dir)
        withFiles(FileListing(serial = "S1", path = "/sdcard"))
        controller.pullFolderEntry(file)
        controller.pullFolderEntry(dir)
        coVerify(exactly = 1) { folderPull.start("S1", "/sdcard/sub", any(), null) }
        state = state.copy(folderPull = model.FolderPullState(running = true))
        controller.pullFolderEntry(dir)
        coVerify(exactly = 1) { folderPull.start(any(), any(), any(), any()) }
        controller.cancelFolderPull()
        coVerify { folderPull.cancel() }
    }

    @Test
    fun `push validates the file and logs the result`() = scope.runTest {
        coEvery { terminal.resolveTargets(any()) } returns listOf("S1")
        coEvery { terminal.listFiles(any(), any(), any()) } returns ok
        val local = java.io.File(filesDir, "up.txt").apply { writeText("x") }
        controller.pushFileToCurrentFolder(local)
        withFiles(FileListing(serial = "S1", path = "/sdcard"))
        controller.pushFileToCurrentFolder(java.io.File(filesDir, "missing"))
        assertEquals(listOf("Not a file: missing"), logs)
        logs.clear()
        coEvery { terminal.pushFile("S1", local.absolutePath, "/sdcard", null) } returns ok
        controller.pushFileToCurrentFolder(local)
        advanceUntilIdle()
        assertEquals("Pushed up.txt to /sdcard", logs.single())
        logs.clear()
        coEvery { terminal.pushFile("S1", local.absolutePath, "/sdcard", null) } returns fail
        controller.pushFileToCurrentFolder(local)
        advanceUntilIdle()
        assertEquals("Cannot push up.txt: denied", logs.single())
    }
}

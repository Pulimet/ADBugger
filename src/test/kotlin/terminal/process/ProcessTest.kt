package terminal.process

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProcessCreationTest {
    private val creation = ProcessCreation()

    @Test
    fun `joinPath inserts a separator only when missing`() {
        assertEquals("cmd", creation.joinPath("", "cmd"))
        assertEquals("/sdk/cmd", creation.joinPath("/sdk/", "cmd"))
        assertEquals("C:\\sdk\\cmd", creation.joinPath("C:\\sdk\\", "cmd"))
        val sep = if (utils.PlatformX.isWindows) "\\" else "/"
        assertEquals("/sdk${sep}cmd", creation.joinPath("/sdk", "cmd"))
    }

    @Test
    fun `streams merged output in the working directory and returns the exit code`() = runBlocking {
        val dir = java.io.File(System.getProperty("java.io.tmpdir")).canonicalPath
        val lines = mutableListOf<String>()
        val exit = creation.streamCommand("echo out; echo err 1>&2; pwd; exit 3", dir) { lines += it }
        assertEquals(3, exit)
        assertEquals(listOf("out", "err", dir), lines)
    }

    @Test
    fun `runs a command and returns finished process`() {
        val process = creation.createProcessAndWaitForResult("", "echo hello", null)
        assertEquals("hello", process.inputStream.bufferedReader().readLine())
    }

    @Test
    fun `timeout destroys process and logs partial output`() {
        val logs = mutableListOf<String>()
        val e = assertFailsWith<RuntimeException> {
            creation.createProcessAndWaitForResult("", "echo partial; sleep 10", { logs += it }, 1)
        }
        assertContains(e.message!!, "timed out")
        assertContains(logs, "Process timed out after 1 seconds")
        assertContains(logs, ">>> partial")
    }

    @Test
    fun `timeout without output logs only the timeout`() {
        val logs = mutableListOf<String>()
        assertFailsWith<RuntimeException> {
            creation.createProcessAndWaitForResult("", "sleep 10", { logs += it }, 1)
        }
        assertEquals(1, logs.size)
    }

    @Test
    fun `launchDetached starts the process`() {
        creation.launchDetached("", "echo detached")
    }

    @Test
    fun `executeAndGetData streams lines`() = runBlocking {
        val lines = mutableListOf<String>()
        creation.executeAndGetData("printf 'a\\nb\\n'") { lines += it }
        assertEquals(listOf("a", "b"), lines)
    }

    @Test
    fun `environment variables are exposed`() {
        assertTrue(creation.getEnvironmentVariables().isNotEmpty())
    }
}

class CmdTest {
    private val creation = mockk<ProcessCreation>()
    private val cmd = Cmd(creation)

    private fun process(out: String = "", err: String = "") = mockk<Process> {
        every { inputStream } returns ByteArrayInputStream(out.toByteArray())
        every { errorStream } returns ByteArrayInputStream(err.toByteArray())
    }

    @Test
    fun `execute returns stdout lines`() = runBlocking {
        every { creation.createProcessAndWaitForResult("p", "c", any(), 5) } returns process("a\nb")
        val logs = mutableListOf<String>()
        assertEquals(listOf("a", "b"), cmd.execute("c", { logs += it }, "p"))
        assertEquals(listOf("c"), logs)
    }

    @Test
    fun `empty output logs error stream`() = runBlocking {
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } returns process("", "boom")
        val logs = mutableListOf<String>()
        assertEquals(emptyList(), cmd.execute("c", { logs += it }, "p"))
        assertContains(logs, "No output. Error stream:")
        assertContains(logs, ">>> boom")
    }

    @Test
    fun `empty output and empty error stream`() = runBlocking {
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } returns process()
        val logs = mutableListOf<String>()
        assertEquals(emptyList(), cmd.execute("c", { logs += it }, "p"))
        assertContains(logs, "No output. Error stream is also empty")
    }

    @Test
    fun `failures are logged and return empty list`() = runBlocking {
        val logs = mutableListOf<String>()
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws IOException("io")
        assertEquals(emptyList(), cmd.execute("c", { logs += it }, "p"))
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws InterruptedException()
        assertEquals(emptyList(), cmd.execute("c", { logs += it }, "p"))
        every { creation.createProcessAndWaitForResult(any(), any(), any(), any()) } throws RuntimeException("rt")
        assertEquals(emptyList(), cmd.execute("c", null, "p"))
        assertContains(logs, "Error executing command: c")
        assertContains(logs, "Command interrupted: c")
    }

    @Test
    fun `launchDetached logs command and swallows io errors`() = runBlocking {
        val logs = mutableListOf<String>()
        every { creation.launchDetached("p", "c") } returns Unit
        cmd.launchDetached("c", { logs += it }, "p")
        assertEquals(listOf("c"), logs)

        every { creation.launchDetached("p", "c") } throws IOException("nope")
        cmd.launchDetached("c", { logs += it }, "p")
        assertContains(logs, "Error executing command: c (nope)")
    }

    @Test
    fun `environment variables are delegated`() = runBlocking {
        every { creation.getEnvironmentVariables() } returns mutableMapOf("A" to "1")
        assertEquals(mapOf("A" to "1"), cmd.getEnvironmentVariables())
    }

    @Test
    fun `executeAndGetData logs command and delegates`() = runBlocking {
        val logs = mutableListOf<String>()
        val received = mutableListOf<String>()
        every { creation.joinPath("path", "cmd") } returns "pathcmd"
        coEvery { creation.executeAndGetData("pathcmd", any()) } coAnswers {
            secondArg<(String) -> Unit>().invoke("line")
        }
        cmd.executeAndGetData("cmd", "path", { logs += it }) { received += it }
        assertEquals(listOf("cmd"), logs)
        assertEquals(listOf("line"), received)
    }
}

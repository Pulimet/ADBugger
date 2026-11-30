package terminal.process

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShellSessionTest {
    private val dir = File(System.getProperty("java.io.tmpdir")).canonicalPath
    private val session = ShellSession(dir, loadsProfile = false)

    @AfterTest
    fun tearDown() = session.close()

    private fun run(command: String): Pair<Int, List<String>> = runBlocking {
        val out = mutableListOf<String>()
        session.run(command) { out += it } to out
    }

    @Test
    fun `cd and exports carry over between commands`() {
        run("export ADB_TEST_VAR=hello; cd /")
        assertEquals(listOf("hello"), run("echo \$ADB_TEST_VAR").second)
        assertEquals("/", session.currentDir)
    }

    @Test
    fun `reports exit code, stderr and pipes`() {
        val (code, out) = run("echo a | tr a b; echo err 1>&2; sh -c 'exit 3'")
        assertEquals(3, code)
        assertEquals(listOf("b", "err"), out)
    }

    @Test
    fun `survives a syntax error and output without a trailing newline`() {
        assertTrue(run("echo 'unterminated").first != 0)
        assertEquals(listOf("x"), run("printf x").second)
    }

    @Test
    fun `cancelling stops the command but keeps the shell`() = runBlocking {
        val job = async(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) { session.run("sleep 30") {} }
        delay(500)
        withTimeout(10_000) { job.cancel(); job.join() }
        assertTrue(session.isAlive)
        assertEquals(listOf("ok"), run("echo ok").second)
    }
}

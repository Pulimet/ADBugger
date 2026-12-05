package terminal.process

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedWriter
import java.io.File
import java.util.UUID
import kotlin.concurrent.thread

/**
 * One long lived shell process that runs every command, so cd, exports, aliases and functions carry over.
 * Output of each command is read until a marker line that also reports the exit code and working directory.
 */
class ShellSession(startDir: String, val loadsProfile: Boolean) {
    private val isZsh = ProcessBuilder("sh", "-c", "command -v zsh").redirectErrorStream(true).start().let {
        it.inputStream.close()
        it.waitFor(ZSH_CHECK_TIMEOUT_S, java.util.concurrent.TimeUnit.SECONDS) && it.exitValue() == 0
    }
    private val mutex = Mutex()
    private val process: Process = ProcessBuilder(if (isZsh) "zsh" else "sh")
        .directory(File(startDir))
        .redirectErrorStream(true)
        .start()
    private val writer: BufferedWriter = process.outputStream.bufferedWriter()
    private val lines = Channel<String>(MAX_BUFFERED_LINES, BufferOverflow.DROP_OLDEST)
    private var profilePending = loadsProfile && isZsh

    @Volatile
    var currentDir: String = startDir
        private set

    val isAlive get() = process.isAlive

    init {
        thread(isDaemon = true, name = "shell-session-reader") {
            runCatching { process.inputStream.bufferedReader().forEachLine { lines.trySend(it) } }
            lines.close()
        }
    }

    suspend fun run(command: String, onLine: (String) -> Unit): Int = mutex.withLock {
        val marker = "__ADBUGGER_DONE_${UUID.randomUUID().toString().replace("-", "")}__"
        val profile = if (profilePending) PROFILE_LOADER else ""
        profilePending = false
        val quoted = "'${command.replace("'", "'\\''")}'"
        // stdin is /dev/null so a command can't swallow the lines written for the next one
        writer.write("{ ${profile}eval $quoted; } < /dev/null; printf '%s%d|%s\\n' '$marker' \$? \"\$PWD\"\n")
        writer.flush()
        try {
            readUntilMarker(marker, onLine)
        } catch (e: kotlinx.coroutines.CancellationException) {
            interrupt()
            withContext(NonCancellable) {
                val finished = withTimeoutOrNull(DRAIN_TIMEOUT_MS) { readUntilMarker(marker) {} }
                if (finished == null) close()
            }
            throw e
        }
    }

    private suspend fun readUntilMarker(marker: String, onLine: (String) -> Unit): Int {
        while (true) {
            val line = lines.receiveCatching().getOrNull() ?: return -1
            val index = line.indexOf(marker)
            if (index < 0) {
                onLine(line)
                continue
            }
            val before = line.substring(0, index)
            if (before.isNotEmpty()) onLine(before)
            val rest = line.substring(index + marker.length)
            rest.substringAfter('|', "").takeIf { it.isNotEmpty() }?.let { currentDir = it }
            return rest.substringBefore('|').toIntOrNull() ?: 0
        }
    }

    // Stops the running command but keeps the shell itself alive
    private fun interrupt() {
        process.toHandle().descendants().forEach { it.destroy() }
    }

    fun close() {
        runCatching { process.toHandle().descendants().forEach { it.destroyForcibly() } }
        process.destroyForcibly()
    }

    private companion object {
        const val DRAIN_TIMEOUT_MS = 3000L
        const val ZSH_CHECK_TIMEOUT_S = 5L
        const val MAX_BUFFERED_LINES = 50_000
        const val PROFILE_LOADER = "[ -f ~/.zprofile ] && . ~/.zprofile; [ -f ~/.zshrc ] && . ~/.zshrc; "
    }
}

package terminal.process

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import utils.PlatformX
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.concurrent.thread
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

private val logger = System.getLogger("ProcessCreation")

class ProcessCreation {
    companion object {
        const val DEFAULT_TIMEOUT_SECONDS = 5L
        const val INSTALL_TIMEOUT_SECONDS = 300L
        const val NETWORK_TIMEOUT_SECONDS = 30L
        private const val READER_JOIN_MS = 1000L
    }

    fun createProcessAndWaitForResult(
        path: String = "",
        command: String = "",
        log: ((String) -> Unit)?,
        timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS
    ): Process {
        val process = createProcessBuilder(joinPath(path, command)).start()
        // Both pipes are drained while waiting, otherwise output over the pipe buffer (~64 KB) blocks the process until the timeout
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val readers = listOf(drain(process.inputStream, out), drain(process.errorStream, err))
        try {
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                readers.forEach { it.join(READER_JOIN_MS) }
                val partialOutput = lines(out) + lines(err)
                log?.invoke("Process timed out after $timeoutSeconds seconds")
                if (partialOutput.isNotEmpty()) {
                    log?.invoke("Output before timeout:")
                    partialOutput.forEach { log?.invoke(">>> $it") }
                }
                throw RuntimeException("Process timed out after $timeoutSeconds seconds")
            }
        } catch (e: InterruptedException) {
            process.destroyForcibly()
            Thread.currentThread().interrupt()
            throw RuntimeException("Process interrupted")
        }
        readers.forEach { it.join(READER_JOIN_MS) }
        return FinishedProcess(process, out.toByteArray(), err.toByteArray())
    }

    private fun drain(stream: InputStream, into: ByteArrayOutputStream) = thread(isDaemon = true, name = "process-reader") {
        runCatching {
            val buffer = ByteArray(8192)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                synchronized(into) { into.write(buffer, 0, read) }
            }
        }
    }

    private fun lines(stream: ByteArrayOutputStream): List<String> =
        synchronized(stream) { stream.toString(Charsets.UTF_8) }.lines().filter { it.isNotBlank() }

    // Starts a long running process (like the emulator) that is meant to outlive this call, so it is not killed
    fun launchDetached(path: String, command: String) {
        val process = createProcessBuilder(joinPath(path, command)).apply {
            redirectErrorStream(true)
        }.start()
        thread(isDaemon = true, name = "detached-reader") {
            runCatching {
                process.inputStream.bufferedReader().use { r -> r.forEachLine { } }
            }
        }
    }

    suspend fun executeAndGetData(
        pathAndCommand: String,
        callback: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val processBuilder = createProcessBuilder(pathAndCommand)
        val process = processBuilder.start()

        val reader = BufferedReader(InputStreamReader(process.inputStream))
        try {
            for (line in reader.lines()) {
                callback(line)
                if (isActive.not()) {
                    process.destroy()
                    break
                }
                yield() // Check for cancellation and give up control
            }
        } catch (e: Exception) {
            logger.log(System.Logger.Level.ERROR, "Error executing command: $pathAndCommand", e)
            callback.invoke("Error executing command: $pathAndCommand")
        } finally {
            process.destroy()
        }
    }

    // Paths without a trailing separator (e.g. the Windows defaults) would otherwise glue onto the command name
    fun joinPath(path: String, command: String): String =
        if (path.isEmpty() || path.endsWith("/") || path.endsWith("\\")) path + command
        else path + (if (PlatformX.isWindows) "\\" else "/") + command

    // Runs a shell command with stdout and stderr merged, streaming every line. Cancelling the coroutine kills the process
    suspend fun streamCommand(command: String, workDir: String?, callback: (String) -> Unit): Int =
        withContext(Dispatchers.IO) {
            val builder = createProcessBuilder(command).apply {
                redirectErrorStream(true)
                if (workDir != null) directory(java.io.File(workDir))
            }
            val process = builder.start()
            // readLine blocks while the command is quiet (e.g. getevent), so cancelling kills the process to unblock it
            val killOnCancel = launch {
                try {
                    awaitCancellation()
                } finally {
                    if (process.isAlive) process.destroyForcibly()
                }
            }
            try {
                try {
                    process.inputStream.bufferedReader().use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            callback(line)
                            yield()
                        }
                    }
                } catch (e: java.io.IOException) {
                    // The stream closes under readLine when the process is killed on cancel
                    ensureActive()
                    throw e
                }
                process.waitFor()
            } finally {
                killOnCancel.cancel()
                if (process.isAlive) process.destroyForcibly()
            }
        }

    fun getEnvironmentVariables(): Map<String, String> = createProcessBuilder().environment()


    private fun createProcessBuilder(pathAndCommand: String = "") = createProcessBuilder(pathAndCommand, PlatformX.isWindows)

    internal fun createProcessBuilder(pathAndCommand: String, windows: Boolean) = if (windows) {
        ShellWords.adbArgvWindows(pathAndCommand)?.let { ProcessBuilder(it) } ?: ProcessBuilder("cmd", "/c", pathAndCommand)
    } else {
        ShellWords.adbArgv(pathAndCommand)?.let { ProcessBuilder(it) } ?: ProcessBuilder("sh", "-c", pathAndCommand)
    }.apply {
        redirectOutput(ProcessBuilder.Redirect.PIPE)
        redirectError(ProcessBuilder.Redirect.PIPE)
    }
}

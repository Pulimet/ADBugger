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
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class ProcessCreation {
    companion object {
        const val DEFAULT_TIMEOUT_SECONDS = 5L
        const val INSTALL_TIMEOUT_SECONDS = 300L
        const val NETWORK_TIMEOUT_SECONDS = 30L
    }

    fun createProcessAndWaitForResult(
        path: String = "",
        command: String = "",
        log: ((String) -> Unit)?,
        timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS
    ): Process {
        val processBuilder: ProcessBuilder = createProcessBuilder(joinPath(path, command))
        val process = processBuilder.start()
        try {
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                val partialOutput = readAvailable(process)
                process.destroyForcibly()
                log?.invoke("Process timed out after $timeoutSeconds seconds")
                if (partialOutput.isNotEmpty()) {
                    log?.invoke("Output before timeout:")
                    partialOutput.forEach { log?.invoke(">>> $it") }
                }
                throw RuntimeException("Process timed out after $timeoutSeconds seconds")
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        return process
    }

    // Starts a long running process (like the emulator) without waiting for it or killing it
    fun launchDetached(path: String, command: String) {
        val process = createProcessBuilder(joinPath(path, command)).apply {
            redirectErrorStream(true)
        }.start()
        Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.inputStream)).use { r ->
                    r.lineSequence().forEach { println(it) }
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun readAvailable(process: Process): List<String> = runCatching {
        listOf(process.inputStream, process.errorStream).flatMap { stream ->
            val bytes = ByteArray(stream.available())
            val read = stream.read(bytes)
            if (read > 0) String(bytes, 0, read).lines().filter { it.isNotBlank() } else emptyList()
        }
    }.getOrDefault(emptyList())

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
            println("Error executing command: $pathAndCommand")
            callback.invoke("Error executing command: $pathAndCommand")
            e.printStackTrace()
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


    private fun createProcessBuilder(pathAndCommand: String = "") = if (PlatformX.isWindows) {
        ProcessBuilder("cmd", "/c", pathAndCommand)
    } else {
        //ProcessBuilder("/bin/zsh", "-c", pathAndCommand)
        ProcessBuilder("sh", "-c", pathAndCommand)
    }.apply {
        redirectOutput(ProcessBuilder.Redirect.PIPE)
        redirectError(ProcessBuilder.Redirect.PIPE)
    }
}


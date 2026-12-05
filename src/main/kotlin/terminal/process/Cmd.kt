package terminal.process

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.stream.Collectors
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private val logger = System.getLogger("Cmd")

class Cmd(private val processCreation: ProcessCreation) {
    suspend fun execute(
        command: String,
        log: ((String) -> Unit)?,
        path: String,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS
    ) = withContext(Dispatchers.IO) {
        executeAndWait(command, log, path, timeoutSeconds)
    }

    /** Runs [command] and returns its exit code with stdout and stderr, without logging. */
    suspend fun executeWithStatus(
        command: String,
        path: String,
        timeoutSeconds: Long = ProcessCreation.DEFAULT_TIMEOUT_SECONDS
    ): CommandResult = withContext(Dispatchers.IO) {
        try {
            val process = processCreation.createProcessAndWaitForResult(path, command, null, timeoutSeconds)
            val output = getInputStream(process.inputStream)
            val error = getInputStream(process.errorStream)
            CommandResult(process.exitValue(), output, error)
        } catch (e: IOException) {
            CommandResult(-1, emptyList(), listOf("Error executing command: ${e.message}"))
        } catch (e: RuntimeException) {
            CommandResult(-1, emptyList(), listOf(e.message ?: "Command failed"))
        }
    }

    suspend fun launchDetached(command: String, log: ((String) -> Unit)?, path: String) =
        withContext(Dispatchers.IO) {
            log?.invoke(command)
            try {
                processCreation.launchDetached(path, command)
            } catch (e: IOException) {
                log?.invoke("Error executing command: $command (${e.message})")
            }
        }

    private suspend fun executeAndWait(
        command: String,
        log: ((String) -> Unit)?,
        path: String,
        timeoutSeconds: Long
    ) =
        suspendCoroutine { continuation ->
            val result = try {
                logger.log(System.Logger.Level.DEBUG, "Invoking command: $command")
                log?.invoke(command)

                val process = processCreation.createProcessAndWaitForResult(path, command, log, timeoutSeconds)

                getInputStream(process.inputStream).ifEmpty {
                    val errorStream = getInputStream(process.errorStream)
                    if (errorStream.isNotEmpty()) {
                        log?.invoke("No output. Error stream:")
                        errorStream.forEach { log?.invoke(">>> $it") }
                    } else {
                        log?.invoke("No output. Error stream is also empty")
                    }
                    emptyList()
                }
            } catch (e: IOException) {
                printAndEmptyList("Error executing command: $command", log, e)
            } catch (e: InterruptedException) {
                printAndEmptyList("Command interrupted: $command", log, e)
            } catch (e: RuntimeException) {
                printAndEmptyList("RuntimeException during: $command (${e.message})", log, e)
            }
            continuation.resume(result)
        }

    private fun printAndEmptyList(
        msg: String,
        log: ((String) -> Unit)?,
        e: Exception
    ): List<String> {
        logger.log(System.Logger.Level.ERROR, msg, e)
        log?.invoke(msg)
        return emptyList()
    }

    private fun getInputStream(inputStream: InputStream) =
        BufferedReader(InputStreamReader(inputStream)).use { reader ->
            reader.lines().collect(Collectors.toList()) as List<String>
        }

    fun joinPath(path: String, command: String): String = processCreation.joinPath(path, command)

    suspend fun stream(command: String, workDir: String?, onLine: (String) -> Unit): Int =
        processCreation.streamCommand(command, workDir, onLine)

    suspend fun getEnvironmentVariables() = withContext(Dispatchers.IO) {
        processCreation.getEnvironmentVariables()
    }

    suspend fun executeAndGetData(
        command: String,
        path: String,
        log: (String) -> Unit,
        commandRunCallback: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        log.invoke(command)
        processCreation.executeAndGetData(processCreation.joinPath(path, command), commandRunCallback)
    }
}

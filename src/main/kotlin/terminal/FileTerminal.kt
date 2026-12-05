package terminal

import terminal.commands.FileCommands
import terminal.process.CommandResult
import terminal.process.ProcessCreation

class FileTerminal(private val launcher: CommandLauncher) {
    suspend fun listFiles(serial: String, path: String, runAs: String?): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, FileCommands.list(path, runAs), FILE_TIMEOUT_SECONDS)

    suspend fun deleteFile(serial: String, path: String, runAs: String?): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, FileCommands.delete(path, runAs), FILE_TIMEOUT_SECONDS)

    /** Copies a device file to [local]. App sandbox files go through a temporary copy the shell user can read. */
    suspend fun pullFile(serial: String, remote: String, local: String, runAs: String?): CommandResult {
        if (runAs.isNullOrBlank()) return launcher.runAdbCommandWithStatus(serial, "pull \"$remote\" \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)
        val temp = FileCommands.tempName(remote.substringAfterLast('/'), System.currentTimeMillis())
        val copied = launcher.runAdbShellScriptWithStatus(serial, FileCommands.copyOut(remote, temp, runAs), FILE_TIMEOUT_SECONDS)
        if (!copied.isSuccess) return copied
        return launcher.runAdbCommandWithStatus(serial, "pull \"$temp\" \"$local\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS).also {
            launcher.runAdbShellScriptWithStatus(serial, FileCommands.removeTemp(temp), FILE_TIMEOUT_SECONDS)
        }
    }

    /** Copies [local] into the device folder [remoteDir]. */
    suspend fun pushFile(serial: String, local: String, remoteDir: String, runAs: String?): CommandResult {
        val name = local.substringAfterLast('/').substringAfterLast('\\')
        if (runAs.isNullOrBlank()) {
            return launcher.runAdbCommandWithStatus(serial, "push \"$local\" \"${model.FileEntry.join(remoteDir, name)}\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)
        }
        val temp = FileCommands.tempName(name, System.currentTimeMillis())
        val pushed = launcher.runAdbCommandWithStatus(serial, "push \"$local\" \"$temp\"", ProcessCreation.INSTALL_TIMEOUT_SECONDS)
        if (!pushed.isSuccess) return pushed
        return launcher.runAdbShellScriptWithStatus(
            serial, FileCommands.copyIn(temp, model.FileEntry.join(remoteDir, name), runAs), FILE_TIMEOUT_SECONDS
        ).also { launcher.runAdbShellScriptWithStatus(serial, FileCommands.removeTemp(temp), FILE_TIMEOUT_SECONDS) }
    }

    /** Reads every performance metric of [serial] in one shell call. */
    suspend fun perfSample(serial: String, packageName: String?): CommandResult =
        launcher.runAdbShellScriptWithStatus(serial, model.PerfSample.script(packageName), FILE_TIMEOUT_SECONDS)

    private companion object {
        const val FILE_TIMEOUT_SECONDS = 30L
    }
}

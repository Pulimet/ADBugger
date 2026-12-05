package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import model.BugReport
import model.FileEntry
import terminal.Terminal
import java.io.File

/** Device file browsing, push, pull and delete, split out of [AppStore]. */
class FileExplorerController(
    private val terminal: Terminal,
    private val scope: CoroutineScope,
    private val state: () -> AppStore.AppState,
    private val update: (AppStore.AppState.() -> AppStore.AppState) -> Unit,
    private val log: (String) -> Unit,
    private val filesDir: () -> File,
    private val folderPull: FolderPullController,
) {
    private fun filesPackage(): String? = state().files.runAs.takeIf { it }?.let { state().selectedPackage }

    /** Lists [path] on the first target. With the app sandbox switch on, the path is inside the selected package. */
    fun listFiles(path: String? = null) {
        val runAs = filesPackage()
        if (state().files.runAs && runAs == AppStore.PACKAGE_NONE) {
            log("Select a package to browse its sandbox")
            return
        }
        val target = path ?: state().files.path
        scope.launch {
            val serial = terminal.resolveTargets(state().selectedTargetsList).firstOrNull()
            if (serial == null) {
                log("No device connected")
                return@launch
            }
            update { copy(files = files.copy(serial = serial, loading = true, error = null)) }
            val result = terminal.listFiles(serial, target, runAs)
            val entries = FileEntry.parse(result.output)
            val error = if (result.isSuccess || entries.isNotEmpty()) null else result.lines.firstOrNull() ?: "Cannot list $target"
            update {
                copy(files = files.copy(path = if (error == null) target else files.path, entries = if (error == null) entries else files.entries, loading = false, error = error))
            }
        }
    }

    fun openFileEntry(entry: FileEntry) {
        if (entry.canOpen) listFiles(FileEntry.join(state().files.path, entry.name))
    }

    fun filesUp() = listFiles(FileEntry.parent(state().files.path))

    fun setFilesSandbox(enabled: Boolean) {
        val pkg = state().selectedPackage
        val path = if (enabled) "/data/data/$pkg" else "/sdcard"
        update { copy(files = files.copy(runAs = enabled, path = path, entries = emptyList(), error = null)) }
        listFiles(path)
    }

    fun deleteFileEntry(entry: FileEntry) {
        val serial = state().files.serial.ifEmpty { return }
        val path = FileEntry.join(state().files.path, entry.name)
        scope.launch {
            val result = terminal.deleteFile(serial, path, filesPackage())
            log(if (result.isSuccess) "Deleted $path" else "Cannot delete $path: ${result.lines.firstOrNull().orEmpty()}")
            listFiles()
        }
    }

    fun pullFileEntry(entry: FileEntry) {
        val serial = state().files.serial.ifEmpty { return }
        if (entry.isDirectory) {
            log("Folders cannot be pulled, choose a file")
            return
        }
        val remote = FileEntry.join(state().files.path, entry.name)
        val dir = utils.SafeFiles.privateDir(File(filesDir(), BugReport.safeName(serial)))
        scope.launch {
            val result = terminal.pullFile(serial, remote, File(dir, entry.name).absolutePath, filesPackage())
            log(if (result.isSuccess) "Pulled $remote to ${dir.absolutePath}" else "Cannot pull $remote: ${result.lines.firstOrNull().orEmpty()}")
        }
    }

    fun cancelFolderPull() {
        folderPull.cancel()
    }

    /** Copies a device folder to ~/.adbugger/files/<serial>/, skipping files that are already up to date. */
    fun pullFolderEntry(entry: FileEntry) {
        val serial = state().files.serial.ifEmpty { return }
        if (!entry.isDirectory || state().folderPull.running) return
        val runAs = filesPackage()
        val remoteRoot = FileEntry.join(state().files.path, entry.name)
        val localRoot = utils.SafeFiles.privateDir(File(filesDir(), BugReport.safeName(serial)))
        folderPull.start(serial, remoteRoot, localRoot, runAs)
    }

    fun pushFileToCurrentFolder(local: File) {
        val serial = state().files.serial.ifEmpty { return }
        if (!local.isFile) {
            log("Not a file: ${local.name}")
            return
        }
        scope.launch {
            val result = terminal.pushFile(serial, local.absolutePath, state().files.path, filesPackage())
            log(if (result.isSuccess) "Pushed ${local.name} to ${state().files.path}" else "Cannot push ${local.name}: ${result.lines.firstOrNull().orEmpty()}")
            listFiles()
        }
    }
}

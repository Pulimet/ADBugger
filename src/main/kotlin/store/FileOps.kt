package store

import java.io.File
import model.FileEntry

interface FileOps : StoreContext {

    /** Lists [path] on the first target. With the app sandbox switch on, the path is inside the selected package. */
    fun listFiles(path: String? = null) = fileExplorer.listFiles(path)

    fun openFileEntry(entry: FileEntry) = fileExplorer.openFileEntry(entry)

    fun filesUp() = fileExplorer.filesUp()

    fun setFilesSandbox(enabled: Boolean) = fileExplorer.setFilesSandbox(enabled)

    fun deleteFileEntry(entry: FileEntry) = fileExplorer.deleteFileEntry(entry)

    fun pullFileEntry(entry: FileEntry) = fileExplorer.pullFileEntry(entry)

    fun cancelFolderPull() = fileExplorer.cancelFolderPull()

    /** Copies a device folder to ~/.adbugger/files/<serial>/, skipping files that are already up to date. */
    fun pullFolderEntry(entry: FileEntry) = fileExplorer.pullFolderEntry(entry)

    fun pushFileToCurrentFolder(local: File) = fileExplorer.pushFileToCurrentFolder(local)

    fun openPulledFilesFolder() {
        filesDir.mkdirs()
        folderOpener(filesDir)
    }
}

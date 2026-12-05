package model

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

/** Progress of an incremental folder pull. */
data class FolderPullState(
    val running: Boolean = false,
    val remoteRoot: String = "",
    val done: Int = 0,
    val total: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val summary: String = "",
)

object FolderPull {
    const val MAX_DEPTH = 12

    /** Maps a remote file below [remoteRoot] to its place under [localRoot], keeping the folder structure. */
    fun localFile(localRoot: File, remoteRoot: String, remotePath: String): File {
        val rootName = remoteRoot.trimEnd('/').substringAfterLast('/').ifEmpty { "root" }
        val relative = remotePath.removePrefix(remoteRoot.trimEnd('/')).trimStart('/')
        val safeParts = relative.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        return safeParts.fold(File(localRoot, rootName)) { dir, part -> File(dir, part) }
    }

    private fun stamp(millis: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date(millis))

    /** A file is skipped when the copy on disk has the same size and the same modification minute. */
    fun shouldSkip(local: File, entry: FileEntry): Boolean =
        local.isFile && local.length() == entry.size && stamp(local.lastModified()) == entry.modified

    /** The device prints minutes in its local time, which is assumed to match this computer. */
    fun remoteMillis(entry: FileEntry): Long? =
        runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm").parse(entry.modified)?.time }.getOrNull()

    fun summary(state: FolderPullState, cancelled: Boolean): String {
        val pulled = state.done - state.skipped - state.failed
        return (if (cancelled) "Cancelled: " else "Done: ") +
            "$pulled pulled, ${state.skipped} skipped, ${state.failed} failed of ${state.total} files"
    }
}

package store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import model.FileEntry
import model.FolderPull
import model.FolderPullState
import terminal.Terminal
import java.io.File

/** Recursive device folder copy with progress, split out of [AppStore]. */
class FolderPullController(
    private val terminal: Terminal,
    private val scope: CoroutineScope,
    private val state: () -> AppStore.AppState,
    private val update: (AppStore.AppState.() -> AppStore.AppState) -> Unit,
    private val log: (String) -> Unit,
) {
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
    }

    fun start(serial: String, remoteRoot: String, localRoot: File, runAs: String?) {
        update { copy(folderPull = FolderPullState(running = true, remoteRoot = remoteRoot)) }
        job = scope.launch {
            var cancelled = false
            try {
                val files = mutableListOf<Pair<String, FileEntry>>()
                suspend fun walk(dir: String, depth: Int) {
                    if (depth > FolderPull.MAX_DEPTH) return
                    val listing = FileEntry.parse(terminal.listFiles(serial, dir, runAs).output)
                    for (e in listing) {
                        val path = FileEntry.join(dir, e.name)
                        when {
                            e.isLink -> Unit
                            e.isDirectory -> walk(path, depth + 1)
                            else -> files += path to e
                        }
                    }
                }
                walk(remoteRoot, 0)
                update { copy(folderPull = folderPull.copy(total = files.size)) }
                for ((path, e) in files) {
                    val local = FolderPull.localFile(localRoot, remoteRoot, path)
                    var skipped = false
                    var failed = false
                    if (FolderPull.shouldSkip(local, e)) {
                        skipped = true
                    } else {
                        local.parentFile.mkdirs()
                        val result = terminal.pullFile(serial, path, local.absolutePath, runAs)
                        if (result.isSuccess) FolderPull.remoteMillis(e)?.let { local.setLastModified(it) } else failed = true
                    }
                    update {
                        copy(folderPull = folderPull.copy(done = folderPull.done + 1, skipped = folderPull.skipped + if (skipped) 1 else 0, failed = folderPull.failed + if (failed) 1 else 0))
                    }
                }
            } catch (e: CancellationException) {
                cancelled = true
            }
            val summary = FolderPull.summary(state().folderPull, cancelled)
            update { copy(folderPull = folderPull.copy(running = false, summary = summary)) }
            log("$summary (${localRoot.absolutePath})")
        }
    }
}

package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import model.PerfSample
import terminal.Terminal
import java.io.File

/** Performance sampling and CSV export, split out of [AppStore]. */
class PerfController(
    private val terminal: Terminal,
    private val scope: CoroutineScope,
    private val state: () -> AppStore.AppState,
    private val update: (AppStore.AppState.() -> AppStore.AppState) -> Unit,
    private val log: (String) -> Unit,
    private val selectedPackage: () -> String?,
    private val filesDir: () -> File,
    private val folderOpener: (File) -> Unit,
) {
    private var job: Job? = null

    var intervalMs = 2000L

    fun start() {
        if (state().perfRunning) return
        update { copy(perfRunning = true, perfSamples = emptyList()) }
        job = scope.launch {
            val serial = terminal.resolveTargets(state().selectedTargetsList).firstOrNull()
            if (serial == null) {
                log("No device connected")
                update { copy(perfRunning = false) }
                return@launch
            }
            while (true) {
                val pkg = selectedPackage()
                val result = terminal.perfSample(serial, pkg)
                val sample = PerfSample.parse(result.output, pkg, System.currentTimeMillis())
                update { copy(perfSamples = (perfSamples + sample).takeLast(PerfSample.MAX_SAMPLES)) }
                delay(intervalMs)
            }
        }
    }

    fun stop() {
        job?.cancel()
        update { copy(perfRunning = false) }
    }

    /** Saves the collected samples to ~/.adbugger/files/performance and opens the folder. */
    fun exportCsv() {
        val samples = state().perfSamples
        if (samples.isEmpty()) {
            log("No performance samples to export")
            return
        }
        val dir = utils.SafeFiles.privateDir(File(filesDir(), "performance"))
        val file = File(dir, "perf_${System.currentTimeMillis()}.csv")
        utils.SafeFiles.writeTextAtomic(file, PerfSample.csv(samples))
        log("Saved ${samples.size} samples to ${file.absolutePath}")
        folderOpener(dir)
    }
}

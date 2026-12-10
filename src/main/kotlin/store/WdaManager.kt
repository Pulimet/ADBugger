package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import model.ios.IosTarget
import model.ios.WdaConfig
import model.ios.WdaDefaults
import model.ios.WdaPhase
import model.ios.WdaPorts
import model.ios.WdaState
import terminal.ios.IdeviceCommands
import terminal.ios.IosTerminal
import terminal.ios.WdaClient
import terminal.ios.WdaCommands
import java.io.File

/** Runs WebDriverAgent per device: start, port forwarding, connection, health polling and restart. */
class WdaManager(
    private val terminal: IosTerminal,
    private val scope: CoroutineScope,
    private val config: () -> WdaConfig,
    private val current: (String) -> WdaState,
    private val update: (String, WdaState) -> Unit,
    private val log: (String) -> Unit,
    private val clientFactory: (String) -> WdaClient = { WdaClient(it, log) },
    private val pickPorts: (Int) -> List<Int> = { WdaPorts.free(it) },
    private val exists: (String) -> Boolean = { File(it).exists() },
    private val root: String = WdaSetup.defaultRoot(),
    private val readyTimeoutMs: Long = READY_TIMEOUT_MS,
    private val healthMs: Long = HEALTH_MS,
) {
    private class Run(val jobs: MutableList<Job> = mutableListOf(), var client: WdaClient? = null, var restarts: Int = 0)

    private val runs = mutableMapOf<String, Run>()

    /** The client of a device whose runner is ready, or null. */
    fun client(udid: String): WdaClient? = runs[udid]?.client?.takeIf { current(udid).isReady }

    fun start(target: IosTarget) {
        if (runs.containsKey(target.udid)) return
        val run = Run()
        runs[target.udid] = run
        launchRun(target, run)
    }

    fun stop(udid: String) {
        runs.remove(udid)?.let { stopRun(it) }
        update(udid, WdaState())
    }

    fun stopAll() {
        runs.keys.toList().forEach(::stop)
        recordings.keys.toList().forEach(::stopRecording)
    }

    private val recordings = mutableMapOf<String, Job>()

    /** Runs a recording command until [stopRecording]. [onEnd] gets the exit code. */
    fun startRecording(udid: String, command: String, onEnd: (Int) -> Unit) {
        if (recordings.containsKey(udid)) return
        recordings[udid] = scope.launch {
            var code = -1
            try {
                code = terminal.stream(command) { if (it.isNotBlank()) log("Recording: $it") }
            } finally {
                recordings.remove(udid)
                onEnd(code)
            }
        }
    }

    /** Interrupts ffmpeg through [stopCommand] so the file is finished, then cancels the job if it is still running. */
    fun stopRecording(udid: String, stopCommand: String? = null) {
        val job = recordings[udid] ?: return
        if (stopCommand == null) {
            recordings.remove(udid)
            job.cancel()
            return
        }
        scope.launch {
            terminal.run(stopCommand, IosTerminal.TOOL_TIMEOUT_SECONDS)
            delay(RECORD_STOP_GRACE_MS)
            if (job.isActive) job.cancel()
        }
    }

    val isRecording get() = recordings.isNotEmpty()

    private fun stopRun(run: Run) {
        run.jobs.forEach { it.cancel() }
        run.jobs.clear()
        run.client = null
    }

    private fun fail(udid: String, reason: String) {
        runs.remove(udid)?.let { stopRun(it) }
        update(udid, WdaState(WdaPhase.ERROR, reason))
        log("WebDriverAgent: $reason")
    }

    private fun launchRun(target: IosTarget, run: Run) {
        val udid = target.udid
        val cfg = config()
        val project = WdaSetup.projectDir(cfg, root)
        if (!exists(project)) return fail(udid, "WebDriverAgent is not built. Build it in Settings first")
        // An empty team would resolve to the simulator build, which cannot run on a device (xcodebuild code 65)
        if (!target.isSimulator && cfg.teamId.isBlank()) return fail(udid, "Enter a Team ID in Settings and build WebDriverAgent for this device first")
        val derived = WdaCommands.derivedData(root, cfg.tag, if (target.isSimulator) "" else cfg.teamId)
        val ports = pickPorts(PORT_COUNT)
        if (ports.size < PORT_COUNT) return fail(udid, "No free local ports")
        val state = WdaState(WdaPhase.STARTING, apiPort = ports[0], mjpegPort = ports[1])
        update(udid, state)
        val ready = kotlinx.coroutines.CompletableDeferred<Unit>()
        if (!target.isSimulator) {
            run.jobs += launchProxy(udid, ports[0], WdaDefaults.DEVICE_API_PORT)
            run.jobs += launchProxy(udid, ports[1], WdaDefaults.DEVICE_MJPEG_PORT)
        }
        run.jobs += scope.launch {
            val xctestrun = terminal.run(WdaCommands.findXctestrun(derived), IosTerminal.TOOL_TIMEOUT_SECONDS).output.firstOrNull { it.endsWith(".xctestrun") }
            val simPorts = if (target.isSimulator) ports[0] to ports[1] else null
            val code = terminal.stream(WdaCommands.run(project, udid, derived, xctestrun, simPorts)) { line ->
                if (line.contains(WdaDefaults.READY_MARKER)) ready.complete(Unit)
            }
            if (runs[udid] === run) {
                val fallback = !target.isSimulator && !ready.isCompleted
                if (fallback) {
                    log("WebDriverAgent: the Xcode run failed (code $code), trying pymobiledevice3")
                    terminal.stream(WdaCommands.pymobiledeviceRun(udid, cfg.bundlePrefix)) { line ->
                        if (line.contains(WdaDefaults.READY_MARKER)) ready.complete(Unit)
                    }
                }
                if (runs[udid] === run) fail(udid, "The runner stopped (code $code)")
            }
        }
        run.jobs += scope.launch { connect(target, run, state) }
    }

    private fun launchProxy(udid: String, local: Int, device: Int) = scope.launch {
        val code = terminal.stream(IdeviceCommands.proxy(udid, local, device)) { }
        if (runs[udid] != null && code != 0) log("iproxy stopped with code $code. Is it installed?")
    }

    private suspend fun connect(target: IosTarget, run: Run, state: WdaState) {
        val udid = target.udid
        val client = clientFactory(state.baseUrl)
        var waited = 0L
        // /status decides, the output marker can be missed when it is buffered
        while (scope.isActive && waited < readyTimeoutMs && !client.isUp()) {
            delay(POLL_MS)
            waited += POLL_MS
            if (runs[udid] !== run) return
        }
        if (waited >= readyTimeoutMs) return fail(udid, "The runner did not answer within ${readyTimeoutMs / MS} s. Unlock the device and check the checklist")
        if (!openSession(udid, run, client, state)) return
        monitor(target, run, client, state)
    }

    private suspend fun openSession(udid: String, run: Run, client: WdaClient, base: WdaState): Boolean = try {
        val id = client.createSession()
        val size = client.windowSize()
        val scale = runCatching { client.screenScale() }.getOrDefault(1.0)
        run.client = client
        update(udid, base.copy(phase = WdaPhase.READY, sessionId = id, window = size, scale = scale, reason = ""))
        true
    } catch (e: Exception) {
        fail(udid, e.message ?: "Could not open a session")
        false
    }

    // Reconnects when the session is lost and restarts the runner when it is gone
    private suspend fun monitor(target: IosTarget, run: Run, client: WdaClient, base: WdaState) {
        val udid = target.udid
        while (runs[udid] === run) {
            delay(healthMs)
            if (runs[udid] !== run) return
            if (client.isUp()) {
                if (!current(udid).isReady) openSession(udid, run, client, base)
                continue
            }
            run.client = null
            update(udid, base.copy(phase = WdaPhase.STARTING, reason = "Connection lost"))
            if (run.restarts >= MAX_RESTARTS) return fail(udid, "Connection lost and the runner did not come back")
            run.restarts++
            log("WebDriverAgent: connection to ${target.name} lost, restarting")
            val restarts = run.restarts
            runs.remove(udid)?.let { stopRun(it) }
            val fresh = Run(restarts = restarts)
            runs[udid] = fresh
            launchRun(target, fresh)
            return
        }
    }

    companion object {
        const val PORT_COUNT = 2
        const val READY_TIMEOUT_MS = 90_000L
        const val RECORD_STOP_GRACE_MS = 10_000L
        const val HEALTH_MS = 5_000L
        const val POLL_MS = 500L
        const val MAX_RESTARTS = 3
        private const val MS = 1000L
    }
}

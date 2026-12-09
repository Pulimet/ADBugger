package store

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import model.PerfSample
import model.ios.IosApp
import model.ios.IosAppParser
import model.ios.IosBugReport
import model.ios.IosCrash
import model.ios.IosCrashParser
import model.ios.IosDeviceInfoParser
import model.ios.IosLogLevel
import model.ios.IosLogs
import model.ios.IosPerf
import model.ios.IosState
import model.ios.IosTarget
import terminal.ios.DevicectlCommands
import terminal.ios.IdeviceCommands
import terminal.ios.IosTerminal
import terminal.ios.PymdCommands
import terminal.ios.SimctlCommands
import utils.ExportDir
import utils.SafeFiles

/** iOS diagnostics: live logs, crash reports, the performance monitor, sysdiagnose and the bug report bundle. */
class IosDiagnosticsController(
    private val terminal: IosTerminal,
    private val scope: CoroutineScope,
    private val state: () -> IosState,
    private val update: (IosState.() -> IosState) -> Unit,
    private val log: (String) -> Unit,
    private val notify: (title: String, message: String, isError: Boolean) -> Unit,
    private val targets: () -> List<IosTarget>,
    private val selectedApp: () -> IosApp?,
    private val screenshot: suspend (IosTarget, File) -> Boolean,
    private val filesDir: () -> File,
    private val folderOpener: (File) -> Unit,
    private val reportsDir: () -> File = { File(System.getProperty("user.home"), "Library/Logs/DiagnosticReports") },
    private val exportDir: () -> File = { ExportDir.resolve() },
) {
    private var logJob: Job? = null
    private var perfJob: Job? = null
    private var crashJob: Job? = null
    private var knownSimReports: Set<String>? = null
    private val knownDeviceReports = mutableMapOf<String, Set<String>>()

    var perfIntervalMs = PERF_INTERVAL_MS

    private val batcher = LineBatcher(scope) { lines -> update { copy(logs = logs.appendCapped(lines, AppStore.MAX_LOG_LINES)) } }

    // Logs

    fun startStopLogs(level: IosLogLevel, process: String, subsystem: String, text: String, selectedAppOnly: Boolean) {
        if (state().isLogRunning) return stopLogs()
        val list = targets()
        if (list.size != 1) return log(if (list.isEmpty()) "Boot a simulator or connect a device first" else "Please select only one target to start the log")
        val target = list.single()
        update { copy(isLogRunning = true) }
        logJob = scope.launch {
            val command = if (target.isSimulator) {
                val predicate = IosLogs.predicate(level, process, subsystem, text, if (selectedAppOnly) selectedApp()?.path else null)
                SimctlCommands.logStream(target.udid, level.streamLevel, predicate)
            } else {
                val name = if (selectedAppOnly) deviceProcessName(target) else null
                IdeviceCommands.syslog(target.udid, process.trim().ifEmpty { name }, text.trim().ifEmpty { null })
            }
            try {
                val code = terminal.stream(command) { batcher.add(it) }
                if (code == MISSING_TOOL_EXIT) log("idevicesyslog is not installed. Install it with: brew install libimobiledevice")
            } finally {
                update { copy(isLogRunning = false) }
            }
        }
    }

    fun stopLogs() {
        logJob?.cancel()
        update { copy(isLogRunning = false) }
    }

    fun clearLogs() {
        batcher.drain()
        update { copy(logs = emptyList()) }
    }

    fun saveLogs() {
        val lines = state().logs
        if (lines.isEmpty()) return log("No log lines to save")
        val file = ExportDir.uniqueFile(exportDir(), "ios_log_${System.currentTimeMillis()}.txt")
        SafeFiles.writeTextAtomic(file, lines.joinToString("\n") + "\n")
        log("Logs saved to ${file.absolutePath}")
    }

    private suspend fun deviceProcessName(target: IosTarget): String? {
        val app = selectedApp() ?: return null
        val processes = IosAppParser.parseProcesses(terminal.run(DevicectlCommands.processes(target.udid), IosTerminal.LIST_TIMEOUT_SECONDS).output)
        val pid = IosAppParser.pidOf(app, processes) ?: return null
        return processes.firstOrNull { it.first == pid }?.second?.substringAfterLast('/')
    }

    // Crash reports

    fun startCrashWatch() {
        if (crashJob?.isActive == true) return
        crashJob = scope.launch {
            var round = 0
            while (true) {
                runCatching { pollSimulatorReports() }
                if (round++ % DEVICE_CRASH_EVERY == 0) runCatching { pollDeviceReports() }
                delay(CRASH_POLL_MS)
            }
        }
    }

    fun stopCrashWatch() {
        crashJob?.cancel()
        knownSimReports = null
        knownDeviceReports.clear()
    }

    private fun ipsFiles(dir: File) = dir.listFiles { f -> f.isFile && f.name.endsWith(".ips") }.orEmpty().toList()

    private fun pollSimulatorReports() {
        val files = ipsFiles(reportsDir())
        val known = knownSimReports
        knownSimReports = files.map { it.name }.toSet()
        if (known == null) return
        files.filter { it.name !in known }.forEach { file ->
            val text = file.readText()
            // The report text has escaped slashes, so the parsed process path decides
            IosCrashParser.parse(file.name, text, file.absolutePath)?.takeIf { it.isSimulator }?.let { onCrash(it) }
        }
    }

    private suspend fun pollDeviceReports() {
        for (target in targets().filter { !it.isSimulator }) {
            val dir = SafeFiles.privateDir(File(filesDir(), "ios-crashes/${target.udid}"))
            if (!terminal.run(IdeviceCommands.crashReports(target.udid, dir.absolutePath), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess) continue
            val files = ipsFiles(dir)
            val known = knownDeviceReports[target.udid]
            knownDeviceReports[target.udid] = files.map { it.name }.toSet()
            if (known == null) continue
            files.filter { it.name !in known }.forEach { file ->
                IosCrashParser.parse(file.name, file.readText(), file.absolutePath)?.let { onCrash(it) }
            }
        }
    }

    private fun onCrash(crash: IosCrash) {
        update { copy(crashes = (listOf(crash) + crashes).take(MAX_CRASHES)) }
        notify("App crashed", crash.summary.ifEmpty { crash.fileName }, true)
        if (state().isLogRunning) batcher.add("${IosLogs.CRASH_MARK}: ${crash.summary}")
    }

    fun copyCrash(crash: IosCrash) {
        val text = runCatching { File(crash.path).readText() }.getOrNull() ?: return log("Crash report ${crash.fileName} is no longer available")
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        log("Copied crash report of ${crash.app}")
    }

    fun clearCrashes() = update { copy(crashes = emptyList()) }

    // Performance

    fun startPerf() {
        if (state().isPerfRunning) return
        val target = targets().firstOrNull() ?: return log("Boot a simulator or connect a device first")
        update { copy(isPerfRunning = true, perfSamples = emptyList(), perfNote = "") }
        perfJob = scope.launch {
            try {
                while (true) {
                    val sample = if (target.isSimulator) simulatorSample(target) else deviceSample(target)
                    update { copy(perfSamples = (perfSamples + sample).takeLast(PerfSample.MAX_SAMPLES)) }
                    delay(perfIntervalMs)
                }
            } finally {
                update { copy(isPerfRunning = false) }
            }
        }
    }

    fun stopPerf() {
        perfJob?.cancel()
        update { copy(isPerfRunning = false) }
    }

    private suspend fun simulatorSample(target: IosTarget): PerfSample {
        val bundle = selectedApp()?.bundleId
        val (host, launchctl) = coroutineScope {
            val h = async { terminal.run(IosPerf.HOST_PROCESSES, IosTerminal.TOOL_TIMEOUT_SECONDS) }
            val l = async { if (bundle != null) terminal.run(SimctlCommands.launchctlList(target.udid), IosTerminal.TOOL_TIMEOUT_SECONDS) else null }
            h.await() to l.await()
        }
        val pid = bundle?.let { b -> launchctl?.let { IosPerf.simAppPid(it.output, b) } }
        val app = pid?.let { IosPerf.parsePs(terminal.run(IosPerf.psForPid(it), IosTerminal.TOOL_TIMEOUT_SECONDS).output) }
        update { copy(perfNote = if (bundle != null && pid == null) "${selectedApp()?.name ?: bundle} is not running" else "") }
        return PerfSample(
            time = System.currentTimeMillis(),
            cpuTotal = IosPerf.simulatorCpu(host.output, target.udid),
            appCpu = app?.first,
            memoryMb = app?.second,
        )
    }

    private suspend fun deviceSample(target: IosTarget): PerfSample {
        val app = selectedApp()
        val (processes, battery, temperature) = coroutineScope {
            val p = async { if (app != null) terminal.run(DevicectlCommands.processes(target.udid), IosTerminal.LIST_TIMEOUT_SECONDS) else null }
            val b = async { terminal.ideviceInfo(target.udid, IdeviceCommands.BATTERY_DOMAIN) }
            val t = async { terminal.run(PymdCommands.battery(), IosTerminal.LIST_TIMEOUT_SECONDS) }
            Triple(p.await(), b.await(), t.await())
        }
        val parsed = processes?.let { IosAppParser.parseProcesses(it.output) }.orEmpty()
        val pid = app?.let { IosAppParser.pidOf(it, parsed) }
        val name = parsed.firstOrNull { it.first == pid }?.second?.substringAfterLast('/')
        var reading: IosPerf.DeviceReading? = null
        var note = ""
        if (app != null && pid == null) note = "${app.name} is not running"
        else if (app != null) {
            val sysmon = terminal.run(PymdCommands.sysmon(), IosTerminal.LIST_TIMEOUT_SECONDS)
            reading = if (sysmon.isSuccess) IosPerf.parseSysmon(sysmon.output, name, pid) else null
            if (reading == null) note = "CPU and memory need pymobiledevice3 and, on iOS 17 and newer, a tunnel: sudo pymobiledevice3 remote tunneld"
        }
        update { copy(perfNote = note) }
        return PerfSample(
            time = System.currentTimeMillis(),
            appCpu = reading?.cpu,
            memoryMb = reading?.memoryMb,
            batteryLevel = if (battery.isSuccess) IosPerf.parseBatteryLevel(IosDeviceInfoParser.keyValues(battery.output)) else null,
            temperature = if (temperature.isSuccess) IosPerf.parseTemperature(temperature.output) else null,
        )
    }

    fun exportPerfCsv() {
        val samples = state().perfSamples
        if (samples.isEmpty()) return log("No performance samples to export")
        val dir = SafeFiles.privateDir(File(filesDir(), "performance"))
        val file = File(dir, "perf_ios_${System.currentTimeMillis()}.csv")
        SafeFiles.writeTextAtomic(file, PerfSample.csv(samples))
        log("Saved ${samples.size} samples to ${file.absolutePath}")
        folderOpener(dir)
    }

    // Diagnostics

    /** A simulator diagnose or a device sysdiagnose. Both take minutes. */
    fun diagnose() {
        if (state().isDiagnosing) return
        val list = targets()
        if (list.isEmpty()) return log("Boot a simulator or connect a device first")
        val stamp = System.currentTimeMillis()
        update { copy(isDiagnosing = true) }
        scope.launch {
            try {
                list.forEach { target ->
                    val dir = SafeFiles.privateDir(File(exportDir(), "ios_diagnose_${model.BugReport.safeName(target.name)}_$stamp"))
                    log("Collecting diagnostics of ${target.name}, this can take several minutes")
                    val command = if (target.isSimulator) SimctlCommands.diagnose(dir.absolutePath)
                    else DevicectlCommands.sysdiagnose(target.udid, dir.absolutePath)
                    val result = terminal.run(command, DIAGNOSE_TIMEOUT_SECONDS)
                    if (result.isSuccess) {
                        log("Diagnostics of ${target.name} saved to ${dir.absolutePath}")
                        folderOpener(dir)
                    } else {
                        log("Diagnostics of ${target.name} failed: ${result.lines.lastOrNull().orEmpty()}")
                    }
                }
            } finally {
                update { copy(isDiagnosing = false) }
            }
        }
    }

    /** One zip per target: screenshot, the last log lines, device info and the selected app version. */
    fun createBugReport() {
        val list = targets()
        if (list.isEmpty()) return log("No iOS target for the bug report")
        val stamp = System.currentTimeMillis()
        scope.launch {
            list.forEach { target ->
                val shot = File.createTempFile("adbugger_ios_report", ".png")
                try {
                    val hasShot = screenshot(target, shot) && shot.length() > 0
                    val logs = state().logs.ifEmpty {
                        if (target.isSimulator) terminal.run(SimctlCommands.logShow(target.udid, model.BugReport.LOG_LINES), IosTerminal.LIST_TIMEOUT_SECONDS).output
                        else emptyList()
                    }
                    val app = selectedApp()
                    val version = if (app == null) listOf("No app selected")
                    else listOf(app.bundleId, "version=${app.version}", "build=${app.build}")
                    val info = state().info[target.udid]?.summary.orEmpty()
                    val file = ExportDir.uniqueFile(exportDir(), IosBugReport.fileName(target, stamp))
                    model.BugReport.write(file, IosBugReport.entries(target, version, logs, info), if (hasShot) mapOf("screenshot.png" to shot) else emptyMap())
                    log("Bug report saved to ${file.absolutePath}")
                } catch (e: java.io.IOException) {
                    log("Bug report failed for ${target.name}: ${e.message}")
                } finally {
                    shot.delete()
                }
            }
        }
    }

    private companion object {
        const val PERF_INTERVAL_MS = 2000L
        const val CRASH_POLL_MS = 5000L
        const val DEVICE_CRASH_EVERY = 6
        const val MAX_CRASHES = 50
        const val DIAGNOSE_TIMEOUT_SECONDS = 900L
        const val MISSING_TOOL_EXIT = 127
    }
}

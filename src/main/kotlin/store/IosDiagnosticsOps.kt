package store

import model.ios.IosCrash
import model.ios.IosLogLevel

/** iOS diagnostics entry points for the Logs and Performance pages. The work is in [IosDiagnosticsController]. */
interface IosDiagnosticsOps : IosInputOps {
    val iosDiagnostics: IosDiagnosticsController?

    fun startStopIosLogs(level: IosLogLevel, process: String, subsystem: String, text: String, selectedAppOnly: Boolean) {
        iosDiagnostics?.startStopLogs(level, process, subsystem, text, selectedAppOnly)
    }

    fun clearIosLogs() { iosDiagnostics?.clearLogs() }

    fun saveIosLogs() { iosDiagnostics?.saveLogs() }

    fun startIosCrashWatch() { iosDiagnostics?.startCrashWatch() }

    fun stopIosCrashWatch() { iosDiagnostics?.stopCrashWatch() }

    fun copyIosCrash(crash: IosCrash) { iosDiagnostics?.copyCrash(crash) }

    fun clearIosCrashes() { iosDiagnostics?.clearCrashes() }

    fun startIosPerf() { iosDiagnostics?.startPerf() }

    fun stopIosPerf() { iosDiagnostics?.stopPerf() }

    fun exportIosPerfCsv() { iosDiagnostics?.exportPerfCsv() }

    fun iosDiagnose() { iosDiagnostics?.diagnose() }

    fun iosCreateBugReport() { iosDiagnostics?.createBugReport() }
}

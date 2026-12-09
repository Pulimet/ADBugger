package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import model.BugReport

/** Minimum level of the simulator log stream. */
enum class IosLogLevel(val label: String, val streamLevel: String, val predicate: String? = null) {
    DEBUG("Debug", "debug"),
    INFO("Info", "info"),
    DEFAULT("Default", "default"),
    ERROR("Error", "default", "(messageType == error OR messageType == fault)"),
}

object IosLogs {
    /** An NSPredicate string literal: backslashes and double quotes are escaped. */
    private fun literal(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /** The predicate for `log stream`, or null when nothing narrows the log. Blank fields are ignored. */
    fun predicate(level: IosLogLevel, process: String, subsystem: String, text: String, appPath: String? = null): String? {
        val parts = buildList {
            appPath?.takeIf { it.isNotBlank() }?.let { add("processImagePath BEGINSWITH ${literal(it)}") }
            process.trim().takeIf { it.isNotEmpty() }?.let { add("process == ${literal(it)}") }
            subsystem.trim().takeIf { it.isNotEmpty() }?.let { add("subsystem == ${literal(it)}") }
            text.trim().takeIf { it.isNotEmpty() }?.let { add("eventMessage CONTAINS[c] ${literal(it)}") }
            level.predicate?.let { add(it) }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" AND ")
    }

    /** Marks a line the app adds itself when a crash report appears. */
    const val CRASH_MARK = "!!! CRASH"

    enum class Severity { DEBUG, INFO, NORMAL, WARNING, ERROR }

    // Compact style: "2026-12-09 12:00:00.123 Df  Process[12:34] msg", the code is Db, I, Df, E or F
    private val compact = Regex("""^\d{4}-\d{2}-\d{2}\s+\S+\s+(Db|I|Df|E|F)\s""")

    // idevicesyslog: "Dec  9 12:00:00 iPhone Process(Framework)[123] <Notice>: msg"
    private val syslog = Regex("""<(Debug|Info|Notice|Warning|Error|Critical|Alert|Emergency)>""")

    fun severity(line: String): Severity {
        compact.find(line)?.let {
            return when (it.groupValues[1]) {
                "Db" -> Severity.DEBUG
                "I" -> Severity.INFO
                "E", "F" -> Severity.ERROR
                else -> Severity.NORMAL
            }
        }
        return when (syslog.find(line)?.groupValues?.get(1)) {
            "Debug" -> Severity.DEBUG
            "Info" -> Severity.INFO
            "Warning" -> Severity.WARNING
            "Error", "Critical", "Alert", "Emergency" -> Severity.ERROR
            else -> Severity.NORMAL
        }
    }
}

/** A crash report of an iOS app, read from the header of an .ips file. */
data class IosCrash(
    val fileName: String,
    val app: String,
    val bundleId: String = "",
    val exception: String = "",
    val time: String = "",
    val isSimulator: Boolean = false,
    val path: String = "",
) {
    val summary get() = listOf(app, exception).filter { it.isNotEmpty() }.joinToString(": ")
}

object IosCrashParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonElement?.str(key: String) = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun parse(text: String): JsonObject? = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

    /** Reports of the iOS platform have a header and a body, each a JSON document, the header on the first line. */
    fun parse(fileName: String, text: String, path: String = ""): IosCrash? {
        val header = parse(text.substringBefore('\n')) ?: return null
        val app = header.str("app_name").ifEmpty { header.str("name") }
        if (app.isEmpty()) return null
        val body = parse(text.substringAfter('\n', ""))
        val exception = body?.get("exception").let { exc ->
            val type = exc.str("type")
            val signal = exc.str("signal")
            if (signal.isEmpty()) type else "$type ($signal)"
        }
        val procPath = body.str("procPath")
        return IosCrash(
            fileName = fileName,
            app = app,
            bundleId = header.str("bundleID"),
            exception = exception,
            time = header.str("timestamp"),
            isSimulator = procPath.contains("/CoreSimulator/Devices/"),
            path = path,
        )
    }

    /** True when the report was written by a process of the simulator with [udid]. */
    fun belongsToSimulator(text: String, udid: String) = text.contains("/CoreSimulator/Devices/$udid/")
}

object IosPerf {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** The pid of a running app in `launchctl list` output: `PID Status UIKitApplication:<bundle>[...]`. */
    fun simAppPid(launchctl: List<String>, bundleId: String): Int? {
        val label = "UIKitApplication:$bundleId["
        return launchctl.firstNotNullOfOrNull { line ->
            val parts = line.trim().split(Regex("\\s+"), limit = 3)
            if (parts.size == 3 && parts[2].startsWith(label)) parts[0].toIntOrNull() else null
        }
    }

    const val HOST_PROCESSES = "ps -axo %cpu=,command="

    /** `ps -o %cpu=,rss= -p <pid>` output to (cpu percent, resident MB). */
    fun parsePs(lines: List<String>): Pair<Double, Double>? {
        val parts = lines.firstOrNull { it.isNotBlank() }?.trim()?.split(Regex("\\s+")) ?: return null
        val cpu = parts.getOrNull(0)?.toDoubleOrNull() ?: return null
        val rssKb = parts.getOrNull(1)?.toDoubleOrNull() ?: return null
        return cpu to rssKb / KB_PER_MB
    }

    fun psForPid(pid: Int) = "ps -o %cpu=,rss= -p $pid"

    /** Sum of the CPU of the host processes that run from the data folder of the simulator [udid]. */
    fun simulatorCpu(psOutput: List<String>, udid: String): Double? {
        val own = psOutput.filter { it.contains("/CoreSimulator/Devices/$udid/") }
        if (own.isEmpty()) return null
        return own.sumOf { it.trim().substringBefore(' ').toDoubleOrNull() ?: 0.0 }
    }

    data class DeviceReading(val cpu: Double?, val memoryMb: Double?)

    /** pymobiledevice3 sysmon: a JSON list of processes. The app is found by [name] or [pid]. */
    fun parseSysmon(lines: List<String>, name: String?, pid: Int?): DeviceReading? {
        val text = lines.joinToString("\n")
        val start = text.indexOfFirst { it == '[' }.takeIf { it >= 0 } ?: return null
        val array = runCatching { json.parseToJsonElement(text.substring(start, text.lastIndexOf(']') + 1)) as? JsonArray }.getOrNull() ?: return null
        val rows = array.mapNotNull { it as? JsonObject }.filter {
            (pid != null && it["pid"]?.let { p -> (p as? JsonPrimitive)?.contentOrNull } == pid.toString()) ||
                (name != null && it.str("name") == name)
        }
        if (rows.isEmpty()) return null
        fun number(key: String) = rows.mapNotNull { (it[key] as? JsonPrimitive)?.doubleOrNull }.takeIf { it.isNotEmpty() }?.sum()
        return DeviceReading(number("cpuUsage"), number("memResidentSize")?.div(BYTES_PER_MB))
    }

    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    /** Battery temperature in degrees Celsius from `diagnostics battery single`, which reports hundredths. */
    fun parseTemperature(lines: List<String>): Double? {
        val text = lines.joinToString("\n")
        val value = Regex("\"Temperature\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        return value / 100.0
    }

    /** Battery level in percent from `ideviceinfo -q com.apple.mobile.battery`. */
    fun parseBatteryLevel(keyValues: List<Pair<String, String>>): Int? =
        keyValues.firstOrNull { it.first == "BatteryCurrentCapacity" }?.second?.trim()?.toIntOrNull()

    private const val KB_PER_MB = 1024.0
    private const val BYTES_PER_MB = 1024.0 * 1024.0
}

/** What goes into an iOS bug report bundle and how it is named. */
object IosBugReport {
    fun fileName(target: IosTarget, stamp: Long) = BugReport.fileName(target.name, stamp)

    fun entries(target: IosTarget, appVersion: List<String>, logs: List<String>, info: List<Pair<String, String>>): Map<String, ByteArray> =
        buildMap {
            put("device_info.txt", BugReport.text(info.map { "${it.first}: ${it.second}" }))
            put("app_version.txt", BugReport.text(appVersion))
            put("log.txt", BugReport.text(BugReport.lastLines(logs)))
            put("target.txt", BugReport.text(listOf("${target.name} (${target.udid})", target.kind.name)))
        }
}

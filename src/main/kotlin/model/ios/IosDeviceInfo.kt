package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.util.Locale

/** What the Devices card and the Properties page show for one iOS target. */
data class IosDeviceInfo(
    /** Label and value pairs for the Devices card. */
    val summary: List<Pair<String, String>> = emptyList(),
    val properties: List<Pair<String, String>> = emptyList(),
    val features: List<String> = emptyList(),
)

object IosDeviceInfoParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** `Key: Value` lines as printed by ideviceinfo. Lines without a colon are skipped. */
    fun keyValues(lines: List<String>): List<Pair<String, String>> = lines.mapNotNull { line ->
        val index = line.indexOf(':')
        if (index <= 0) null else line.substring(0, index).trim() to line.substring(index + 1).trim()
    }

    private fun details(lines: List<String>): JsonObject? = runCatching {
        json.parseToJsonElement(lines.joinToString("\n")).jsonObject["result"] as? JsonObject
    }.getOrNull()

    /** Capability names from `devicectl device info details`. */
    fun capabilities(lines: List<String>): List<String> =
        (details(lines)?.get("capabilities") as? JsonArray).orEmpty()
            .mapNotNull { ((it as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull }
            .sorted()

    /** Fallback for the property list when ideviceinfo is not installed. */
    fun detailProperties(lines: List<String>): List<Pair<String, String>> {
        val result = details(lines) ?: return emptyList()
        return listOf("deviceProperties", "hardwareProperties", "connectionProperties").flatMap { group ->
            (result[group] as? JsonObject)?.entries.orEmpty().mapNotNull { (key, value) -> flatten(key, value) }
        }
    }

    private fun flatten(key: String, value: JsonElement): Pair<String, String>? = when (value) {
        is JsonNull -> null
        is JsonPrimitive -> value.contentOrNull?.let { key to it }
        else -> key to value.toString()
    }

    fun simulatorSummary(target: IosTarget, home: String) = listOf(
        "Name" to target.name,
        "Model" to target.model,
        "Runtime" to target.osVersion,
        "UDID" to target.udid,
        "State" to target.state,
        "Data path" to "$home/Library/Developer/CoreSimulator/Devices/${target.udid}/data",
    ).filter { it.second.isNotBlank() }

    fun deviceSummary(
        target: IosTarget,
        info: Map<String, String>,
        battery: Map<String, String>,
        disk: Map<String, String>,
    ) = listOf(
        "Name" to target.name,
        "Model" to target.model,
        "iOS" to (info["ProductVersion"] ?: target.osVersion),
        "UDID" to target.udid,
        "Connection" to if (target.connection == IosConnection.NETWORK) "Wi-Fi" else "USB",
        "Battery" to battery["BatteryCurrentCapacity"].orEmpty().let { if (it.isEmpty()) "" else "$it%" },
        "Storage" to storage(disk["TotalDataCapacity"], disk["TotalDataAvailable"]),
        "Wi-Fi address" to info["WiFiAddress"].orEmpty(),
    ).filter { it.second.isNotBlank() }

    /** "used of total" from byte counts, or an empty string. */
    fun storage(total: String?, available: String?): String {
        val totalBytes = total?.toLongOrNull() ?: return ""
        val availableBytes = available?.toLongOrNull() ?: return ""
        fun gb(bytes: Long) = "%.1f GB".format(Locale.US, bytes / 1_000_000_000.0)
        return "${gb(totalBytes - availableBytes)} of ${gb(totalBytes)}"
    }
}

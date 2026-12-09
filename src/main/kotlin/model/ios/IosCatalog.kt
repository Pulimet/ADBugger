package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

data class IosDeviceType(val identifier: String, val name: String)

data class IosRuntime(val identifier: String, val name: String)

/** What a new simulator can be made of. */
data class IosCatalog(
    val deviceTypes: List<IosDeviceType> = emptyList(),
    val runtimes: List<IosRuntime> = emptyList(),
)

object IosCatalogParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.list(key: String) = (get(key) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    /** Parses `simctl list devicetypes runtimes -j`: iPhone and iPad types, available iOS runtimes (newest first). */
    fun parse(lines: List<String>): IosCatalog {
        val root = runCatching { json.parseToJsonElement(lines.joinToString("\n")).jsonObject }.getOrNull() ?: return IosCatalog()
        val types = root.list("devicetypes")
            .filter { it.str("identifier").contains("SimDeviceType.iPhone") || it.str("identifier").contains("SimDeviceType.iPad") }
            .map { IosDeviceType(it.str("identifier"), it.str("name")) }
        val runtimes = root.list("runtimes")
            .filter { it.str("identifier").contains("SimRuntime.iOS-") && (it["isAvailable"] as? JsonPrimitive)?.contentOrNull != "false" }
            .map { IosRuntime(it.str("identifier"), it.str("name").ifEmpty { IosTargetParser.runtimeLabel(it.str("identifier")) }) }
            .sortedByDescending { runtime -> runtime.identifier.substringAfter("iOS-").split('-').map { it.toIntOrNull() ?: 0 }.fold(0L) { acc, n -> acc * 1000 + n } }
        return IosCatalog(types, runtimes)
    }
}

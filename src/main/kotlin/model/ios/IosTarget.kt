package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

enum class IosTargetKind { SIMULATOR, DEVICE }

enum class IosConnection { USB, NETWORK }

/** An iOS simulator or a real device. [udid] identifies it for every command. */
data class IosTarget(
    val udid: String,
    val name: String,
    val kind: IosTargetKind,
    /** Simulator: Booted, Shutdown... Real device: connected or disconnected. */
    val state: String = "",
    val osVersion: String = "",
    val model: String = "",
    val connection: IosConnection? = null,
    /** Simulator runtime identifier, for example com.apple.CoreSimulator.SimRuntime.iOS-17-5. */
    val runtime: String = "",
) {
    val isBooted get() = kind == IosTargetKind.SIMULATOR && state == "Booted"
    val isSimulator get() = kind == IosTargetKind.SIMULATOR
}

object IosTargetParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonElement?.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject

    private fun JsonElement?.str(key: String): String =
        ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun parseRoot(lines: List<String>): JsonObject? =
        runCatching { json.parseToJsonElement(lines.joinToString("\n")).jsonObject }.getOrNull()

    /** "com.apple.CoreSimulator.SimRuntime.iOS-17-5" -> "iOS 17.5". */
    fun runtimeLabel(runtime: String): String {
        val tail = runtime.substringAfterLast("SimRuntime.", runtime)
        val os = tail.substringBefore('-')
        val version = tail.substringAfter('-', "").replace('-', '.')
        return listOf(os, version).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** Parses `simctl list devices -j`. Unavailable simulators are skipped. */
    fun parseSimulators(lines: List<String>): List<IosTarget> {
        val devices = parseRoot(lines)?.obj("devices") ?: return emptyList()
        return devices.flatMap { (runtime, list) ->
            (list as? JsonArray).orEmpty().mapNotNull { item ->
                val udid = item.str("udid")
                val available = ((item as? JsonObject)?.get("isAvailable") as? JsonPrimitive)?.contentOrNull
                if (udid.isEmpty() || available == "false") return@mapNotNull null
                IosTarget(
                    udid = udid,
                    name = item.str("name"),
                    kind = IosTargetKind.SIMULATOR,
                    state = item.str("state"),
                    osVersion = runtimeLabel(runtime),
                    model = item.str("deviceTypeIdentifier").substringAfterLast('.').replace('-', ' '),
                    runtime = runtime,
                )
            }
        }
    }

    /** Parses `devicectl list devices -j -`. Devices that are not reachable and simulated devices are skipped. */
    fun parseDevices(lines: List<String>): List<IosTarget> {
        val devices = parseRoot(lines)?.obj("result")?.get("devices") as? JsonArray ?: return emptyList()
        return devices.mapNotNull { item ->
            val connection = item.obj("connectionProperties")
            if (connection.str("tunnelState") == "unavailable") return@mapNotNull null
            val hardware = item.obj("hardwareProperties")
            // Newer devicectl also lists simulators, which are handled by simctl
            if (hardware.str("reality") == "simulated") return@mapNotNull null
            val platform = hardware.str("platform")
            if (platform.isNotEmpty() && platform != "iOS" && platform != "iPadOS") return@mapNotNull null
            val udid = hardware.str("udid").ifEmpty { item.str("identifier") }
            if (udid.isEmpty()) return@mapNotNull null
            val props = item.obj("deviceProperties")
            IosTarget(
                udid = udid,
                name = props.str("name").ifEmpty { hardware.str("marketingName") },
                kind = IosTargetKind.DEVICE,
                state = connection.str("tunnelState").ifEmpty { "connected" },
                osVersion = props.str("osVersionNumber"),
                model = hardware.str("marketingName").ifEmpty { hardware.str("productType") },
                connection = if (connection.str("transportType") == "wired") IosConnection.USB else IosConnection.NETWORK,
            )
        }
    }
}

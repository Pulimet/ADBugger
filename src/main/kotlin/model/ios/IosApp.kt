package model.ios

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** An app installed on a simulator or a real device. */
data class IosApp(
    val bundleId: String,
    val name: String,
    val version: String = "",
    val build: String = "",
    val isSystem: Boolean = false,
    /** Simulator only: the .app folder and the data container on the host. */
    val path: String = "",
    val dataContainer: String = "",
)

enum class IosAppFilter { USER, SYSTEM, ALL }

/** Bundle ids are reverse-DNS names. Anything else is never put into a command. */
object IosBundleId {
    private val SAFE = Regex("[A-Za-z0-9.\\-_]{1,155}")

    fun isValid(value: String) = SAFE.matches(value)
}

object IosAppParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun root(lines: List<String>): JsonObject? =
        runCatching { json.parseToJsonElement(lines.joinToString("\n")).jsonObject }.getOrNull()

    private fun fileUrlToPath(url: String) = url.removePrefix("file://")

    /** Parses `simctl listapps` after `plutil -convert json`: an object keyed by bundle id. */
    fun parseSimulatorApps(lines: List<String>): List<IosApp> =
        root(lines).orEmpty().mapNotNull { (key, value) ->
            val app = value as? JsonObject ?: return@mapNotNull null
            val id = app.str("CFBundleIdentifier").ifEmpty { key }
            IosApp(
                bundleId = id,
                name = app.str("CFBundleDisplayName").ifEmpty { app.str("CFBundleName") }.ifEmpty { id },
                version = app.str("CFBundleShortVersionString"),
                build = app.str("CFBundleVersion"),
                isSystem = app.str("ApplicationType") == "System",
                path = app.str("Path"),
                dataContainer = fileUrlToPath(app.str("DataContainer")).trimEnd('/'),
            )
        }.sortedBy { it.name.lowercase() }

    /** Parses `devicectl device info apps -j -`. */
    fun parseDeviceApps(lines: List<String>): List<IosApp> {
        val apps = root(lines)?.get("result")?.let { it as? JsonObject }?.get("apps") as? JsonArray ?: return emptyList()
        return apps.mapNotNull { item ->
            val app = item as? JsonObject ?: return@mapNotNull null
            val id = app.str("bundleIdentifier")
            if (id.isEmpty()) return@mapNotNull null
            IosApp(
                bundleId = id,
                name = app.str("name").ifEmpty { id },
                version = app.str("version"),
                build = app.str("bundleVersion"),
                // User apps are the removable ones, Apple apps that can be deleted are still Apple apps
                isSystem = id.startsWith("com.apple.") || (app["removable"] as? JsonPrimitive)?.contentOrNull == "false",
                path = fileUrlToPath(app.str("url")),
            )
        }.sortedBy { it.name.lowercase() }
    }

    /** Parses `devicectl device info processes -j -` to (pid, executable path) pairs. */
    fun parseProcesses(lines: List<String>): List<Pair<Int, String>> {
        val list = root(lines)?.get("result")?.let { it as? JsonObject }?.get("runningProcesses") as? JsonArray ?: return emptyList()
        return list.mapNotNull { item ->
            val p = item as? JsonObject ?: return@mapNotNull null
            val pid = p.str("processIdentifier").toIntOrNull() ?: return@mapNotNull null
            pid to fileUrlToPath(p.str("executable"))
        }
    }

    /** The pid of the running app whose bundle folder is [app], or null. */
    fun pidOf(app: IosApp, processes: List<Pair<Int, String>>): Int? {
        val bundle = app.path.trimEnd('/')
        if (bundle.isEmpty()) return null
        return processes.firstOrNull { it.second.startsWith("$bundle/") }?.first
    }
}

fun List<IosApp>.filtered(filter: IosAppFilter, query: String): List<IosApp> {
    val q = query.trim().lowercase()
    return filter {
        when (filter) {
            IosAppFilter.USER -> !it.isSystem
            IosAppFilter.SYSTEM -> it.isSystem
            IosAppFilter.ALL -> true
        } && (q.isEmpty() || it.name.lowercase().contains(q) || it.bundleId.lowercase().contains(q))
    }
}

/** Checks that a build can be installed on the chosen kind of target. */
object IosInstallCheck {
    /** Parses the JSON array printed by [terminal.ios.SimctlCommands.supportedPlatforms]. */
    fun platforms(lines: List<String>): List<String> =
        runCatching { (Json.parseToJsonElement(lines.joinToString("\n")) as JsonArray).map { (it as JsonPrimitive).content } }
            .getOrDefault(emptyList())

    /** Returns an error message, or null when [path] suits the target. [platforms] are the Info.plist CFBundleSupportedPlatforms. */
    fun validate(path: String, isSimulator: Boolean, platforms: List<String>): String? {
        val lower = path.trimEnd('/').lowercase()
        return when {
            lower.endsWith(".ipa") ->
                if (isSimulator) "An .ipa is built for real devices. Pick a simulator .app instead." else null
            lower.endsWith(".app") -> when {
                !isSimulator -> "A real device needs an .ipa."
                platforms.isNotEmpty() && "iPhoneSimulator" !in platforms -> "This .app is not built for the simulator."
                else -> null
            }
            else -> "Choose an .app folder or an .ipa file."
        }
    }
}

/** Simulator privacy services, read from the `simctl privacy` help so new Xcode versions show up without a release. */
object IosPrivacyParser {
    private val line = Regex("""^\s+([a-z][a-z\-]*) - (.+)$""")
    private val actions = setOf("grant", "revoke", "reset")

    fun parseServices(help: List<String>): List<Pair<String, String>> {
        val start = help.indexOfFirst { it.trim() == "service" }
        if (start < 0) return emptyList()
        return help.drop(start + 1).takeWhile { !it.trim().startsWith("bundle identifier") }
            .mapNotNull { line.find(it)?.destructured?.let { (id, text) -> id to text.trim() } }
            .filter { it.first !in actions }
    }
}

/** Where the files of a simulator app live and which of them are worth showing. */
object IosAppFiles {
    data class Entry(val name: String, val path: String, val kind: Kind)

    enum class Kind { PREFERENCE, DATABASE, OTHER }

    fun classify(name: String): Kind {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".plist") -> Kind.PREFERENCE
            lower.endsWith(".sqlite") || lower.endsWith(".db") || lower.endsWith(".sqlite3") ||
                lower.endsWith("-wal") || lower.endsWith("-shm") -> Kind.DATABASE
            else -> Kind.OTHER
        }
    }

    /** Relative paths from `devicectl device info files -j -`. */
    fun devicePaths(lines: List<String>): List<String> {
        val root = runCatching { Json.parseToJsonElement(lines.joinToString("\n")) as? JsonObject }.getOrNull()
        val files = (root?.get("result") as? JsonObject)?.get("files") as? JsonArray ?: return emptyList()
        return files.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            ((o["relativePath"] ?: o["name"]) as? JsonPrimitive)?.contentOrNull
        }
    }

    /** Preferences, plus databases and their sidecar files, from relative paths inside a data container. */
    fun interesting(relativePaths: List<String>): List<Entry> =
        relativePaths.map { Entry(it.substringAfterLast('/'), it, classify(it)) }
            .filter { it.kind != Kind.OTHER }
            .filter { it.kind == Kind.DATABASE || it.path.startsWith("Library/Preferences/") }
            .sortedWith(compareBy({ it.kind }, { it.path.lowercase() }))
}

/** Arguments (split on whitespace) and KEY=VALUE environment lines typed in the launcher. */
object IosLaunchSpec {
    data class Parsed(val args: List<String>, val env: Map<String, String>, val error: String? = null)

    fun parse(argsText: String, envText: String): Parsed {
        val args = argsText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val env = linkedMapOf<String, String>()
        for (line in envText.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            val key = line.substringBefore('=').trim()
            if ('=' !in line || !terminal.ios.SimctlCommands.isValidEnvKey(key)) return Parsed(emptyList(), emptyMap(), "Invalid environment line: $line")
            env[key] = line.substringAfter('=')
        }
        return Parsed(args, env)
    }
}

package pref

import utils.SafeFiles
import java.io.File
import java.util.Properties
import java.util.prefs.AbstractPreferences
import java.util.prefs.Preferences

/**
 * Preferences kept in one owner-only file (~/.adbugger/preferences.properties) instead of the OS store
 * (plist, registry, ~/.java), so macros, buttons and links are not spread into shared system locations.
 */
class FilePreferences private constructor(
    parent: FilePreferences?,
    name: String,
    private val shared: Storage,
) : AbstractPreferences(parent, name) {

    /** All values of every node, keyed by node path and key. */
    class Storage(private val file: File) {
        private val values = LinkedHashMap<String, String>()

        init {
            if (file.isFile) {
                val props = Properties().apply { file.reader(Charsets.UTF_8).use { load(it) } }
                props.stringPropertyNames().forEach { values[it] = props.getProperty(it) }
            }
        }

        @Synchronized
        fun get(path: String, key: String): String? = values[id(path, key)]

        @Synchronized
        fun put(path: String, key: String, value: String) {
            values[id(path, key)] = value
            save()
        }

        @Synchronized
        fun remove(path: String, key: String) {
            if (values.remove(id(path, key)) != null) save()
        }

        @Synchronized
        fun removeNode(path: String) {
            val prefix = path.trimEnd('/') + "/"
            if (values.keys.removeIf { it.substringBefore(SEPARATOR) == path || it.startsWith(prefix) }) save()
        }

        @Synchronized
        fun keys(path: String): List<String> =
            values.keys.filter { it.substringBefore(SEPARATOR) == path }.map { it.substringAfter(SEPARATOR) }

        @Synchronized
        fun children(path: String): List<String> {
            val prefix = path.trimEnd('/') + "/"
            return values.keys.map { it.substringBefore(SEPARATOR) }
                .filter { it.startsWith(prefix) }
                .map { it.removePrefix(prefix).substringBefore('/') }
                .distinct()
        }

        val isEmpty @Synchronized get() = values.isEmpty()

        private fun id(path: String, key: String) = path + SEPARATOR + key

        private val writer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "preferences-writer").apply { isDaemon = true }
        }
        private var dirty = false
        private var pending: java.util.concurrent.ScheduledFuture<*>? = null

        init {
            Runtime.getRuntime().addShutdownHook(Thread { runCatching { flushNow() } })
        }

        // Writes are coalesced so editing a long macro does not rewrite the whole file on every change
        @Synchronized
        private fun save() {
            dirty = true
            if (pending?.isDone == false) return
            pending = writer.schedule({ runCatching { flushNow() } }, SAVE_DELAY_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        }

        @Synchronized
        fun flushNow() {
            pending?.cancel(false)
            pending = null
            if (!dirty) return
            val props = Properties()
            for ((k, v) in values.entries) props.setProperty(k, v)
            val text = java.io.StringWriter().also { props.store(it, null) }.toString()
            SafeFiles.privateDir(file.parentFile)
            SafeFiles.writeTextAtomic(file, text, ownerOnly = true)
            dirty = false
        }

        private companion object {
            const val SAVE_DELAY_MS = 200L
        }
    }

    // AbstractPreferences.put rejects values over 8 KB, which is too small for long macros
    override fun put(key: String, value: String) {
        require(key.length <= Preferences.MAX_KEY_LENGTH) { "Key too long" }
        require(value.length <= MAX_VALUE_LENGTH) { "Value too long" }
        synchronized(lock) {
            check(!isRemoved) { "Node has been removed." }
            putSpi(key, value)
        }
    }

    override fun putSpi(key: String, value: String) = shared.put(absolutePath(), key, value)
    override fun getSpi(key: String): String? = shared.get(absolutePath(), key)
    override fun removeSpi(key: String) = shared.remove(absolutePath(), key)
    override fun removeNodeSpi() = shared.removeNode(absolutePath())
    override fun keysSpi(): Array<String> = shared.keys(absolutePath()).toTypedArray()
    override fun childrenNamesSpi(): Array<String> = shared.children(absolutePath()).toTypedArray()
    override fun childSpi(name: String): AbstractPreferences = FilePreferences(this, name, shared)
    override fun syncSpi() {}
    override fun flushSpi() = shared.flushNow()

    companion object {
        private const val SEPARATOR = '\u0001'
        const val MAX_VALUE_LENGTH = 1_000_000

        fun open(file: File): FilePreferences = FilePreferences(null, "", Storage(file))

        /** Copies every value of [from] into [to], including child nodes. Returns how many values were copied. */
        fun copy(from: Preferences, to: Preferences): Int {
            var count = 0
            from.keys().forEach { key -> from.get(key, null)?.let { to.put(key, it); count++ } }
            from.childrenNames().forEach { count += copy(from.node(it), to.node(it)) }
            return count
        }
    }
}

/** The longest value [this] node accepts: the app's file store allows far more than the JDK default. */
fun Preferences.maxValueLength(): Int =
    if (this is FilePreferences) FilePreferences.MAX_VALUE_LENGTH else Preferences.MAX_VALUE_LENGTH

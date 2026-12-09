package model.ios

import java.io.File
import terminal.ios.DevicectlCommands
import terminal.ios.IosTerminal
import terminal.ios.PymdCommands

enum class IosFileMode(val label: String) {
    SIM_DATA("Simulator data"),
    SIM_APP("App container"),
    DEVICE_APP("App container"),
    DEVICE_MEDIA("Media (AFC)"),
}

data class IosFileEntry(val name: String, val isDirectory: Boolean, val size: Long = 0)

data class IosFilesState(
    val mode: IosFileMode? = null,
    /** Relative to the root of the source, empty for the root. */
    val path: String = "",
    val entries: List<IosFileEntry> = emptyList(),
    val error: String? = null,
    val isBusy: Boolean = false,
    /** What the source is browsing, for example the app bundle id. */
    val rootLabel: String = "",
)

/** Browses and copies files of one iOS target. Paths are relative to the root of the source and use `/`. */
interface IosFileSource {
    val canDelete: Boolean

    suspend fun list(path: String): Result<List<IosFileEntry>>

    /** Copies the file or folder at [path] into [destDir]. */
    suspend fun pull(path: String, destDir: File): Boolean

    /** Copies [local] into the folder [dir]. */
    suspend fun push(local: File, dir: String): Boolean

    suspend fun delete(path: String): Boolean
}

object IosFilePaths {
    fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"

    fun parent(path: String) = path.substringBeforeLast('/', "")

    /** A path that stays inside its root: no parent steps and no absolute start. */
    fun isSafe(path: String) = !path.startsWith("/") && ".." !in path.split('/')

    /** The direct children of [dir] taken from a flat list of relative file paths, folders first. */
    fun children(allPaths: List<String>, dir: String): List<IosFileEntry> {
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        val folders = linkedSetOf<String>()
        val files = linkedMapOf<String, Long>()
        for (path in allPaths) {
            if (!path.startsWith(prefix)) continue
            val rest = path.removePrefix(prefix).trimEnd('/')
            if (rest.isEmpty()) continue
            if ('/' in rest || path.endsWith("/")) folders += rest.substringBefore('/') else files[rest] = 0
        }
        return folders.map { IosFileEntry(it, true) }.sortedBy { it.name.lowercase() } +
            files.keys.map { IosFileEntry(it, false) }.sortedBy { it.name.lowercase() }
    }

    /** Names printed by `pymobiledevice3 afc ls`, one per line. AFC does not say which are folders, so names without a dot count as folders. */
    fun parseAfcNames(lines: List<String>): List<IosFileEntry> =
        lines.map { it.trim() }.filter { it.isNotEmpty() && it != "." && it != ".." && !it.startsWith("Traceback") }
            .map { IosFileEntry(it.substringAfterLast('/'), !it.substringAfterLast('/').contains('.')) }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
}

/** Files on the Mac: a simulator data folder or an app container. */
class LocalFileSource(private val root: File) : IosFileSource {
    override val canDelete = true

    private fun resolve(path: String): File? {
        if (!IosFilePaths.isSafe(path)) return null
        val file = if (path.isEmpty()) root else File(root, path)
        return file.takeIf { it.canonicalPath.startsWith(root.canonicalPath) }
    }

    override suspend fun list(path: String): Result<List<IosFileEntry>> {
        val dir = resolve(path)?.takeIf { it.isDirectory } ?: return Result.failure(IllegalArgumentException("Folder not found"))
        val children = dir.listFiles() ?: return Result.failure(IllegalStateException("Cannot read the folder"))
        return Result.success(
            children.map { IosFileEntry(it.name, it.isDirectory, if (it.isFile) it.length() else 0) }
                .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        )
    }

    override suspend fun pull(path: String, destDir: File): Boolean {
        val source = resolve(path) ?: return false
        return runCatching { source.copyRecursively(File(destDir, source.name.ifEmpty { "root" }), overwrite = true) }.getOrDefault(false)
    }

    override suspend fun push(local: File, dir: String): Boolean {
        val target = resolve(dir)?.takeIf { it.isDirectory } ?: return false
        return runCatching { local.copyRecursively(File(target, local.name), overwrite = true) }.getOrDefault(false)
    }

    override suspend fun delete(path: String): Boolean {
        if (path.isEmpty()) return false
        return resolve(path)?.let { runCatching { it.deleteRecursively() }.getOrDefault(false) } ?: false
    }
}

/** The data container of a development-signed app on a real device, read through devicectl. */
class DeviceContainerSource(
    private val terminal: IosTerminal,
    private val udid: String,
    private val bundleId: String,
) : IosFileSource {
    override val canDelete = false

    private var cache: List<String>? = null

    override suspend fun list(path: String): Result<List<IosFileEntry>> {
        val all = cache ?: run {
            val result = terminal.run(DevicectlCommands.listFiles(udid, bundleId), IosTerminal.LIST_TIMEOUT_SECONDS)
            if (!result.isSuccess) return Result.failure(IllegalStateException("Only development-signed apps expose their data on a real device"))
            IosAppFiles.devicePaths(result.output).also { cache = it }
        }
        return Result.success(IosFilePaths.children(all, path))
    }

    override suspend fun pull(path: String, destDir: File): Boolean {
        if (!IosFilePaths.isSafe(path)) return false
        destDir.mkdirs()
        return terminal.run(DevicectlCommands.copyFrom(udid, bundleId, path, File(destDir, path.substringAfterLast('/')).absolutePath), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess
    }

    override suspend fun push(local: File, dir: String): Boolean {
        if (!IosFilePaths.isSafe(dir)) return false
        cache = null
        return terminal.run(DevicectlCommands.copyTo(udid, bundleId, local.absolutePath, IosFilePaths.join(dir, local.name)), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess
    }

    override suspend fun delete(path: String) = false
}

/** The media area of a real device (photos and downloads) through pymobiledevice3. */
class AfcSource(private val terminal: IosTerminal, private val udid: String) : IosFileSource {
    override val canDelete = true

    private fun remote(path: String) = "/" + path

    override suspend fun list(path: String): Result<List<IosFileEntry>> {
        if (!IosFilePaths.isSafe(path)) return Result.failure(IllegalArgumentException("Invalid path"))
        val result = terminal.run(PymdCommands.afcList(udid, remote(path)), IosTerminal.LIST_TIMEOUT_SECONDS)
        if (!result.isSuccess) return Result.failure(IllegalStateException("AFC needs pymobiledevice3 and a trusted device: ${result.output.lastOrNull().orEmpty()}"))
        return Result.success(IosFilePaths.parseAfcNames(result.output))
    }

    override suspend fun pull(path: String, destDir: File): Boolean {
        if (!IosFilePaths.isSafe(path)) return false
        destDir.mkdirs()
        return terminal.run(PymdCommands.afcPull(udid, remote(path), File(destDir, path.substringAfterLast('/')).absolutePath), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess
    }

    override suspend fun push(local: File, dir: String): Boolean {
        if (!IosFilePaths.isSafe(dir)) return false
        return terminal.run(PymdCommands.afcPush(udid, local.absolutePath, remote(IosFilePaths.join(dir, local.name))), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess
    }

    override suspend fun delete(path: String): Boolean {
        if (path.isEmpty() || !IosFilePaths.isSafe(path)) return false
        return terminal.run(PymdCommands.afcRemove(udid, remote(path)), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess
    }
}

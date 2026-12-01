package model

/** One line of `ls -la` on the device. */
data class FileEntry(
    val name: String,
    val isDirectory: Boolean,
    val isLink: Boolean,
    val size: Long,
    val modified: String,
    val permissions: String,
    val linkTarget: String? = null,
) {
    /** Links are opened like folders: `ls` on a path ending in `/` follows them. */
    val canOpen get() = isDirectory || isLink

    companion object {
        private val LINE = Regex(
            "^([-dlcbps][rwxsStT-]{9})[.+@]?\\s+\\d+\\s+\\S+\\s+\\S+\\s+(?:\\d+,\\s*)?(\\d+)\\s+(\\d{4}-\\d{2}-\\d{2})\\s+(\\d{2}:\\d{2})\\s+(.+)$"
        )

        fun parse(lines: List<String>): List<FileEntry> = lines.mapNotNull { parseLine(it.trim()) }
            .filter { it.name != "." && it.name != ".." }
            .sortedWith(compareByDescending<FileEntry> { it.canOpen }.thenBy { it.name.lowercase() })

        fun parseLine(line: String): FileEntry? {
            val m = LINE.matchEntire(line) ?: return null
            val (perms, size, date, time, rawName) = m.destructured
            val isLink = perms[0] == 'l'
            val name = if (isLink) rawName.substringBefore(" -> ") else rawName
            return FileEntry(
                name = name,
                isDirectory = perms[0] == 'd',
                isLink = isLink,
                size = size.toLongOrNull() ?: 0,
                modified = "$date $time",
                permissions = perms,
                linkTarget = if (isLink && rawName.contains(" -> ")) rawName.substringAfter(" -> ") else null,
            )
        }

        fun join(dir: String, name: String) = if (dir.endsWith("/")) dir + name else "$dir/$name"

        fun parent(path: String): String {
            val trimmed = path.trimEnd('/')
            val index = trimmed.lastIndexOf('/')
            return if (index <= 0) "/" else trimmed.substring(0, index)
        }

        fun readableSize(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
            bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
            else -> "%.1f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
        }
    }
}

/** What the file explorer shows. [runAs] browses the selected package's private storage. */
data class FileListing(
    val serial: String = "",
    val path: String = "/sdcard",
    val entries: List<FileEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val runAs: Boolean = false,
)

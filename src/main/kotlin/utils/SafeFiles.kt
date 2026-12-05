package utils

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.TimeUnit

/** File helpers for data the app keeps on disk: owner only folders, atomic writes and retention. */
object SafeFiles {
    private val OWNER_ONLY = PosixFilePermissions.fromString("rwx------")

    /** Creates [dir] and its parents. Folders created by the app are limited to the current user where the OS supports it. */
    fun privateDir(dir: File): File {
        if (!dir.exists()) {
            val missing = generateSequence(dir) { it.parentFile }.takeWhile { !it.exists() }.toList().reversed()
            dir.mkdirs()
            missing.forEach { runCatching { Files.setPosixFilePermissions(it.toPath(), OWNER_ONLY) } }
        }
        return dir
    }

    /** Writes to a temp file next to [file] and moves it into place, so a crash never leaves a half written file. */
    const val MAX_IMPORT_BYTES = 1_000_000L

    /** Reads a user supplied import file, refusing anything bigger than [maxBytes]. */
    fun readTextLimited(file: File, maxBytes: Long = MAX_IMPORT_BYTES): String {
        require(file.length() <= maxBytes) { "File is larger than ${maxBytes / 1000} KB" }
        return file.readText()
    }

    fun writeTextAtomic(file: File, text: String, ownerOnly: Boolean = false) {
        val target = file.absoluteFile
        val temp = File(target.parentFile, ".${target.name}.tmp")
        temp.writeText(text)
        if (ownerOnly) runCatching { Files.setPosixFilePermissions(temp.toPath(), PosixFilePermissions.fromString("rw-------")) }
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Deletes files in [dir] not modified for [days] days. Returns how many were removed. */
    fun purgeOlderThan(dir: File, days: Long, now: Long = System.currentTimeMillis()): Int {
        val limit = now - TimeUnit.DAYS.toMillis(days)
        return dir.listFiles { f -> f.isFile && f.lastModified() < limit }.orEmpty().count { it.delete() }
    }
}

package model

import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Helpers for the bug report bundle: what goes in the zip and how it is named and written. */
object BugReport {
    const val LOG_LINES = 2000
    const val RECORD_SECONDS = 10

    fun safeName(serial: String) = serial.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40)

    fun fileName(serial: String, stamp: Long) = "bugreport_${safeName(serial)}_$stamp.zip"

    fun lastLines(lines: List<String>, count: Int = LOG_LINES) = lines.takeLast(count)

    /** The `versionName` and `versionCode` lines of `dumpsys package`, or the first lines when none match. */
    fun versionInfo(dumpsys: List<String>): List<String> =
        dumpsys.map { it.trim() }.filter { it.startsWith("versionName=") || it.startsWith("versionCode=") }
            .ifEmpty { dumpsys.take(5) }

    fun text(lines: List<String>) = lines.joinToString("\n").toByteArray()

    /** Writes [entries] and then [files] (streamed from disk, so large recordings are never held in memory). */
    fun write(output: OutputStream, entries: Map<String, ByteArray>, files: Map<String, File> = emptyMap()) {
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            files.forEach { (name, file) ->
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun write(file: File, entries: Map<String, ByteArray>, files: Map<String, File> = emptyMap()) =
        file.outputStream().use { write(it, entries, files) }
}

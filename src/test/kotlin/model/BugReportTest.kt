package model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class BugReportTest {
    @Test
    fun `file name is safe for network serials`() {
        assertEquals("bugreport_192.168.1.5_5555_42.zip", BugReport.fileName("192.168.1.5:5555", 42))
    }

    @Test
    fun `keeps only the last log lines`() {
        assertEquals(listOf("c", "d"), BugReport.lastLines(listOf("a", "b", "c", "d"), 2))
    }

    @Test
    fun `version info picks version lines or falls back`() {
        val dump = listOf("Packages:", "    versionCode=7 minSdk=21", "    versionName=1.2.3", "x")
        assertEquals(listOf("versionCode=7 minSdk=21", "versionName=1.2.3"), BugReport.versionInfo(dump))
        assertEquals(listOf("a", "b"), BugReport.versionInfo(listOf("a", "b")))
    }

    @Test
    fun `zip contains every entry`() {
        val out = ByteArrayOutputStream()
        BugReport.write(out, mapOf("a.txt" to "one".toByteArray(), "b.txt" to BugReport.text(listOf("x", "y"))))
        val zip = ZipInputStream(ByteArrayInputStream(out.toByteArray()))
        val read = generateSequence { zip.nextEntry }.associate { it.name to String(zip.readBytes()) }
        assertEquals(mapOf("a.txt" to "one", "b.txt" to "x\ny"), read)
    }

    @Test
    fun `zip can stream files and write to a file`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val big = java.io.File(dir, "rec.mp4").apply { writeText("video") }
        val zipFile = java.io.File(dir, "out.zip")
        BugReport.write(zipFile, mapOf("a.txt" to "one".toByteArray()), mapOf("rec.mp4" to big))
        val zip = ZipInputStream(ByteArrayInputStream(zipFile.readBytes()))
        val read = generateSequence { zip.nextEntry }.associate { it.name to String(zip.readBytes()) }
        assertEquals(mapOf("a.txt" to "one", "rec.mp4" to "video"), read)
        dir.deleteRecursively()
    }

    @Test
    fun `last lines defaults to the log limit and names are truncated`() {
        val lines = List(BugReport.LOG_LINES + 5) { "l$it" }
        assertEquals(BugReport.LOG_LINES, BugReport.lastLines(lines).size)
        assertEquals(40, BugReport.safeName("a".repeat(60)).length)
        assertEquals("a_b", BugReport.safeName("a b"))
    }
}

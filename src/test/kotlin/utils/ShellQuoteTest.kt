package utils

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShellQuoteTest {
    @Test
    fun `single quotes are escaped`() = assertEquals("'a'\\''b'", ShellQuote.single("a'b"))

    @Test
    fun `serials allow devices and ip ports only`() {
        assertTrue(ShellQuote.isSafeSerial("emulator-5554"))
        assertTrue(ShellQuote.isSafeSerial("192.168.1.5:5555"))
        assertFalse(ShellQuote.isSafeSerial("x; rm -rf ~"))
        assertFalse(ShellQuote.isSafeSerial("a b"))
        assertFalse(ShellQuote.isSafeSerial(""))
    }

    @Test
    fun `components reject quotes and separators`() {
        assertTrue(ShellQuote.isSafeComponent("com.a/.B\$Inner"))
        assertFalse(ShellQuote.isSafeComponent("a';id;'"))
    }

    @Test
    fun `atomic write replaces content and leaves no temp file`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val file = File(dir, "a.txt")
        SafeFiles.writeTextAtomic(file, "one")
        SafeFiles.writeTextAtomic(file, "two")
        assertEquals("two", file.readText())
        assertEquals(listOf("a.txt"), dir.list()!!.toList())
        dir.deleteRecursively()
    }

    @Test
    fun `purge removes only old files`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val old = File(dir, "old").apply { writeText("x"); setLastModified(0) }
        val fresh = File(dir, "fresh").apply { writeText("x") }
        assertEquals(1, SafeFiles.purgeOlderThan(dir, 30))
        assertFalse(old.exists())
        assertTrue(fresh.exists())
        dir.deleteRecursively()
    }

    @Test
    fun `windows quoting escapes double quotes`() = assertEquals("\"a\\\"b\"", ShellQuote.windows("a\"b"))

    @Test
    fun `host quoting matches the platform`() {
        val expected = if (PlatformX.isWindows) ShellQuote.windows("a b") else ShellQuote.single("a b")
        assertEquals(expected, ShellQuote.host("a b"))
    }

    @Test
    fun `private dir creates missing parents`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val nested = File(dir, "a/b")
        assertEquals(nested, SafeFiles.privateDir(nested))
        assertTrue(nested.isDirectory)
        assertEquals(nested, SafeFiles.privateDir(nested))
        dir.deleteRecursively()
    }

    @Test
    fun `limited read refuses big files and reads small ones`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val file = File(dir, "a.txt").apply { writeText("hello") }
        assertEquals("hello", SafeFiles.readTextLimited(file))
        assertFailsWith<IllegalArgumentException> { SafeFiles.readTextLimited(file, 2) }
        dir.deleteRecursively()
    }

    @Test
    fun `owner only atomic write replaces the file`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val file = File(dir, "a.txt")
        SafeFiles.writeTextAtomic(file, "secret", ownerOnly = true)
        assertEquals("secret", file.readText())
        dir.deleteRecursively()
    }
}

package utils

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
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
}

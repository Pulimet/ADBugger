package pref

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FilePreferencesTest {
    @TempDir
    lateinit var dir: File

    @Test
    fun `values persist across reopen`() {
        val file = File(dir, "p.properties")
        val big = "x".repeat(8_000)
        FilePreferences.open(file).apply { node("macros").put("a", big); flush() }
        val reopened = FilePreferences.open(file)
        assertEquals(big, reopened.node("macros").get("a", null))
        assertEquals(listOf("macros"), reopened.childrenNames().toList())
    }

    @Test
    fun `values above the 8 KB JDK limit are stored`() {
        val file = File(dir, "p.properties")
        val big = "y".repeat(50_000)
        val node = FilePreferences.open(file).node("macros")
        assertEquals(1_000_000, node.maxValueLength())
        node.put("long", big)
        node.flush()
        assertEquals(big, FilePreferences.open(file).node("macros").get("long", null))
    }

    @Test
    fun `removing a node drops its values`() {
        val prefs = FilePreferences.open(File(dir, "p.properties"))
        prefs.node("n").put("k", "v")
        prefs.node("n").removeNode()
        assertNull(prefs.node("n").get("k", null))
    }
}

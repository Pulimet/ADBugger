package pref

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.prefs.Preferences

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

    @Test
    fun `keys remove and copy work`() {
        val prefs = FilePreferences.open(File(dir, "p.properties"))
        val node = prefs.node("n")
        node.put("a", "1")
        node.put("b", "2")
        node.remove("a")
        assertEquals(listOf("b"), node.keys().toList())
        node.node("child").put("c", "3")
        val target = FilePreferences.open(File(dir, "q.properties"))
        assertEquals(2, FilePreferences.copy(node, target))
        assertEquals("3", target.node("child").get("c", null))
        assertEquals(listOf("child"), node.childrenNames().toList())
        node.node("child").removeNode()
        assertEquals(emptyList<String>(), node.childrenNames().toList())
    }

    @Test
    fun `rejects oversized keys and values`() {
        val node = FilePreferences.open(File(dir, "p.properties")).node("n")
        org.junit.jupiter.api.assertThrows<IllegalArgumentException> { node.put("k".repeat(81), "v") }
        org.junit.jupiter.api.assertThrows<IllegalArgumentException> {
            node.put("k", "v".repeat(FilePreferences.MAX_VALUE_LENGTH + 1))
        }
    }

    @Test
    fun `removing an absent key and unrelated values is safe`() {
        val prefs = FilePreferences.open(File(dir, "p.properties"))
        prefs.node("n").remove("missing")
        prefs.node("n").put("k", "v")
        prefs.node("m").put("k", "w")
        prefs.node("n").removeNode()
        assertEquals("w", prefs.node("m").get("k", null))
        assertEquals(Preferences.MAX_VALUE_LENGTH, Preferences.userRoot().maxValueLength())
    }
}

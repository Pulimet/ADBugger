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
    fun `values persist across reopen and exceed the 8 KB preferences limit`() {
        val file = File(dir, "p.properties")
        val big = "x".repeat(50_000)
        FilePreferences.open(file).node("macros").put("a", big)
        val reopened = FilePreferences.open(file)
        assertEquals(big, reopened.node("macros").get("a", null))
        assertEquals(listOf("macros"), reopened.childrenNames().toList())
    }

    @Test
    fun `removing a node drops its values`() {
        val prefs = FilePreferences.open(File(dir, "p.properties"))
        prefs.node("n").put("k", "v")
        prefs.node("n").removeNode()
        assertNull(prefs.node("n").get("k", null))
    }
}

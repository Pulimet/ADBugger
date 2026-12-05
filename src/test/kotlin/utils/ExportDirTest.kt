package utils

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class ExportDirTest {
    @Test
    fun fallsBackToHomeAndNumbersExistingFiles() {
        val home = Files.createTempDirectory("home").toFile()
        assertEquals(home, ExportDir.resolve(home))
        java.io.File(home, "Desktop").mkdir()
        assertEquals(java.io.File(home, "Desktop"), ExportDir.resolve(home))
        java.io.File(home, "a.txt").writeText("x")
        assertEquals("a_1.txt", ExportDir.uniqueFile(home, "a.txt").name)
        home.deleteRecursively()
    }
}

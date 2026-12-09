package model.ios

import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosControlsTest {
    @Test
    fun `children derives folders and files from flat paths`() {
        val paths = listOf("Documents/a.txt", "Documents/sub/b.txt", "Library/Prefs/x.plist", "root.txt")
        assertEquals(listOf("Documents", "Library", "root.txt"), IosFilePaths.children(paths, "").map { it.name })
        assertEquals(listOf(true, false), IosFilePaths.children(paths, "Documents").map { it.isDirectory })
        assertEquals(listOf("sub", "a.txt"), IosFilePaths.children(paths, "Documents").map { it.name })
    }

    @Test
    fun `afc names guess folders by missing dot`() {
        val entries = IosFilePaths.parseAfcNames(listOf("DCIM", "a.jpg", ".", ".."))
        assertEquals(listOf("DCIM", "a.jpg"), entries.map { it.name })
        assertTrue(entries.first().isDirectory)
    }

    @Test
    fun `local source lists pulls pushes deletes and blocks traversal`() = runBlocking {
        val root = kotlin.io.path.createTempDirectory().toFile()
        File(root, "Documents").mkdirs()
        File(root, "Documents/a.txt").writeText("hi")
        val src = LocalFileSource(root)
        assertEquals(listOf("Documents"), src.list("").getOrThrow().map { it.name })
        assertTrue(src.list("../").isFailure)
        val out = kotlin.io.path.createTempDirectory().toFile()
        assertTrue(src.pull("Documents", out))
        assertEquals("hi", File(out, "Documents/a.txt").readText())
        val local = File(out, "new.txt").apply { writeText("x") }
        assertTrue(src.push(local, "Documents"))
        assertTrue(File(root, "Documents/new.txt").exists())
        assertTrue(src.delete("Documents/new.txt"))
        assertFalse(src.delete(""))
        assertFalse(src.delete("../x"))
        root.deleteRecursively(); out.deleteRecursively()
    }

    @Test
    fun `push payload validation`() {
        assertNull(IosPushPayload.validate(IosPushPayload.presets.getValue("Alert")))
        assertNotNull(IosPushPayload.validate("{}"))
        assertNotNull(IosPushPayload.validate("not json"))
        assertNotNull(IosPushPayload.validate("{\"aps\":\"" + "a".repeat(5000) + "\"}"))
    }

    @Test
    fun `status bar overrides are clamped`() {
        val args = IosStatusBar(batteryLevel = 150, wifiBars = 9, cellularBars = -1).overrides().toMap()
        assertEquals("100", args["--batteryLevel"])
        assertEquals("3", args["--wifiBars"])
        assertEquals("0", args["--cellularBars"])
    }

    @Test
    fun `waypoints need two valid pairs`() {
        assertEquals(2, IosLocationInput.parseWaypoints("1.0,2.0\n3.0,4.0")?.size)
        assertNull(IosLocationInput.parseWaypoints("1.0,2.0"))
        assertNull(IosLocationInput.parseWaypoints("1.0,2.0\n95.0,4.0"))
    }

    @Test
    fun `accessibility sizes map to device sizes`() {
        assertEquals("extra-large", IosContentSizes.deviceSize("accessibility-extra-large"))
        assertFalse(IosContentSizes.isAccessibility("large"))
        assertEquals("en-US", IosLocales.language("en_US"))
    }
}

package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileEntryTest {
    private val output = listOf(
        "total 24",
        "drwxrwx--x  3 root sdcard_rw 4096 2023-01-01 12:00 .",
        "drwxr-xr-x 12 root root     4096 2023-01-01 12:00 ..",
        "-rw-rw----  1 u0_a123 u0_a123 2048 2023-02-03 04:05 notes file.txt",
        "drwxrwx---  2 u0_a123 u0_a123 4096 2023-02-03 04:05 Download",
        "lrwxrwxrwx  1 root root 21 2023-01-01 12:00 sdcard -> /storage/self/primary",
        "ls: ./secret: Permission denied",
    )

    @Test
    fun `parses ls output, folders first`() {
        val entries = FileEntry.parse(output)
        assertEquals(listOf("Download", "sdcard", "notes file.txt"), entries.map { it.name })
        val file = entries.last()
        assertEquals(2048, file.size)
        assertEquals("2023-02-03 04:05", file.modified)
        assertEquals(false, file.canOpen)
        val link = entries[1]
        assertEquals("/storage/self/primary", link.linkTarget)
        assertEquals(true, link.canOpen)
    }

    @Test
    fun `ignores lines that are not entries`() {
        assertNull(FileEntry.parseLine("total 8"))
        assertNull(FileEntry.parseLine("ls: x: No such file or directory"))
    }

    @Test
    fun `joins, goes up and formats sizes`() {
        assertEquals("/sdcard/a", FileEntry.join("/sdcard", "a"))
        assertEquals("/a", FileEntry.join("/", "a"))
        assertEquals("/sdcard", FileEntry.parent("/sdcard/Download/"))
        assertEquals("/", FileEntry.parent("/sdcard"))
        assertEquals("/", FileEntry.parent("/"))
        assertEquals("1.5 KB", FileEntry.readableSize(1536))
        assertEquals("12 B", FileEntry.readableSize(12))
    }
}

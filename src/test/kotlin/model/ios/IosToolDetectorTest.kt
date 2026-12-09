package model.ios

import store.Status
import kotlin.test.Test
import kotlin.test.assertEquals

class IosToolDetectorTest {
    @Test
    fun `parses path and version`() {
        val s = IosToolDetector.parse(IosTool.AXE, 0, listOf("/opt/homebrew/bin/axe", "axe version 1.2.3"))
        assertEquals(Status.OK, s.status)
        assertEquals("/opt/homebrew/bin/axe", s.path)
        assertEquals("1.2.3", s.version)
    }

    @Test
    fun `missing tool fails`() {
        assertEquals(Status.FAIL, IosToolDetector.parse(IosTool.AXE, 127, emptyList()).status)
        assertEquals(Status.FAIL, IosToolDetector.parse(IosTool.AXE, 0, emptyList()).status)
    }

    @Test
    fun `version is blank when none printed`() {
        assertEquals("", IosToolDetector.parseVersion(listOf("usage: tool")))
    }
}

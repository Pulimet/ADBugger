package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateCheckerTest {
    private fun release(tag: String, prerelease: Boolean = false) =
        """{"tag_name":"$tag","html_url":"https://github.com/Pulimet/ADBugger/releases/tag/$tag","prerelease":$prerelease}"""

    @Test
    fun `compares versions numerically`() {
        assertTrue(UpdateChecker.isNewer("1.0.13", "1.0.12"))
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("1.1", "1.0.9"))
        assertFalse(UpdateChecker.isNewer("1.0.12", "1.0.12"))
        assertFalse(UpdateChecker.isNewer("1.0.11", "1.0.12"))
        assertFalse(UpdateChecker.isNewer("garbage", "1.0.12"))
    }

    @Test
    fun `parses newer release and ignores older or pre-releases`() {
        assertEquals(
            UpdateInfo("1.0.13", "https://github.com/Pulimet/ADBugger/releases/tag/v1.0.13"),
            UpdateChecker.parse(release("v1.0.13"), "1.0.12"),
        )
        assertNull(UpdateChecker.parse(release("v1.0.12"), "1.0.12"))
        assertNull(UpdateChecker.parse(release("v1.0.13", prerelease = true), "1.0.12"))
        assertNull(UpdateChecker.parse("{}", "1.0.12"))
    }

    @Test
    fun `only project release pages are trusted`() {
        assertTrue(UpdateChecker.isTrustedReleaseUrl("https://github.com/Pulimet/ADBugger/releases/tag/v1.2.3"))
        assertFalse(UpdateChecker.isTrustedReleaseUrl("https://github.com.evil.com/Pulimet/ADBugger/releases/tag/v1"))
        assertFalse(UpdateChecker.isTrustedReleaseUrl("https://github.com/other/repo/releases/tag/v1"))
        assertFalse(UpdateChecker.isTrustedReleaseUrl("http://github.com/Pulimet/ADBugger/releases/tag/v1"))
    }

    @Test
    fun `falls back to the releases page for untrusted urls`() {
        val json = """{"tag_name":"v2.0.0","html_url":"https://evil.com/Pulimet/ADBugger/releases/tag/v2.0.0"}"""
        assertEquals(UpdateInfo("2.0.0", UpdateChecker.RELEASES_PAGE), UpdateChecker.parse(json, "1.0.0"))
        assertEquals(UpdateInfo("2.0.0", UpdateChecker.RELEASES_PAGE), UpdateChecker.parse("""{"tag_name":"2.0.0"}""", "1.0.0"))
    }

    @Test
    fun `version compare handles suffixes and unparsable current versions`() {
        assertTrue(UpdateChecker.isNewer("v1.0.1", "1.0.0-beta"))
        assertFalse(UpdateChecker.isNewer("1.0.1", "dev"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0"))
    }

    @Test
    fun `check uses the fetched response and tolerates failures`() {
        var requested = ""
        val info = UpdateChecker.check("1.0.12") { requested = it; 200 to release("v1.0.13") }
        assertEquals("1.0.13", info?.version)
        assertTrue(requested.startsWith("https://api.github.com/"))
        assertNull(UpdateChecker.check("1.0.12") { 404 to release("v1.0.13") })
        assertNull(UpdateChecker.check("1.0.12") { throw java.io.IOException("offline") })
    }

    @Test
    fun `malformed urls are not trusted`() {
        assertFalse(UpdateChecker.isTrustedReleaseUrl("not a url"))
        assertFalse(UpdateChecker.isTrustedReleaseUrl("https://user@github.com/Pulimet/ADBugger/releases"))
        assertFalse(UpdateChecker.isTrustedReleaseUrl("https://github.com:8443/Pulimet/ADBugger/releases"))
    }
}

package utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EscapingTest {
    @Test
    fun `spaces become percent s`() = assertEquals("a%sb", Escaping.escapeForAdbShellInputText("a b"))

    @Test
    fun `plain text unchanged`() = assertEquals("abc123", Escaping.escapeForAdbShellInputText("abc123"))

    @Test
    fun `shell metacharacters are backslash escaped`() {
        for (c in listOf("'", "&", "*", "(", ")", "<", ">", ";", "|", "~", "¬", "{", "}")) {
            assertEquals("\\$c", Escaping.escapeForAdbShellInputText(c))
        }
    }

    @Test
    fun `backslash quote and backtick are multi escaped`() {
        assertEquals("\\\\\\\\", Escaping.escapeForAdbShellInputText("\\"))
        assertEquals("\\\\\\\"", Escaping.escapeForAdbShellInputText("\""))
        assertEquals("\\\\\\`", Escaping.escapeForAdbShellInputText("`"))
    }

    @Test
    fun `gist samples and extra metacharacters`() {
        assertEquals("Wow,%sit%sso%scool", Escaping.escapeForAdbShellInputText("Wow, it so cool"))
        assertEquals("asdas\\&", Escaping.escapeForAdbShellInputText("asdas&"))
        assertEquals("foo\\^bar", Escaping.escapeForAdbShellInputText("foo^bar"))
        assertEquals("\\\\\\\$HOME", Escaping.escapeForAdbShellInputText("\$HOME"))
        for (c in listOf("#", "?", "[", "]", "!")) assertEquals("\\$c", Escaping.escapeForAdbShellInputText(c))
    }

    @Test
    fun `argument is quoted and non ascii is flagged`() {
        assertEquals("\"a%sb\"", Escaping.inputTextArgument("a b"))
        assertTrue(Escaping.hasUntypeableCharacters("caf\u00e9"))
        assertTrue(!Escaping.hasUntypeableCharacters("plain text"))
    }
}

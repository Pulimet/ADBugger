package utils

import kotlin.test.Test
import kotlin.test.assertEquals

class EscapingTest {
    @Test
    fun `spaces become %s`() = assertEquals("a%sb", Escaping.escapeForAdbShellInputText("a b"))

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
}

package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CustomButtonTest {
    @Test
    fun shortcutRoundTrip() {
        val s = Shortcut.parse("Ctrl+Alt+k")
        assertEquals(Shortcut(ctrl = true, alt = true, key = "K"), s)
        assertEquals("Ctrl+Alt+K", s.toString())
    }

    @Test
    fun shortcutNeedsModifierAndSupportedKey() {
        assertNull(Shortcut.parse("K"))
        assertNull(Shortcut.parse("Ctrl+Space"))
        assertEquals("Cmd+F5", Shortcut.parse("cmd+f5").toString())
    }

    @Test
    fun encodeDecodeKeepsPipesInCommand() {
        val b = CustomButton("a", CustomButtonType.LOCAL_SHELL, "ls | grep x", Shortcut(shift = true, key = "1"))
        assertEquals(b, CustomButton.decode("a", b.encode()))
    }

    @Test
    fun decodeRejectsInvalid() {
        assertNull(CustomButton.decode("a", "BOGUS||ls"))
        assertNull(CustomButton.decode("a", "ADB_SHELL||"))
    }
}

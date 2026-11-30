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
        val b = CustomButton("a", CustomButtonType.LOCAL_SHELL, "ls | grep x")
        assertEquals(b, CustomButton.decode("a", b.encode()))
        // Old format with the shortcut inside is still read, for migration
        assertEquals(Shortcut(shift = true, key = "1"), CustomButton.decode("a", "LOCAL_SHELL|Shift+1|ls")?.shortcut)
    }

    @Test
    fun decodeRejectsInvalid() {
        assertNull(CustomButton.decode("a", "BOGUS||ls"))
        assertNull(CustomButton.decode("a", "ADB_SHELL||"))
    }
}

package model

import kotlin.test.Test
import kotlin.test.assertEquals

class ShortcutFileTest {
    @Test
    fun `export and import round trip, bad lines are counted`() {
        val map = mapOf(
            Shortcut(ctrl = true, key = "B") to ShortcutAction.BuiltIn("BACK"),
            Shortcut(alt = true, shift = true, key = "F5") to ShortcutAction.Macro("a\tb".replace("\t", " "))
        )
        val (entries, invalid) = ShortcutFile.decode(ShortcutFile.encode(map) + "\nbogus\tCtrl+X\nmacro:x\tK\n")
        assertEquals(map.entries.map { it.value to it.key }.toSet(), entries.toSet())
        assertEquals(2, invalid)
    }
}

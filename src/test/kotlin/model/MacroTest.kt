package model

import kotlin.test.Test
import kotlin.test.assertEquals

class MacroTest {
    @Test
    fun `steps round trip through encoding`() {
        val macro = Macro("m", listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(500)))
        assertEquals(macro, Macro.decodeSteps("m", macro.encodeSteps()))
    }

    @Test
    fun `file round trip keeps names and steps`() {
        val macros = listOf(
            Macro("a b", listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(100))),
            Macro("c", listOf(MacroStep.Command("input keyevent 4")))
        )
        assertEquals(macros, MacroFile.decode(MacroFile.encode(macros)))
    }

    @Test
    fun `invalid lines are skipped`() {
        val macro = Macro.decodeSteps("m", "bogus\ndelay:abc\ndelay:-5\ncmd: \ncmd:input keyevent 4")
        assertEquals(listOf<MacroStep>(MacroStep.Command("input keyevent 4")), macro.steps)
    }

    @Test
    fun `cli one-liner runs commands on each serial in parallel and sleeps between them`() {
        val steps = listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(1500), MacroStep.Command("input keyevent 4"))
        assertEquals(
            "adb -s a shell input tap 1 2; sleep 1.5; adb -s a shell input keyevent 4",
            MacroCli.oneLiner(steps, listOf("a"))
        )
        assertEquals(
            "adb -s a shell input tap 1 2 & adb -s b shell input tap 1 2 & wait; sleep 2",
            MacroCli.oneLiner(listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(2000)), listOf("a", "b"))
        )
        assertEquals("sleep 0.05", MacroCli.oneLiner(listOf(MacroStep.Delay(50))))
    }

    @Test
    fun `cli one-liner without serials runs on every connected device`() {
        assertEquals(
            "S=\$(adb devices | awk 'NR>1 && \$2==\"device\"{print \$1}'); " +
                "for s in \$S; do adb -s \$s shell input keyevent 4 & done; wait; sleep 1",
            MacroCli.oneLiner(listOf(MacroStep.Command("input keyevent 4"), MacroStep.Delay(1000)))
        )
    }

    @Test
    fun `moved reorders and ignores out of range indices`() {
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").moved(2, 1))
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(0, 5))
    }
}

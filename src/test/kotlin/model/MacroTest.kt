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
    fun `invalid lines are skipped`() {
        val macro = Macro.decodeSteps("m", "bogus\ndelay:abc\ndelay:-5\ncmd: \ncmd:input keyevent 4")
        assertEquals(listOf<MacroStep>(MacroStep.Command("input keyevent 4")), macro.steps)
    }
}

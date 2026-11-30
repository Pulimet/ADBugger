package utils

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import java.awt.event.InputEvent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(InternalComposeUiApi::class)
class KeysConverterTest {
    private fun event(key: Key, modifiers: Int = 0): KeyEvent = KeyEvent(
        key = key,
        type = KeyEventType.KeyDown,
        isCtrlPressed = modifiers and InputEvent.CTRL_DOWN_MASK != 0,
        isMetaPressed = modifiers and InputEvent.META_DOWN_MASK != 0,
        isShiftPressed = modifiers and InputEvent.SHIFT_DOWN_MASK != 0,
    )

    @Test
    fun `key codes for navigation and punctuation`() {
        assertEquals(55, KeysConverter.covertEventKeyToKeyCode(event(Key.Comma)))
        assertEquals(56, KeysConverter.covertEventKeyToKeyCode(event(Key.Period)))
        assertEquals(67, KeysConverter.covertEventKeyToKeyCode(event(Key.Backspace)))
        assertEquals(66, KeysConverter.covertEventKeyToKeyCode(event(Key.Enter)))
        assertEquals(19, KeysConverter.covertEventKeyToKeyCode(event(Key.DirectionUp)))
        assertEquals(20, KeysConverter.covertEventKeyToKeyCode(event(Key.DirectionDown)))
        assertEquals(21, KeysConverter.covertEventKeyToKeyCode(event(Key.DirectionLeft)))
        assertEquals(22, KeysConverter.covertEventKeyToKeyCode(event(Key.DirectionRight)))
        assertEquals(-1, KeysConverter.covertEventKeyToKeyCode(event(Key.Z)))
    }

    @Test
    fun `clipboard shortcuts require ctrl or meta`() {
        assertEquals(-1, KeysConverter.covertEventKeyToKeyCode(event(Key.C)))
        assertEquals(277, KeysConverter.covertEventKeyToKeyCode(event(Key.X, InputEvent.CTRL_DOWN_MASK)))
        assertEquals(278, KeysConverter.covertEventKeyToKeyCode(event(Key.C, InputEvent.CTRL_DOWN_MASK)))
        assertEquals(279, KeysConverter.covertEventKeyToKeyCode(event(Key.V, InputEvent.META_DOWN_MASK)))
    }

    @Test
    fun `letters respect shift`() {
        for ((key, lower) in listOf(
            Key.A to "a", Key.B to "b", Key.C to "c", Key.D to "d", Key.E to "e", Key.F to "f", Key.G to "g",
            Key.H to "h", Key.I to "i", Key.J to "j", Key.K to "k", Key.L to "l", Key.M to "m",
            Key.N to "n", Key.O to "o", Key.P to "p", Key.Q to "q", Key.R to "r", Key.S to "s",
            Key.T to "t", Key.U to "u", Key.V to "v", Key.W to "w", Key.X to "x", Key.Y to "y", Key.Z to "z",
        )) {
            assertEquals(lower, KeysConverter.convertEventKeyToChar(event(key)))
            assertEquals(lower.uppercase(), KeysConverter.convertEventKeyToChar(event(key, InputEvent.SHIFT_DOWN_MASK)))
        }
    }

    @Test
    fun `digits respect shift`() {
        val shift = InputEvent.SHIFT_DOWN_MASK
        val expected = listOf(
            Triple(Key.Zero, "0", ")"), Triple(Key.One, "1", "!"), Triple(Key.Two, "2", "@"),
            Triple(Key.Three, "3", "\\#"), Triple(Key.Four, "4", "$"), Triple(Key.Five, "5", "%"),
            Triple(Key.Six, "6", "^"), Triple(Key.Seven, "7", "\\&"), Triple(Key.Eight, "8", "\\*"),
            Triple(Key.Nine, "9", "\\("),
        )
        for ((key, plain, shifted) in expected) {
            assertEquals(plain, KeysConverter.convertEventKeyToChar(event(key)))
            assertEquals(shifted, KeysConverter.convertEventKeyToChar(event(key, shift)))
        }
    }

    @Test
    fun `unknown key gives empty string`() =
        assertEquals("", KeysConverter.convertEventKeyToChar(event(Key.Escape)))

    @Test
    fun `letter to android key code`() {
        for ((i, c) in ('A'..'Z').withIndex()) {
            assertEquals(29 + i, KeysConverter.convertLetterToKeyCode(c.toString()))
        }
        assertEquals(0, KeysConverter.convertLetterToKeyCode("1"))
    }
}

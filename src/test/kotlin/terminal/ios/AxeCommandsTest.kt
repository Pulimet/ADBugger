package terminal.ios

import androidx.compose.ui.input.key.Key
import model.ScreenSize
import model.ios.IosKeys
import model.ios.IosScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AxeCommandsTest {
    @Test
    fun `tap and swipe use points and seconds`() {
        assertTrue(AxeCommands.tap("U1", 10, 20).endsWith("axe tap -x 10 -y 20 --udid 'U1'"))
        assertTrue(AxeCommands.swipe("U1", 1, 2, 3, 4, 1500).contains("--duration 1.500 --udid 'U1'"))
    }

    @Test
    fun `text is quoted and buttons map to axe names`() {
        assertTrue(AxeCommands.type("U1", "it's").contains("type 'it'\\''s' --udid"))
        assertTrue(AxeCommands.button("U1", AxeCommands.Button.SIDE).contains("button side-button"))
    }

    @Test
    fun `hid codes for keys and chars`() {
        assertEquals(4, IosKeys.forChar('A'))
        assertEquals(39, IosKeys.forChar('0'))
        assertEquals(IosKeys.ENTER, IosKeys.forKey(Key.Enter))
        assertEquals(IosKeys.UP, IosKeys.forKey(Key.DirectionUp))
    }

    @Test
    fun `screen points come from the simulator env or describe-ui`() {
        val env = listOf(
            "SIMULATOR_MAINSCREEN_WIDTH" to "1179",
            "SIMULATOR_MAINSCREEN_HEIGHT" to "2556",
            "SIMULATOR_MAINSCREEN_SCALE" to "3.000000",
        )
        assertEquals(ScreenSize(393, 852), IosScreen.pointsFromEnv(env))
        val ui = listOf("""[{"type":"Application","frame":{"x":0,"y":0,"width":393,"height":852}}]""")
        assertEquals(ScreenSize(393, 852), IosScreen.pointsFromDescribeUi(ui))
    }
}

package terminal.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IosControlCommandsTest {
    @Test
    fun `simulator and device builders per control`() {
        assertEquals("xcrun simctl ui 'U' appearance dark", SimctlCommands.appearance("U", true))
        assertEquals("xcrun simctl ui 'U' increase_contrast disabled", SimctlCommands.increaseContrast("U", false))
        assertTrue(DevicectlCommands.appearance("U", false).endsWith("--mode light"))
        assertTrue(DevicectlCommands.orientation("U", "landscapeLeft").endsWith("set --device 'U' 'landscapeLeft'"))
        assertTrue(DevicectlCommands.volume("U", 500).endsWith("--volume 100"))
    }

    @Test
    fun `location commands`() {
        assertEquals("xcrun simctl location 'U' set 1.5,2.5", SimctlCommands.locationSet("U", 1.5, 2.5))
        assertTrue(SimctlCommands.locationStart("U", 20, listOf(1.0 to 2.0, 3.0 to 4.0)).endsWith("--speed=20 1.0,2.0 3.0,4.0"))
        assertTrue(DevicectlCommands.locationRoute("U", 20, listOf(1.0 to 2.0, 3.0 to 4.0)).endsWith("--waypoints '1.0,2.0 3.0,4.0'"))
    }

    @Test
    fun `locale and domain validation`() {
        assertTrue(SimctlCommands.isValidLocale("en_US"))
        assertFalse(SimctlCommands.isValidLocale("en_US; rm -rf /"))
        assertTrue(SimctlCommands.isValidDomain("com.apple.springboard"))
        assertFalse(SimctlCommands.isValidDomain("a b"))
    }

    @Test
    fun `iproxy and network presets`() {
        assertTrue(IdeviceCommands.proxy("U", 8080, 80).endsWith("exec iproxy 8080:80 -u 'U'"))
        assertTrue(PymdCommands.conditionSet("U", "3GGood").contains("condition set '3GGood' --udid 'U'"))
    }
}

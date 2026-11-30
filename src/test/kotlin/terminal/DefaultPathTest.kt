package terminal

import utils.PlatformX
import kotlin.test.Test
import kotlin.test.assertTrue

class DefaultPathTest {
    @Test
    fun `paths point to sdk folders for current platform`() {
        val tools = DefaultPath.getPlatformToolsDefaultPath()
        val emulator = DefaultPath.getEmulatorDefaultPath()
        if (PlatformX.isWindows) {
            assertTrue(tools.endsWith("sdk\\platform-tools"))
            assertTrue(emulator.endsWith("sdk\\emulator"))
        } else {
            assertTrue(tools.endsWith("sdk/platform-tools/"))
            assertTrue(emulator.endsWith("sdk/emulator/"))
        }
    }
}

package terminal.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WdaCommandsTest {
    @Test
    fun deviceBuildIsSignedWithTheTeam() {
        val command = WdaCommands.build("/w/WDA", "UDID-1", "/w/derived", false, "ABCDE12345", "com.example")
        assertEquals(
            "cd '/w/WDA' && xcodebuild build-for-testing -project WebDriverAgent.xcodeproj -scheme WebDriverAgentRunner " +
                "-destination 'id=UDID-1' -derivedDataPath '/w/derived' IPHONEOS_DEPLOYMENT_TARGET=15.0 -allowProvisioningUpdates " +
                "DEVELOPMENT_TEAM='ABCDE12345' PRODUCT_BUNDLE_IDENTIFIER='com.example.WebDriverAgentRunner'",
            command,
        )
    }

    @Test
    fun simulatorBuildNeedsNoSigning() {
        val command = WdaCommands.build("/w/WDA", "SIM", "/w/derived", true, "", "")
        assertTrue(command.endsWith("CODE_SIGNING_ALLOWED=NO"))
        assertFalse(command.contains("DEVELOPMENT_TEAM"))
    }

    @Test
    fun runUsesXctestrunOrTheProject() {
        assertEquals(
            "cd '/w/WDA' && exec xcodebuild test-without-building -xctestrun '/d/a.xctestrun' -destination 'id=U'",
            WdaCommands.run("/w/WDA", "U", "/d", "/d/a.xctestrun", null),
        )
        val sim = WdaCommands.run("/w/WDA", "U", "/d", null, 8101 to 9101)
        assertTrue(sim.contains("TEST_RUNNER_USE_PORT=8101 TEST_RUNNER_MJPEG_SERVER_PORT=9101 exec xcodebuild"))
        assertTrue(sim.contains("-scheme WebDriverAgentRunner -derivedDataPath '/d'"))
    }

    @Test
    fun cloneAndDerivedData() {
        assertEquals("git clone --depth 1 --branch 'v9' 'https://x/y.git' '/w/v9/WebDriverAgent'", WdaCommands.clone("https://x/y.git", "v9", "/w/v9/WebDriverAgent"))
        assertEquals("/r/v9/derived-TEAM", WdaCommands.derivedData("/r", "v9", "TEAM"))
        assertEquals("/r/v9/derived-simulator", WdaCommands.derivedData("/r", "v9", ""))
        assertTrue(WdaCommands.profilePath("/d").endsWith("WebDriverAgentRunner-Runner.app/embedded.mobileprovision"))
    }
}

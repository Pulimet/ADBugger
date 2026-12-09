package model.ios

import terminal.ios.DevicectlCommands
import terminal.ios.SimctlCommands
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosAppTest {
    private fun fixture(name: String) = javaClass.getResource("/ios/$name")!!.readText().lines()

    @Test
    fun `parses simulator apps`() {
        val apps = IosAppParser.parseSimulatorApps(fixture("simctl_apps.json"))
        assertEquals(listOf("Example", "Wallet"), apps.map { it.name })
        val example = apps.first()
        assertEquals("com.example.app", example.bundleId)
        assertEquals("/data/Containers/Data/Application/AAA", example.dataContainer)
        assertTrue(!example.isSystem && apps.last().isSystem)
    }

    @Test
    fun `parses device apps and finds the pid`() {
        val apps = IosAppParser.parseDeviceApps(fixture("devicectl_apps.json"))
        assertEquals(listOf(false, true), apps.map { it.isSystem })
        val procs = IosAppParser.parseProcesses(fixture("devicectl_processes.json"))
        assertEquals(42, IosAppParser.pidOf(apps.first(), procs))
        assertNull(IosAppParser.pidOf(apps.last(), procs))
    }

    @Test
    fun `filters by kind and query`() {
        val apps = IosAppParser.parseSimulatorApps(fixture("simctl_apps.json"))
        assertEquals(1, apps.filtered(IosAppFilter.USER, "").size)
        assertEquals(1, apps.filtered(IosAppFilter.ALL, "wall").size)
    }

    @Test
    fun `install validation`() {
        assertNotNull(IosInstallCheck.validate("/a/b.ipa", true, emptyList()))
        assertNull(IosInstallCheck.validate("/a/b.ipa", false, emptyList()))
        assertNotNull(IosInstallCheck.validate("/a/b.app", false, emptyList()))
        assertNotNull(IosInstallCheck.validate("/a/b.app", true, listOf("iPhoneOS")))
        assertNull(IosInstallCheck.validate("/a/b.app/", true, listOf("iPhoneSimulator")))
        assertEquals(listOf("iPhoneSimulator"), IosInstallCheck.platforms(listOf("[\"iPhoneSimulator\"]")))
    }

    @Test
    fun `privacy services come from the help text`() {
        val help = """
            	service
            	     The service:
            	         all - Apply the action to all services.
            	         photos - Allow full access.
            	bundle identifier
            	     The bundle identifier of the target application.
        """.trimIndent().lines()
        assertEquals(listOf("all", "photos"), IosPrivacyParser.parseServices(help).map { it.first })
    }

    @Test
    fun `classifies app files`() {
        val files = IosAppFiles.interesting(listOf("Library/Preferences/a.plist", "Documents/x.sqlite-wal", "Documents/x.txt", "Documents/other.plist"))
        assertEquals(listOf("Documents/x.sqlite-wal", "Library/Preferences/a.plist"), files.map { it.path }.sortedBy { it.length }.reversed().sorted().let { listOf(it[0], it[1]) })
    }

    @Test
    fun `launch spec and command routing`() {
        val spec = IosLaunchSpec.parse("-a  b", "FOO=bar baz\n")
        assertEquals(listOf("-a", "b"), spec.args)
        assertEquals("bar baz", spec.env["FOO"])
        assertNotNull(IosLaunchSpec.parse("", "bad line").error)
        assertEquals(
            "SIMCTL_CHILD_FOO='x' xcrun simctl launch --terminate-running-process 'U' 'com.a' '-a'",
            SimctlCommands.launch("U", "com.a", listOf("-a"), mapOf("FOO" to "x")),
        )
        assertTrue(DevicectlCommands.launch("U", "com.a", env = mapOf("K" to "v")).contains("""--environment-variables '{"K":"v"}'"""))
        assertEquals("xcrun devicectl device process terminate --device 'U' --pid 7", DevicectlCommands.terminate("U", 7))
        assertEquals("xcrun simctl openurl 'U' 'it'\\''s://x'", SimctlCommands.openUrl("U", "it's://x"))
    }
}

package model.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IosTargetParserTest {
    private fun fixture(name: String) = javaClass.getResource("/ios/$name")!!.readText().lines()

    @Test
    fun `simulators skip unavailable and keep state`() {
        val list = IosTargetParser.parseSimulators(fixture("simctl_devices.json"))
        assertEquals(listOf("iPhone 15", "iPhone 15 Pro"), list.map { it.name })
        assertTrue(list[0].isBooted)
        assertEquals("iOS 17.5", list[0].osVersion)
        assertEquals("iPhone 15 Pro", list[1].model)
        assertEquals(listOf(true, false), list.map { it.isBooted })
    }

    @Test
    fun `devices skip unreachable and non iOS`() {
        val list = IosTargetParser.parseDevices(fixture("devicectl_devices.json"))
        assertEquals(listOf("Example iPhone", "Wi-Fi iPad"), list.map { it.name })
        assertEquals(IosConnection.USB, list[0].connection)
        assertEquals(IosConnection.NETWORK, list[1].connection)
        assertEquals("00000000-0000000000000001", list[0].udid)
        assertEquals("17.5.1", list[0].osVersion)
    }

    @Test
    fun `invalid json gives empty lists`() {
        assertTrue(IosTargetParser.parseSimulators(listOf("nope")).isEmpty())
        assertTrue(IosTargetParser.parseDevices(emptyList()).isEmpty())
    }
}

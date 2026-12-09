package model.ios

import terminal.ios.IdeviceCommands
import terminal.ios.SimctlCommands
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IosDeviceInfoParserTest {
    private val details = javaClass.getResource("/ios/devicectl_details.json")!!.readText().lines()
    private val device = IosTarget("U1", "Example iPhone", IosTargetKind.DEVICE, "connected", "17.5", "iPhone 14", IosConnection.USB)

    @Test
    fun `key values keep colons inside the value`() {
        val parsed = IosDeviceInfoParser.keyValues(listOf("ProductVersion: 17.5.1", "WiFiAddress: aa:bb:cc", "garbage", "Empty:"))
        assertEquals(listOf("ProductVersion" to "17.5.1", "WiFiAddress" to "aa:bb:cc", "Empty" to ""), parsed)
    }

    @Test
    fun `details give sorted capabilities and flattened properties`() {
        assertEquals(listOf("Capture Screenshot", "Install Application"), IosDeviceInfoParser.capabilities(details))
        val props = IosDeviceInfoParser.detailProperties(details).toMap()
        assertEquals("17.5.1", props["osVersionNumber"])
        assertEquals("true", props["ddiServicesAvailable"])
        assertTrue("ecid" !in props)
    }

    @Test
    fun `device summary uses battery and storage`() {
        val rows = IosDeviceInfoParser.deviceSummary(
            device,
            mapOf("ProductVersion" to "17.5.1", "WiFiAddress" to "aa:bb"),
            mapOf("BatteryCurrentCapacity" to "85"),
            mapOf("TotalDataCapacity" to "128000000000", "TotalDataAvailable" to "28000000000"),
        ).toMap()
        assertEquals("85%", rows["Battery"])
        assertEquals("100.0 GB of 128.0 GB", rows["Storage"])
        assertEquals("USB", rows["Connection"])
        assertEquals("17.5.1", rows["iOS"])
    }

    @Test
    fun `missing facts are skipped`() {
        val rows = IosDeviceInfoParser.deviceSummary(device, emptyMap(), emptyMap(), emptyMap()).toMap()
        assertTrue("Battery" !in rows && "Storage" !in rows)
        assertEquals("", IosDeviceInfoParser.storage("x", null))
    }

    @Test
    fun `simulator summary has the data path`() {
        val sim = IosTarget("S1", "iPhone 15", IosTargetKind.SIMULATOR, "Booted", "iOS 17.5", "iPhone 15")
        assertEquals("/Users/x/Library/Developer/CoreSimulator/Devices/S1/data", IosDeviceInfoParser.simulatorSummary(sim, "/Users/x").toMap()["Data path"])
    }

    @Test
    fun `command builders quote the udid`() {
        assertTrue(IdeviceCommands.info("U'1", "com.apple.disk_usage").endsWith("ideviceinfo -u 'U'\\''1' -q 'com.apple.disk_usage'"))
        assertTrue(SimctlCommands.getenvAll("S1").contains("xcrun simctl getenv 'S1' \$k"))
    }
}

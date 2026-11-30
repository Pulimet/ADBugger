package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceInfoTest {
    @Test
    fun `parses every fact from the script output`() {
        val info = DeviceInfo.parse(
            listOf(
                "model=Google Pixel 7",
                "android=14|34",
                "size=Override size: 1080x2400",
                "density=Physical density: 420",
                "battery=  level: 85",
                "storage=/dev/block/dm-9 115000000 23000000 92000000 20% /data",
                "ip=    inet 192.168.1.20/24 brd 192.168.1.255 scope global wlan0",
            )
        )
        assertEquals(
            listOf(
                "Model" to "Google Pixel 7", "Android" to "14 (API 34)", "Resolution" to "1080x2400",
                "Density" to "420 dpi", "Battery" to "85%", "Storage" to "21.9 GB of 109.7 GB",
                "IP" to "192.168.1.20",
            ),
            info.rows()
        )
    }

    @Test
    fun `missing facts are skipped`() {
        val info = DeviceInfo.parse(listOf("model=Acme X", "android=|", "ip=", "garbage"))
        assertEquals(listOf("Model" to "Acme X"), info.rows())
        assertTrue(DeviceInfo.parse(emptyList()).isEmpty)
    }
}

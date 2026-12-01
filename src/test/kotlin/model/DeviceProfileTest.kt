package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeviceProfileTest {
    private val a = DeviceProfile("alpha", listOf("S1", "S2"))
    private val b = DeviceProfile("Beta", listOf("S3"))

    @Test
    fun `encodes and decodes serials`() {
        assertEquals(a, DeviceProfile.decode("alpha", a.encode()))
        assertEquals(emptyList(), DeviceProfile.decode("x", "").serials)
    }

    @Test
    fun `next wraps around in name order`() {
        assertNull(DeviceProfile.next(emptyList(), null))
        assertEquals(a, DeviceProfile.next(listOf(b, a), null))
        assertEquals(b, DeviceProfile.next(listOf(b, a), a))
        assertEquals(a, DeviceProfile.next(listOf(b, a), b))
    }
}

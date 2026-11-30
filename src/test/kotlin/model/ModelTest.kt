package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ModelTest {
    @Test
    fun `extra type display names`() {
        val names = mapOf(
            ExtraType.STRING to "String", ExtraType.INT to "Int", ExtraType.LONG to "Long",
            ExtraType.FLOAT to "Float", ExtraType.BOOLEAN to "Boolean", ExtraType.URI to "URI",
        )
        names.forEach { (type, name) -> assertEquals(name, type.toString()) }
    }

    @Test
    fun `fromName is case insensitive`() {
        assertEquals(ExtraType.INT, ExtraType.fromName("int"))
        assertEquals(ExtraType.URI, ExtraType.fromName("Uri"))
        assertFailsWith<IllegalArgumentException> { ExtraType.fromName("nope") }
    }

    @Test
    fun `extras toList`() {
        assertEquals(listOf("k", "v", "Boolean"), Extras("k", "v", ExtraType.BOOLEAN).toList())
    }

    @Test
    fun `run emulator params defaults`() {
        val p = RunEmulatorParams()
        assertEquals("", p.proxy)
        assertEquals(0, p.ram)
        assertEquals(0, p.partition)
        assertEquals("none", p.latency)
        assertEquals("full", p.speed)
        assertEquals("enabled", p.quickBoot)
        assertEquals("touch", p.touchMode)
        assertEquals(true, p.bootAnimEnabled)
        assertEquals(true, p.audioEnabled)
    }

    @Test
    fun `data classes keep values`() {
        assertEquals("pkg", Package("pkg").name)
        assertEquals(TargetInfo("s", "device"), TargetInfo("s", "device"))
    }
}

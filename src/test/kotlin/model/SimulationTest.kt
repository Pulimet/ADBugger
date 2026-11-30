package model

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SimulationTest {
    @Test
    fun `locale and time zone accept only safe ids`() {
        assertTrue(Simulation.isValidLocale("en-US"))
        assertTrue(Simulation.isValidLocale("zh-Hant-TW"))
        assertFalse(Simulation.isValidLocale("en_US"))
        assertFalse(Simulation.isValidLocale("en-US; reboot"))
        assertTrue(Simulation.isValidTimeZone("America/Argentina/Buenos_Aires"))
        assertTrue(Simulation.isValidTimeZone("UTC"))
        assertFalse(Simulation.isValidTimeZone("Europe/Paris && reboot"))
    }

    @Test
    fun `date is read in the given zone`() {
        assertEquals(1_736_933_400_000, Simulation.parseDate("2025-01-15 09:30", ZoneId.of("UTC")))
        assertNull(Simulation.parseDate("tomorrow"))
        assertNull(Simulation.parseDate("2025-13-01 09:30"))
    }

    @Test
    fun `battery level must be 0 to 100`() {
        assertEquals(15, Simulation.parseBatteryLevel(" 15 "))
        assertNull(Simulation.parseBatteryLevel("101"))
        assertNull(Simulation.parseBatteryLevel("-1"))
        assertNull(Simulation.parseBatteryLevel("x"))
    }
}

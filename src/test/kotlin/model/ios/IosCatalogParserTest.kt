package model.ios

import terminal.ios.SimctlCommands
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IosCatalogParserTest {
    private val catalog = IosCatalogParser.parse(
        javaClass.getResource("/ios/simctl_catalog.json")!!.readText().lines(),
    )

    @Test
    fun keepsOnlyPhonesAndPads() {
        assertEquals(listOf("iPhone 15", "iPad Pro"), catalog.deviceTypes.map { it.name })
    }

    @Test
    fun keepsAvailableIosRuntimesNewestFirst() {
        assertEquals(listOf("iOS 17.5", "iOS 16.4"), catalog.runtimes.map { it.name })
    }

    @Test
    fun badJsonGivesEmptyCatalog() {
        assertEquals(IosCatalog(), IosCatalogParser.parse(listOf("nope")))
    }

    @Test
    fun createCommandQuotesArguments() {
        assertEquals("xcrun simctl create 'My Phone' 'a.b' 'c.d'", SimctlCommands.create("My Phone", "a.b", "c.d"))
        assertTrue(SimctlCommands.isValidName("iPhone 15 (Test)"))
        assertFalse(SimctlCommands.isValidName("a; rm -rf /"))
        assertFalse(SimctlCommands.isValidId("x y"))
    }
}

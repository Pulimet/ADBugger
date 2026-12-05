package pref

import model.MockLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class MockLocationStoreTest {
    @TempDir
    lateinit var dir: File

    private fun store() = MockLocationStore(FilePreferences.open(File(dir, "p.properties")).node("mock"))

    @Test
    fun `saves sorts and deletes locations`() {
        val store = store()
        assertTrue(store.save(MockLocation("b place", 1.5, 2.5)))
        assertTrue(store.save(MockLocation("A place", -1.0, 3.0)))
        assertEquals(listOf("A place", "b place"), store.loadAll().map { it.name })
        store.delete("A place")
        assertEquals(listOf(MockLocation("b place", 1.5, 2.5)), store.loadAll())
    }

    @Test
    fun `rejects blank names and skips malformed entries`() {
        val node = FilePreferences.open(File(dir, "p.properties")).node("mock")
        val store = MockLocationStore(node)
        assertFalse(store.save(MockLocation(" ", 0.0, 0.0)))
        assertFalse(store.save(MockLocation("x".repeat(81), 0.0, 0.0)))
        node.put("bad", "oops")
        node.put("half", "1.0")
        assertEquals(emptyList<MockLocation>(), store.loadAll())
    }
}

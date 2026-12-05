package store

import kotlin.test.Test
import kotlin.test.assertEquals

class LineBatcherTest {
    @Test
    fun appendCappedKeepsNewest() {
        assertEquals(listOf("c", "d", "e"), listOf("a", "b", "c").appendCapped(listOf("d", "e"), 3))
        assertEquals(listOf("c", "d"), listOf("a").appendCapped(listOf("b", "c", "d"), 2))
        assertEquals(listOf("a", "b"), listOf("a").appendCapped(listOf("b"), 5))
    }
}

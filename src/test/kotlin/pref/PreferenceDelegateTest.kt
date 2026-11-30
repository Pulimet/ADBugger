package pref

import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PreferenceDelegateTest {
    private val prefs: Preferences = Preferences.userRoot().node("delegate-test")

    private class Holder(prefs: Preferences) {
        var int by preference("int", 1, prefs)
        var long by preference("long", 2L, prefs)
        var float by preference("float", 1.5f, prefs)
        var bool by preference("bool", false, prefs)
        var string by preference("string", "def", prefs)
        var bytes by preference("bytes", byteArrayOf(1), prefs)
        var list: List<String> by preference("list", emptyList(), prefs)
        var unsupported by preference("unsupported", 1.0, prefs)
        var noKey by preference("", "x", prefs)
    }

    private val holder = Holder(prefs)

    @Test
    fun `defaults are returned when nothing stored`() {
        prefs.clear()
        assertEquals(1, holder.int)
        assertEquals(2L, holder.long)
        assertEquals(1.5f, holder.float)
        assertEquals(false, holder.bool)
        assertEquals("def", holder.string)
        assertContentEquals(byteArrayOf(1), holder.bytes)
        assertEquals(emptyList(), holder.list)
    }

    @Test
    fun `values round trip`() {
        holder.int = 5
        holder.long = 6L
        holder.float = 2.5f
        holder.bool = true
        holder.string = "s"
        holder.bytes = byteArrayOf(9, 8)
        holder.list = listOf("a", "b")
        assertEquals(5, holder.int)
        assertEquals(6L, holder.long)
        assertEquals(2.5f, holder.float)
        assertEquals(true, holder.bool)
        assertEquals("s", holder.string)
        assertContentEquals(byteArrayOf(9, 8), holder.bytes)
        assertEquals(listOf("a", "b"), holder.list)
    }

    @Test
    fun `unsupported type fails`() {
        assertFailsWith<IllegalStateException> { holder.unsupported = 2.0 }
        assertFailsWith<IllegalStateException> { holder.unsupported }
    }

    @Test
    fun `empty key ignores writes`() {
        holder.noKey = "changed"
        assertEquals("x", holder.noKey)
    }

    @Test
    fun `Pref object exposes its preferences`() {
        Pref.s1 = true
        assertEquals(true, Pref.s1)
        Pref.setting = 3
        assertEquals(3, Pref.setting)
        Pref.x = true
        assertEquals(true, Pref.x)
    }
}

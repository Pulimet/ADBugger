package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IntentSpecTest {
    private val spec = IntentSpec(
        mode = IntentMode.BROADCAST,
        action = "com.example.app.PING",
        data = "app://home?x=1&y=2",
        categories = "android.intent.category.DEFAULT, android.intent.category.BROWSABLE",
        component = "com.example.app/.PingReceiver",
        flags = "NEW_TASK, 0x20",
        extras = listOf(Extras("name", "John Doe", ExtraType.STRING), Extras("n", "3", ExtraType.INT)),
    )

    @Test
    fun `builds the command`() {
        assertEquals(
            "am broadcast -a com.example.app.PING -d \"app://home?x=1&y=2\" " +
                "-c android.intent.category.DEFAULT -c android.intent.category.BROWSABLE " +
                "-n com.example.app/.PingReceiver -f 0x10000020 --es name \"John Doe\" --ei n 3",
            spec.command()
        )
        assertNull(spec.validate())
    }

    @Test
    fun `validates input`() {
        assertNotNull(IntentSpec().validate())
        assertNotNull(IntentSpec(action = "a", component = "bad").validate())
        assertNotNull(IntentSpec(action = "a", flags = "NOPE").validate())
        assertNotNull(IntentSpec(action = "a", extras = listOf(Extras("a b", "v", ExtraType.STRING))).validate())
    }

    @Test
    fun `quotes shell characters in values`() {
        val c = IntentSpec(action = "a", extras = listOf(Extras("k", "x\"; rm \$HOME", ExtraType.STRING))).command()
        assertEquals("am start -a a --es k \"x\\\"; rm \\\$HOME\"", c)
    }

    @Test
    fun `encode and decode round trip`() {
        assertEquals(spec, IntentSpec.decode(spec.encode()))
        assertEquals(IntentSpec(), IntentSpec.decode(IntentSpec().encode()))
    }
}

package model

import ui.navigation.sidebar.MenuItemId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaletteItemTest {
    private val items = listOf(
        PaletteItem("Take a screenshot", "Capture", action = BuiltInAction.SCREENSHOT.action()),
        PaletteItem("Go to Logcat", PaletteItem.PAGES, page = MenuItemId.LOGCAT),
        PaletteItem("Play macro Login flow", "Macros", action = ShortcutAction.Macro("Login flow")),
    )

    @Test
    fun `blank query keeps everything in order`() {
        assertEquals(items, PaletteItem.search(items, "  "))
    }

    @Test
    fun `matches letters in order and ranks substrings first`() {
        assertEquals(listOf("Go to Logcat"), PaletteItem.search(items, "lgct").map { it.title })
        assertEquals("Take a screenshot", PaletteItem.search(items, "shot").first().title)
        assertEquals(listOf("Play macro Login flow"), PaletteItem.search(items, "login").map { it.title })
        assertTrue(PaletteItem.search(items, "zzz").isEmpty())
    }

    @Test
    fun `lists every page and built in action`() {
        assertEquals(MenuItemId.entries.size, PaletteItem.pages().size)
        assertEquals("Go to Custom buttons", PaletteItem.pages().first { it.page == MenuItemId.CUSTOM_BUTTONS }.title)
        assertEquals(BuiltInAction.entries.size, PaletteItem.builtIns().size)
    }
}

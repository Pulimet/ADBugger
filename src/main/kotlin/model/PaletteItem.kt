package model

import ui.navigation.sidebar.MenuItemId

/** One entry of the command palette: a page to open or an action to run. */
data class PaletteItem(
    val title: String,
    val group: String,
    val page: MenuItemId? = null,
    val action: ShortcutAction? = null,
) {
    companion object {
        const val PAGES = "Pages"

        fun pageTitle(id: MenuItemId) = when (id) {
            MenuItemId.WELCOME -> "Home"
            MenuItemId.DEVICES -> "Devices"
            MenuItemId.PROPS -> "Device info"
            MenuItemId.DEVICE_CONTROLS -> "Device controls"
            MenuItemId.KEYBOARD -> "Remote input"
            MenuItemId.GALLERY -> "Screenshots"
            else -> id.name.lowercase().split('_').joinToString(" ").replaceFirstChar { it.uppercase() }
        }

        fun pages(): List<PaletteItem> = MenuItemId.entries.map { PaletteItem("Go to ${pageTitle(it)}", PAGES, page = it) }

        fun builtIns(platform: Platform = Platform.ANDROID): List<PaletteItem> = BuiltInAction.entries.filter { it.supportedOn(platform) }.map { PaletteItem(it.title, it.group, action = it.action()) }

        /** Score of [query] against [text]: null when the letters do not appear in order, higher is a better match. */
        private fun score(text: String, query: String): Int? {
            val t = text.lowercase()
            val q = query.lowercase().filter { !it.isWhitespace() }
            if (q.isEmpty()) return 0
            t.indexOf(query.lowercase().trim()).takeIf { it >= 0 }?.let { return 1000 - it }
            var pos = 0
            var score = 0
            var last = -2
            for (ch in q) {
                val found = t.indexOf(ch, pos)
                if (found < 0) return null
                score += if (found == last + 1) 5 else 1
                if (found == 0 || t[found - 1] == ' ') score += 3
                last = found
                pos = found + 1
            }
            return score
        }

        /** Items that match [query] (all letters in order, any case), best first; the original order breaks ties. */
        fun search(items: List<PaletteItem>, query: String): List<PaletteItem> {
            if (query.isBlank()) return items
            return items.mapIndexedNotNull { i, item ->
                score("${item.title} ${item.group}", query)?.let { Triple(item, it, i) }
            }.sortedWith(compareByDescending<Triple<PaletteItem, Int, Int>> { it.second }.thenBy { it.third }).map { it.first }
        }
    }
}

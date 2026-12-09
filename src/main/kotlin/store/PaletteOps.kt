package store

import model.CustomButton
import model.Macro
import model.PaletteItem
import model.ShortcutAction

interface PaletteOps : ShortcutOps {
    // Command palette

    /** Pages, built-in actions, macros and custom buttons, in that order. */
    fun paletteItems(): List<PaletteItem> =
        PaletteItem.pages().filter { it.page?.supportedOn(state.platform) != false } + PaletteItem.builtIns(state.platform) +
                state.macros.filter { it.platform == state.platform }.map { PaletteItem("Play macro ${it.name}", "Macros", action = ShortcutAction.Macro(it.name)) } +
                state.customButtons.filter { it.type.supportedOn(state.platform) }.map { PaletteItem("Run ${it.name}", "Custom buttons", action = ShortcutAction.CustomButton(it.name)) }

    fun runPaletteItem(item: PaletteItem) {
        closePalette()
        item.page?.let { showPage(it) }
        item.action?.let { runShortcutAction(it) }
    }
}

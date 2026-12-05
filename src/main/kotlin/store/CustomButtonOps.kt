package store

import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import model.CustomButton
import model.CustomButtonResult
import model.CustomButtonType
import model.Shortcut
import model.ShortcutAction
import terminal.Terminal

interface CustomButtonOps : StoreContext {

    fun saveCustomButton(button: CustomButton, replacedName: String? = null) {
        if (button.name.isBlank() || button.command.isBlank()) {
            log("Custom button needs a name and a command")
            return
        }
        val action = ShortcutAction.CustomButton(button.name)
        val owner = button.shortcut?.let { state.shortcuts[it] }
        if (owner != null && owner != action && owner != replacedName?.let { ShortcutAction.CustomButton(it) }) {
            log("Shortcut ${button.shortcut} is already used by ${owner.label()}")
            return
        }
        if (!customButtonStore.save(button)) {
            log("Custom button is too long or its name is invalid")
            return
        }
        if (replacedName != null && replacedName != button.name) {
            customButtonStore.delete(replacedName)
            shortcutStore.clear(ShortcutAction.CustomButton(replacedName))
        }
        shortcutStore.set(action, button.shortcut)
        reloadCustomButtons()
    }

    fun deleteCustomButton(name: String) {
        customButtonStore.delete(name)
        shortcutStore.clear(ShortcutAction.CustomButton(name))
        reloadCustomButtons()
    }

    fun runCustomButton(button: CustomButton, onFinished: ((ok: Boolean, text: String) -> Unit)? = null) {
        setState { copy(customButtonResult = CustomButtonResult(button, emptyList(), isRunning = true)) }
        launch {
            val lines = runCatching {
                when (button.type) {
                    CustomButtonType.ADB_SHELL -> terminal.runShellWithOutput(state.selectedTargetsList, button.command)
                    CustomButtonType.LOCAL_SHELL -> terminal.runLocal(button.command)
                    CustomButtonType.TERMINAL -> {
                        terminal.openInTerminal(button.command)
                        listOf("Opened in a new Terminal window")
                    }
                }
            }.getOrElse { listOf("Error: ${it.message}") }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf("Done, the command printed nothing") }
            setState { copy(customButtonResult = CustomButtonResult(button, lines, isRunning = false)) }
            onFinished?.invoke(lines.none { it.startsWith("Error:") }, lines.last())
        }
    }

    fun clearCustomButtonResult() {
        setState { copy(customButtonResult = null) }
    }
}

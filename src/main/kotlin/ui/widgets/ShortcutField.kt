package ui.widgets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.TextFieldValue
import model.Shortcut
import java.awt.event.KeyEvent as AwtKeyEvent

/** Captures a global shortcut: click, then press a key with at least one modifier. Backspace or Delete clears it. */
@Composable
fun ShortcutField(shortcut: Shortcut?, onChange: (Shortcut?) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Keyboard shortcut (click, then press keys)",
) {
    TextFieldX(
        modifier = modifier.fillMaxWidth().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val key = AwtKeyEvent.getKeyText(event.key.nativeKeyCode).uppercase()
            val hasModifier = event.isCtrlPressed || event.isAltPressed ||
                    event.isShiftPressed || event.isMetaPressed
            when {
                !hasModifier && (key == "BACKSPACE" || key == "DELETE") -> onChange(null)
                hasModifier && Shortcut.isSupportedKey(key) -> onChange(
                    Shortcut(
                        ctrl = event.isCtrlPressed,
                        alt = event.isAltPressed,
                        shift = event.isShiftPressed,
                        meta = event.isMetaPressed,
                        key = key
                    )
                )
            }
            // Keeps the field display only, the shortcut is shown from state
            key != "TAB"
        },
        value = TextFieldValue(shortcut?.toString() ?: ""),
        label = label,
        onValueChange = {},
    )
}

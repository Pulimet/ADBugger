package utils

import com.github.kwhat.jnativehook.GlobalScreen
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener
import model.Shortcut
import java.util.logging.Level
import java.util.logging.Logger

// System wide shortcuts, they fire while other apps are focused. macOS requires the Accessibility permission.
class GlobalHotkeys(private val onTriggered: (Shortcut) -> Unit) : NativeKeyListener {
    @Volatile
    private var shortcuts: Set<Shortcut> = emptySet()
    @Volatile
    private var started = false

    fun update(newShortcuts: Collection<Shortcut>, log: (String) -> Unit) {
        shortcuts = newShortcuts.toSet()
        if (shortcuts.isEmpty() || started) return
        started = runCatching {
            Logger.getLogger(GlobalScreen::class.java.packageName).apply {
                level = Level.OFF
                useParentHandlers = false
            }
            GlobalScreen.registerNativeHook()
            GlobalScreen.addNativeKeyListener(this)
        }.onFailure {
            log("Global shortcuts unavailable: ${it.message}. On macOS allow ADBugger in Privacy & Security > Accessibility")
        }.isSuccess
    }

    fun stop() {
        if (!started) return
        runCatching {
            GlobalScreen.removeNativeKeyListener(this)
            GlobalScreen.unregisterNativeHook()
        }
        started = false
    }

    override fun nativeKeyPressed(event: NativeKeyEvent) {
        val shortcut = toShortcut(event.keyCode, event.modifiers) ?: return
        if (shortcut in shortcuts) onTriggered(shortcut)
    }

    companion object {
        fun toShortcut(keyCode: Int, modifiers: Int): Shortcut? {
            val key = NativeKeyEvent.getKeyText(keyCode).uppercase()
            if (!Shortcut.isSupportedKey(key)) return null
            return Shortcut(
                ctrl = modifiers and NativeKeyEvent.CTRL_MASK != 0,
                alt = modifiers and NativeKeyEvent.ALT_MASK != 0,
                shift = modifiers and NativeKeyEvent.SHIFT_MASK != 0,
                meta = modifiers and NativeKeyEvent.META_MASK != 0,
                key = key
            )
        }
    }
}

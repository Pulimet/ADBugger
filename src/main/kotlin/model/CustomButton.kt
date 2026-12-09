package model

enum class CustomButtonType(val label: String) {
    ADB_SHELL("ADB shell"),
    LOCAL_SHELL("Local shell"),
    TERMINAL("Terminal window"),
    IOS_COMMAND("iOS command");

    fun next() = entries[(ordinal + 1) % entries.size]

    fun supportedOn(platform: Platform) = when (this) {
        ADB_SHELL -> platform == Platform.ANDROID
        IOS_COMMAND -> platform == Platform.IOS
        else -> true
    }
}

data class Shortcut(
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
    val meta: Boolean = false,
    val key: String
) {
    override fun toString() = buildList {
        if (ctrl) add("Ctrl")
        if (alt) add("Alt")
        if (shift) add("Shift")
        if (meta) add("Cmd")
        add(key)
    }.joinToString("+")

    companion object {
        private val KEY_REGEX = Regex("^([A-Z0-9]|F([1-9]|1[0-2]))$")

        fun isSupportedKey(key: String) = KEY_REGEX.matches(key)

        // A global shortcut needs at least one modifier, otherwise it would hijack normal typing
        fun parse(text: String): Shortcut? {
            val parts = text.split("+").map { it.trim() }.filter { it.isNotEmpty() }
            val key = parts.lastOrNull()?.uppercase() ?: return null
            if (!isSupportedKey(key)) return null
            val mods = parts.dropLast(1).map { it.lowercase() }
            val shortcut = Shortcut(
                ctrl = "ctrl" in mods,
                alt = "alt" in mods,
                shift = "shift" in mods,
                meta = "cmd" in mods || "meta" in mods,
                key = key
            )
            return shortcut.takeIf { it.ctrl || it.alt || it.shift || it.meta }
        }
    }
}

data class CustomButton(
    val name: String,
    val type: CustomButtonType,
    val command: String,
    val shortcut: Shortcut? = null
) {
    // The shortcut is owned by ShortcutStore, the middle field is only read to migrate old data
    fun encode() = "${type.name}||$command"

    companion object {
        fun decode(name: String, raw: String): CustomButton? {
            val parts = raw.split("|", limit = 3)
            if (parts.size < 3 || parts[2].isBlank()) return null
            val type = CustomButtonType.entries.firstOrNull { it.name == parts[0] } ?: return null
            return CustomButton(name, type, parts[2], Shortcut.parse(parts[1]))
        }

        /** Seeded separately from [samples] so users who already have the Android ones get them too. */
        val iosSamples = listOf(
            CustomButton("Open URL", CustomButtonType.IOS_COMMAND, "xcrun simctl openurl \${udid} https://example.com"),
            CustomButton("Push notification", CustomButtonType.IOS_COMMAND, "echo '{\"aps\":{\"alert\":\"Hello\"}}' | xcrun simctl push \${udid} \${bundle} -"),
            CustomButton("Screenshot to Desktop", CustomButtonType.IOS_COMMAND, "xcrun simctl io \${udid} screenshot ~/Desktop/ios-shot.png"),
        )

        val samples = listOf(
            CustomButton("Device model", CustomButtonType.ADB_SHELL, "getprop ro.product.model"),
            CustomButton("Battery info", CustomButtonType.ADB_SHELL, "dumpsys battery"),
            CustomButton("Wake screen", CustomButtonType.ADB_SHELL, "input keyevent KEYCODE_WAKEUP"),
            CustomButton("List adb devices", CustomButtonType.LOCAL_SHELL, "adb devices -l"),
            CustomButton("Open Terminal at home", CustomButtonType.TERMINAL, "cd ~ && ls")
        )
    }
}

/** Output of the last custom button run, shown on the Custom buttons page. */
data class CustomButtonResult(val button: CustomButton, val lines: List<String>, val isRunning: Boolean)

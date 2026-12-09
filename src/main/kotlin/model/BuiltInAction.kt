package model

/** Actions of the app that can be bound to a global shortcut. Each one maps to an existing AppStore method. */
enum class BuiltInAction(val title: String, val group: String) {
    PLAY_STOP_MACRO("Play or stop the macro in the editor", "Macros"),
    TOGGLE_MACRO_RECORDING("Start or stop macro recording", "Macros"),
    SCREENSHOT("Take a screenshot", "Capture"),
    TOGGLE_SCREEN_RECORDING("Start or stop screen recording", "Capture"),
    RESTART_APP("Restart the selected app", "App"),
    CLEAR_DATA_AND_RESTART("Clear data and restart the selected app", "App"),
    STOP_THIRD_PARTY_APPS("Stop all third-party apps", "App"),
    KILL_BACKGROUND_PROCESSES("Kill cached background processes", "App"),
    BACK("Back", "Keys"),
    HOME("Home", "Keys"),
    RECENTS("Recents", "Keys"),
    POWER("Power", "Keys"),
    OPEN_DEEP_LINK_FROM_CLIPBOARD("Open the deep link from the clipboard", "Clipboard"),
    TYPE_CLIPBOARD_TEXT("Type the clipboard text on the device", "Clipboard"),
    TOGGLE_DARK_MODE("Toggle dark mode", "Device"),
    TOGGLE_ROTATION("Toggle auto rotation", "Device"),
    TOGGLE_AIRPLANE_MODE("Toggle airplane mode", "Device"),
    BUG_REPORT_BUNDLE("Create a bug report bundle", "Capture"),
    MIRROR_SCREEN("Mirror the screen with scrcpy", "Capture"),
    SWITCH_PROFILE("Switch to the next device profile", "Device"),
    SWITCH_PLATFORM("Switch between Android and iOS mode", "App"),
    TOGGLE_WINDOW("Show or hide the app window", "App window");

    // The ids are saved, so they must not change when the labels do
    val id: String get() = name

    fun action() = ShortcutAction.BuiltIn(id)

    /** Actions without an iOS counterpart are hidden and skipped while the iOS mode is active. */
    fun supportedOn(platform: Platform) = platform == Platform.ANDROID || this !in ANDROID_ONLY

    companion object {
        private val ANDROID_ONLY = setOf(
            CLEAR_DATA_AND_RESTART, STOP_THIRD_PARTY_APPS, KILL_BACKGROUND_PROCESSES, BACK, RECENTS, POWER,
            TOGGLE_ROTATION, TOGGLE_AIRPLANE_MODE, MIRROR_SCREEN, SWITCH_PROFILE,
        )

        fun fromId(id: String) = entries.firstOrNull { it.id == id }
    }
}

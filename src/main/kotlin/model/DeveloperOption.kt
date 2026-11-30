package model

import terminal.commands.SettingsCommands

/** A developer option that can be turned on or off with adb shell commands. */
enum class DeveloperOption(val title: String, val description: String) {
    SHOW_TAPS("Show taps", "Draws a dot where the screen is touched"),
    POINTER_LOCATION("Pointer location", "Shows touch coordinates and trails at the top"),
    LAYOUT_BOUNDS("Layout bounds", "Outlines every view's clip bounds and margins"),
    GPU_OVERDRAW("GPU overdraw", "Colors the screen by how often each pixel is drawn"),
    DONT_KEEP_ACTIVITIES("Don't keep activities", "Destroys each activity as soon as you leave it");

    fun commands(enabled: Boolean): List<String> = when (this) {
        SHOW_TAPS -> listOf(SettingsCommands.putSystem("show_touches", if (enabled) 1 else 0))
        POINTER_LOCATION -> listOf(SettingsCommands.putSystem("pointer_location", if (enabled) 1 else 0))
        LAYOUT_BOUNDS -> listOf(SettingsCommands.setProp("debug.layout", enabled), SettingsCommands.REFRESH_UI)
        GPU_OVERDRAW -> listOf(
            SettingsCommands.setProp("debug.hwui.overdraw", if (enabled) "show" else "false"),
            SettingsCommands.REFRESH_UI,
        )
        DONT_KEEP_ACTIVITIES -> listOf(SettingsCommands.putGlobal("always_finish_activities", if (enabled) 1 else 0))
    }
}

/** Presets for the three Android animation scales, which are always changed together. */
object AnimationScale {
    val presets = listOf("0", "0.5", "1", "2", "5")

    fun label(scale: String) = if (scale == "0") "Off" else "${scale}x"

    fun commands(scale: String) = listOf(
        "window_animation_scale", "transition_animation_scale", "animator_duration_scale"
    ).map { SettingsCommands.putGlobal(it, scale) }
}

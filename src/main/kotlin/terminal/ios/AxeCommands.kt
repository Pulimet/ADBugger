package terminal.ios

import utils.ShellQuote

/** Pure builders for AXe commands. AXe sends touch and keyboard input to a booted simulator. */
object AxeCommands {
    /** AXe is installed by Homebrew, which a GUI app does not have on its PATH. */
    private const val PATH_EXPORT = IdeviceCommands.PATH_EXPORT

    private fun axe(command: String, udid: String) = "${PATH_EXPORT}axe $command --udid ${ShellQuote.single(udid)}"

    fun type(udid: String, text: String) = axe("type ${ShellQuote.single(text)}", udid)

    /** [button] is one of [Button]. */
    fun button(udid: String, button: Button) = axe("button ${button.arg}", udid)

    fun key(udid: String, hidCode: Int) = axe("key $hidCode", udid)

    fun keySequence(udid: String, hidCodes: List<Int>) = axe("key-sequence --keycodes ${hidCodes.joinToString(",")}", udid)

    /** [x] and [y] are in points. */
    fun tap(udid: String, x: Int, y: Int) = axe("tap -x $x -y $y", udid)

    fun swipe(udid: String, x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) =
        axe("swipe --start-x $x1 --start-y $y1 --end-x $x2 --end-y $y2 --duration ${seconds(durationMs)}", udid)

    fun describeUi(udid: String) = axe("describe-ui", udid)

    // AXe takes seconds, and a locale with a decimal comma must not leak into the command
    private fun seconds(ms: Int) = "%d.%03d".format(java.util.Locale.ROOT, ms / 1000, ms % 1000)

    enum class Button(val arg: String) {
        HOME("home"),
        LOCK("lock"),
        SIDE("side-button"),
        SIRI("siri"),
    }
}

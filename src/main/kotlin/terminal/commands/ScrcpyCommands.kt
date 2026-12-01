package terminal.commands

object ScrcpyCommands {
    /** A live mirror of one device; the window title names the serial so several windows can be told apart. */
    fun mirror(serial: String) = "scrcpy -s $serial --window-title \"ADBugger $serial\""
}

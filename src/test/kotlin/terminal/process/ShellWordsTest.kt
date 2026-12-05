package terminal.process

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShellWordsTest {
    @Test
    fun `adb command is split like a shell`() = assertEquals(
        listOf("/sdk/adb", "-s", "emu-5554", "shell", "input text a b", "x'y"),
        ShellWords.adbArgv("/sdk/adb -s emu-5554 shell 'input text a b' \"x'y\"")
    )

    @Test
    fun `metacharacters need the shell`() {
        assertNull(ShellWords.adbArgv("adb shell ls | grep x"))
        assertNull(ShellWords.adbArgv("adb pull /sdcard/a ~/Desktop/a"))
        assertNull(ShellWords.adbArgv("adb shell echo \$HOME"))
        assertNull(ShellWords.adbArgv("adb shell echo 'unterminated"))
    }

    @Test
    fun `metacharacters inside single quotes are literal`() =
        assertEquals(listOf("adb", "shell", "a; rm -rf /"), ShellWords.adbArgv("adb shell 'a; rm -rf /'"))

    @Test
    fun `non adb commands are left to the shell`() = assertNull(ShellWords.adbArgv("echo hi"))

    @Test
    fun `windows adb commands run without cmd`() {
        assertEquals(
            listOf("C:\\Program Files\\platform-tools\\adb.exe", "-s", "emu", "shell", "ls"),
            ShellWords.adbArgvWindows("\"C:\\Program Files\\platform-tools\\adb.exe\" -s emu shell ls")
        )
        assertNull(ShellWords.adbArgvWindows("adb shell dir & calc"))
        assertNull(ShellWords.adbArgvWindows("adb shell echo %PATH%"))
        assertNull(ShellWords.adbArgvWindows("echo hi"))
    }

    @Test
    fun `process builder picks argv or cmd on windows`() {
        val creation = ProcessCreation()
        assertEquals(listOf("adb", "devices"), creation.createProcessBuilder("adb devices", true).command())
        assertEquals(listOf("cmd", "/c", "dir | find x"), creation.createProcessBuilder("dir | find x", true).command())
    }
}

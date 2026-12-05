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
}

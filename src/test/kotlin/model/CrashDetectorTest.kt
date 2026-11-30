package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CrashDetectorTest {
    private val log = listOf(
        "11-30 08:40:00.100  100  100 I Other: before",
        "11-30 08:40:01.120  1234  1250 E AndroidRuntime: FATAL EXCEPTION: main",
        "11-30 08:40:01.120  1234  1250 E AndroidRuntime: Process: com.example.app, PID: 1234",
        "11-30 08:40:01.120  1234  1250 E AndroidRuntime: java.lang.NullPointerException",
        "11-30 08:40:01.120  1234  1250 E AndroidRuntime: \tat com.example.app.Main.onCreate(Main.kt:12)",
        "11-30 08:40:01.300   500   520 W ActivityManager: Process com.example.app has died",
    )

    @Test
    fun `detects crashes and ANRs`() {
        assertEquals(CrashDetector.Kind.CRASH, CrashDetector.detect(log[1]))
        assertEquals(
            CrashDetector.Kind.ANR,
            CrashDetector.detect("11-30 08:41:00.000  500  520 E ActivityManager: ANR in com.example.app (com.example.app/.Main)")
        )
        assertNull(CrashDetector.detect(log[0]))
        assertNull(CrashDetector.detect("I Foo: user wrote ANR in com.x"))
    }

    @Test
    fun `reads the process from the ANR or crash lines`() {
        assertEquals("com.example.app", CrashDetector.processOf(log[2]))
        assertEquals("com.example.app", CrashDetector.processOf("E ActivityManager: ANR in com.example.app (x)"))
        assertNull(CrashDetector.processOf(log[0]))
    }

    @Test
    fun `stack trace is the run of lines with the same tag`() {
        assertEquals(log.subList(1, 5), CrashDetector.stackTrace(log, 1))
        assertEquals(log.subList(1, 5).joinToString("\n"), CrashDetector.copyText(log, log[1]))
        assertEquals(log[0], CrashDetector.copyText(log, log[0]))
    }

    @Test
    fun `reads the tag of brief lines`() {
        assertEquals("AndroidRuntime", CrashDetector.tag("E/AndroidRuntime( 123): FATAL EXCEPTION: main"))
    }
}

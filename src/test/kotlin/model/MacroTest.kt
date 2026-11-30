package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MacroTest {
    @Test
    fun `steps round trip through encoding`() {
        val macro = Macro("m", listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(500)))
        assertEquals(macro, Macro.decodeSteps("m", macro.encodeSteps()))
    }

    @Test
    fun `file round trip keeps names and steps`() {
        val macros = listOf(
            Macro("a b", listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(100))),
            Macro("c", listOf(MacroStep.Command("input keyevent 4")))
        )
        assertEquals(macros, MacroFile.decode(MacroFile.encode(macros)))
    }

    @Test
    fun `invalid lines are skipped`() {
        val macro = Macro.decodeSteps("m", "bogus\ndelay:abc\ndelay:-5\ncmd: \ncmd:input keyevent 4")
        assertEquals(listOf<MacroStep>(MacroStep.Command("input keyevent 4")), macro.steps)
    }

    @Test
    fun `taps and swipes round trip as screen percentages`() {
        val steps = listOf(MacroStep.Tap(5000, 2550), MacroStep.Swipe(1000, 9000, 1000, 1000, 300))
        val encoded = Macro("m", steps).encodeSteps()
        assertEquals("tap:50,25.5\nswipe:10,90,10,10,300", encoded)
        assertEquals(steps, Macro.decodeSteps("m", encoded).steps)
        assertEquals(steps[0], steps[0].withEditText(" 50 , 25.5 "))
        assertEquals(null, steps[0].withEditText("100,5"))
    }

    @Test
    fun `v1 files still decode`() {
        val macros = MacroFile.decode("# ADBugger macros v1\n@macro old\ncmd:input tap 1 2\ndelay:100\n")
        assertEquals(listOf(Macro("old", listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(100)))), macros)
    }

    @Test
    fun `recorded pixels map back to the same pixel and scale to other resolutions`() {
        val recorded = ScreenSize(1080, 2400)
        listOf(0, 1, 539, 540, 1079).forEach { x ->
            assertEquals(x, recorded.xPx(MacroStep.fraction(x, recorded.width)))
        }
        val tap = MacroStep.Tap(MacroStep.fraction(540, 1080), MacroStep.fraction(1200, 2400))
        assertEquals("input tap 720 1600", tap.shellCommand(ScreenSize(1440, 3200)))
        assertEquals(null, tap.shellCommand(null))
    }

    @Test
    fun `screen size prefers the override size`() {
        assertEquals(ScreenSize(1080, 2400), ScreenSize.parse(listOf("Physical size: 1080x2400")))
        assertEquals(
            ScreenSize(720, 1600),
            ScreenSize.parse(listOf("Physical size: 1080x2400", "Override size: 720x1600"))
        )
        assertEquals(null, ScreenSize.parse(listOf("error: device offline")))
    }

    @Test
    fun `cli one-liner computes tap pixels from the device screen size`() {
        assertEquals(
            "adb -s A shell 'set -- \$(wm size | tail -n 1 | cut -d\" \" -f3 | tr x \" \"); " +
                "input tap \$((\$1*5000/10000)) \$((\$2*2500/10000))'",
            MacroCli.oneLiner(listOf(MacroStep.Tap(5000, 2500)), listOf("A"))
        )
    }

    @Test
    fun `cli one-liner runs commands on each serial in parallel and sleeps between them`() {
        val steps = listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(1500), MacroStep.Command("input keyevent 4"))
        assertEquals(
            "adb -s a shell input tap 1 2; sleep 1.5; adb -s a shell input keyevent 4",
            MacroCli.oneLiner(steps, listOf("a"))
        )
        assertEquals(
            "adb -s a shell input tap 1 2 & adb -s b shell input tap 1 2 & wait; sleep 2",
            MacroCli.oneLiner(listOf(MacroStep.Command("input tap 1 2"), MacroStep.Delay(2000)), listOf("a", "b"))
        )
        assertEquals("sleep 0.05", MacroCli.oneLiner(listOf(MacroStep.Delay(50))))
    }

    @Test
    fun `cli one-liner without serials runs on every connected device`() {
        assertEquals(
            "S=\$(adb devices | awk 'NR>1 && \$2==\"device\"{print \$1}'); " +
                "for s in \$S; do adb -s \$s shell input keyevent 4 & done; wait; sleep 1",
            MacroCli.oneLiner(listOf(MacroStep.Command("input keyevent 4"), MacroStep.Delay(1000)))
        )
    }

    @Test
    fun `new step types round trip and validate editor text`() {
        val steps = listOf(
            MacroStep.Adb("install /tmp/app.apk"),
            MacroStep.Local("echo hi"),
            MacroStep.LaunchApp("com.example.app"),
            MacroStep.StopApp("com.example.app"),
            MacroStep.Screenshot("login"),
            MacroStep.Screenshot(),
        )
        assertEquals(steps, Macro.decodeSteps("m", Macro("m", steps).encodeSteps()).steps)
        assertEquals(null, MacroStepType.ADB.create("  "))
        assertEquals(null, MacroStepType.DELAY.create("0"))
        assertEquals(MacroStep.Tap(5000, 2500), MacroStepType.TAP.create("50, 25"))
        assertEquals(MacroStep.Screenshot(), MacroStepType.SCREENSHOT.create(""))
        assertEquals("a_b_S_1_7.png", MacroStep.Screenshot("a b").fileName("S:1", 7))
        assertEquals("monkey -p p -c android.intent.category.LAUNCHER 1", MacroStep.LaunchApp("p").shellCommand(null))
    }

    @Test
    fun `cli one-liner supports host, computer, app and screenshot steps`() {
        val steps = listOf(
            MacroStep.Adb("reverse tcp:8081 tcp:8081"),
            MacroStep.Local("echo hi"),
            MacroStep.StopApp("p"),
            MacroStep.Screenshot("x"),
        )
        assertEquals(
            "adb -s A reverse tcp:8081 tcp:8081; echo hi; adb -s A shell am force-stop p; " +
                "adb -s A exec-out screencap -p > ~/Desktop/x_A_\$(date +%s).png",
            MacroCli.oneLiner(steps, listOf("A"))
        )
        assertEquals("echo hi", MacroCli.oneLiner(listOf(MacroStep.Local("echo hi"))))
        assertEquals(
            "S=\$(adb devices | awk 'NR>1 && \$2==\"device\"{print \$1}'); " +
                "for s in \$S; do adb -s \$s install a.apk & done; wait",
            MacroCli.oneLiner(listOf(MacroStep.Adb("install a.apk")))
        )
    }

    @Test
    fun `variables resolve package, text values and serial`() {
        val steps = listOf(
            MacroStep.LaunchApp("\${package}"),
            MacroStep.Command("input text \${text:User} \${text: User }"),
            MacroStep.Adb("pull /sdcard/a.txt /tmp/\${serial}.txt"),
            MacroStep.Tap(1, 2),
        )
        assertEquals(listOf("User"), MacroVariables.textLabels(steps))
        assertTrue(MacroVariables.usesPackage(steps))
        assertFalse(MacroVariables.usesSerial(steps[0]))
        val resolved = steps.map { MacroVariables.resolve(it, "com.p", mapOf("User" to "bob")) }
        assertEquals(MacroStep.LaunchApp("com.p"), resolved[0])
        assertEquals(MacroStep.Command("input text bob bob"), resolved[1])
        assertEquals(MacroStep.Adb("pull /sdcard/a.txt /tmp/S1.txt"), MacroVariables.withSerial(resolved[2], "S1"))
        assertEquals(steps[3], resolved[3])
    }

    @Test
    fun `cli one-liner reads unknown variables and fills in the serial`() {
        val steps = listOf(
            MacroStep.StopApp("\${package}"),
            MacroStep.Command("input text \${text:Bob's name}"),
            MacroStep.Local("echo \${serial}"),
        )
        assertEquals(
            "printf 'Package: '; read -r P; printf '%s: ' 'Bob'\\''s name'; read -r T1; " +
                "adb -s A shell am force-stop \$P & adb -s B shell am force-stop \$P & wait; " +
                "adb -s A shell input text \$T1 & adb -s B shell input text \$T1 & wait; " +
                "echo A & echo B & wait",
            MacroCli.oneLiner(steps, listOf("A", "B"))
        )
        assertEquals("adb -s A shell am force-stop com.p", MacroCli.oneLiner(steps.take(1), listOf("A"), "com.p"))
    }

    @Test
    fun `wait steps keep their timeout and build device scripts`() {
        val ui = MacroStep.Wait(MacroStep.Condition.UI, "Log in", 20)
        assertEquals("waitUi:Log in @20s", ui.encode())
        assertEquals(ui, MacroStep.decode(ui.encode()))
        assertEquals(MacroStep.Wait(MacroStep.Condition.LOG, "a @b"), MacroStep.decode("waitLog:a @b"))
        assertEquals("waitActivity:.Main", MacroStep.Wait(MacroStep.Condition.ACTIVITY, ".Main").encode())
        assertEquals(null, MacroStepType.WAIT_UI.create(" @5s"))
        assertEquals(null, MacroStepType.WAIT_UI.create("x @0s"))

        val uiScript = MacroChecks.script(MacroStep.Wait(MacroStep.Condition.UI, """it's "ok""""))!!
        assertTrue("uiautomator dump" in uiScript && """-e 'text="it'\''s &quot;ok&quot;"'""" in uiScript, uiScript)
        assertTrue("$((\$(date +%s)+10))" in uiScript)
        val logScript = MacroChecks.script(MacroStep.Wait(MacroStep.Condition.LOG, "done|ok", 3))!!
        assertTrue(logScript.startsWith("timeout 3 logcat -T") && "-m 1 -e 'done|ok' ||" in logScript, logScript)
        assertEquals(35, MacroChecks.hostTimeoutSeconds(ui))
    }

    @Test
    fun `cli one-liner quotes wait scripts and splices variables`() {
        val cli = MacroCli.oneLiner(listOf(MacroStep.Wait(MacroStep.Condition.ACTIVITY, "\${text:Screen}.\${serial}")))
        assertTrue(cli.startsWith("printf '%s: ' 'Screen'; read -r T1; S="), cli)
        // Inside the host single quotes the device sees '<value>' built from "$T1" and "$s"
        assertTrue("""grep -qF -- '\'''"${'$'}T1"'.'"${'$'}s"''\'' ||""".replace(" ||", "") in cli, cli)
        assertTrue(cli.endsWith("& done; wait"), cli)
    }

    @Test
    fun `assert steps round trip and fail with a message`() {
        val steps = listOf(
            MacroStep.Assert(MacroStep.Condition.UI, "Welcome"),
            MacroStep.Assert(MacroStep.Condition.ACTIVITY, ".Home"),
            MacroStep.Assert(MacroStep.Condition.LOG, "FATAL EXCEPTION"),
        )
        assertEquals(listOf("assertUi:Welcome", "assertActivity:.Home", "assertLogAbsent:FATAL EXCEPTION"), steps.map { it.encode() })
        assertEquals(steps, steps.map { MacroStep.decode(it.encode()) })
        assertTrue(MacroChecks.script(steps[0])!!.endsWith("|| { echo '\"Welcome\" is not on screen'; exit 1; }"))
        val log = MacroChecks.script(steps[2])!!
        assertTrue(log.startsWith("if logcat -d -t \"\$(cat /data/local/tmp/adbugger_macro_start)\" | grep -m 1 -E -- 'FATAL EXCEPTION'"), log)
        assertTrue(MacroChecks.needsStartMark(steps) && !MacroChecks.needsStartMark(steps.take(2)))
        assertTrue(
            MacroCli.oneLiner(steps.drop(2), listOf("A"))
                .startsWith("adb -s A shell 'date '\\''+%m-%d %H:%M:%S.000'\\'' > /data/local/tmp/adbugger_macro_start'; adb -s A shell 'if logcat")
        )
    }

    @Test
    fun `cli repeats or loops the steps and scales sleeps by speed`() {
        val steps = listOf(MacroStep.Command("input keyevent 4"), MacroStep.Delay(1000))
        assertEquals(
            "for i in \$(seq 3); do adb -s a shell input keyevent 4; sleep 0.5; done",
            MacroCli.oneLiner(steps, listOf("a"), options = MacroPlayOptions(repeat = 3, speed = 2f))
        )
        assertEquals(
            "while :; do adb -s a shell input keyevent 4; sleep 2; done",
            MacroCli.oneLiner(steps, listOf("a"), options = MacroPlayOptions(repeat = 0, speed = 0.5f))
        )
        assertEquals(
            "printf 'Package: '; read -r P; while :; do adb -s a shell am force-stop \$P; done",
            MacroCli.oneLiner(listOf(MacroStep.StopApp("\${package}")), listOf("a"), options = MacroPlayOptions(repeat = 0))
        )
        assertEquals("1x", MacroPlayOptions.speedLabel(1f))
        assertEquals("0.5x", MacroPlayOptions.speedLabel(0.5f))
    }

    @Test
    fun `nested macros expand with the calling step as origin and cycles fail`() {
        val saved = mapOf(
            "inner" to listOf(MacroStep.Command("b"), MacroStep.Delay(5)),
            "outer" to listOf(MacroStep.RunMacro("inner"), MacroStep.Command("c")),
            "loop" to listOf(MacroStep.RunMacro("loop")),
        )
        val expanded = MacroComposition.expand(
            listOf(MacroStep.Command("a"), MacroStep.RunMacro("outer"), MacroStep.Command("d")), saved::get
        ).getOrThrow()
        assertEquals(
            listOf(MacroStep.Command("a"), MacroStep.Command("b"), MacroStep.Delay(5), MacroStep.Command("c"), MacroStep.Command("d")),
            expanded.steps
        )
        assertEquals(listOf(0, 1, 1, 1, 2), expanded.origins)
        assertEquals("Macro cycle: loop > loop", MacroComposition.expand(listOf(MacroStep.RunMacro("loop")), saved::get).exceptionOrNull()?.message)
        assertTrue(MacroComposition.expand(listOf(MacroStep.RunMacro("x")), saved::get).isFailure)
        assertEquals(MacroStep.RunMacro("My macro"), MacroStep.decode("macro: My macro "))
        assertEquals("macro:My macro", MacroStep.RunMacro("My macro").encode())
    }

    @Test
    fun `moved reorders and ignores out of range indices`() {
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").moved(2, 1))
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(0, 5))
    }
}

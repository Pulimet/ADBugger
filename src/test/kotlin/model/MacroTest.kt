package model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
    fun `touch device is read from getevent -lp`() {
        val lines = listOf(
            "add device 1: /dev/input/event1",
            "  name:     \"gpio-keys\"",
            "    KEY (0001): KEY_VOLUMEDOWN KEY_VOLUMEUP",
            "add device 2: /dev/input/event3",
            "  name:     \"touchscreen\"",
            "    ABS (0003): ABS_MT_SLOT           : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0",
            "                ABS_MT_POSITION_X     : value 0, min 0, max 1079, fuzz 0, flat 0, resolution 0",
            "                ABS_MT_POSITION_Y     : value 0, min 0, max 2399, fuzz 0, flat 0, resolution 0",
        )
        assertEquals(TouchDevice("/dev/input/event3", 1079, 2399), TouchDevice.parse(lines))
        assertEquals(null, TouchDevice.parse(lines.take(3)))
        assertEquals("getevent -lt /dev/input/event3", TouchDevice.parse(lines)!!.streamCommand())
    }

    @Test
    fun `touch device prefers the direct screen and events may carry a device prefix`() {
        val lines = listOf(
            "add device 1: /dev/input/event2",
            "    ABS (0003): ABS_MT_POSITION_X     : value 0, min 0, max 100, fuzz 0, flat 0, resolution 0",
            "                ABS_MT_POSITION_Y     : value 0, min 0, max 100, fuzz 0, flat 0, resolution 0",
            "add device 2: /dev/input/event5",
            "    ABS (0003): ABS_MT_POSITION_X     : value 0, min 0, max 1079, fuzz 0, flat 0, resolution 0",
            "                ABS_MT_POSITION_Y     : value 0, min 0, max 2399, fuzz 0, flat 0, resolution 0",
            "    input props:",
            "      INPUT_PROP_DIRECT",
        )
        assertEquals(TouchDevice("/dev/input/event5", 1079, 2399), TouchDevice.parse(lines))
        val recorder = TouchRecorder(TouchDevice("/dev/input/event5", 1079, 2399))
        assertEquals(null, recorder.feed("[  1.000000] /dev/input/event5: EV_ABS       ABS_MT_TRACKING_ID   00000001"))
    }

    private fun touch(t: String, code: String, value: String, type: String = "EV_ABS") =
        "[   $t] $type       $code       $value"

    @Test
    fun `touch recorder turns finger events into taps, swipes and long presses`() {
        val recorder = TouchRecorder(TouchDevice("/dev/input/event3", 1079, 2399))
        fun gesture(start: String, end: String, from: Pair<Int, Int>, to: Pair<Int, Int>) = listOf(
            touch(start, "ABS_MT_TRACKING_ID", "00000a1b"),
            touch(start, "ABS_MT_POSITION_X", "%08x".format(from.first)),
            touch(start, "ABS_MT_POSITION_Y", "%08x".format(from.second)),
            touch(start, "BTN_TOUCH", "DOWN", "EV_KEY"),
            touch(start, "SYN_REPORT", "00000000", "EV_SYN"),
            touch(end, "ABS_MT_POSITION_X", "%08x".format(to.first)),
            touch(end, "ABS_MT_POSITION_Y", "%08x".format(to.second)),
            touch(end, "ABS_MT_TRACKING_ID", "ffffffff"),
        ).mapNotNull(recorder::feed)

        assertEquals(
            listOf(RecordedTouch(MacroStep.Tap(4995, 4998), 80)),
            gesture("100.000000", "100.080000", 539 to 1199, 545 to 1205)
        )
        assertEquals(
            listOf(RecordedTouch(MacroStep.Swipe(4995, 7998, 4995, 1998, 300), 300)),
            gesture("101.000000", "101.300000", 539 to 1919, 539 to 479)
        )
        assertEquals(
            listOf(RecordedTouch(MacroStep.Swipe(4995, 4998, 4995, 4998, 900), 900)),
            gesture("102.000000", "102.900000", 539 to 1199, 539 to 1199)
        )
        // A second finger in another slot does not end or move the first one
        val twoFingers = listOf(
            touch("103.000000", "ABS_MT_TRACKING_ID", "00000001"),
            touch("103.000000", "ABS_MT_POSITION_X", "0000021b"),
            touch("103.000000", "ABS_MT_POSITION_Y", "000004af"),
            touch("103.010000", "ABS_MT_SLOT", "00000001"),
            touch("103.010000", "ABS_MT_TRACKING_ID", "00000002"),
            touch("103.010000", "ABS_MT_POSITION_X", "00000010"),
            touch("103.020000", "ABS_MT_TRACKING_ID", "ffffffff"),
            touch("103.030000", "ABS_MT_SLOT", "00000000"),
            touch("103.050000", "ABS_MT_TRACKING_ID", "ffffffff"),
        ).mapNotNull(recorder::feed)
        assertEquals(listOf(RecordedTouch(MacroStep.Tap(4995, 4998), 50)), twoFingers)
        assertEquals(null, recorder.feed("add device 1: /dev/input/event3"))
    }

    @Test
    fun `touch recorder keeps the last position when the kernel omits an unchanged axis`() {
        val recorder = TouchRecorder(TouchDevice("/dev/input/event1", 32767, 32767))
        val lines = """
            [   14710.430824] EV_ABS       ABS_MT_TRACKING_ID   00000007
            [   14710.430824] EV_ABS       ABS_MT_POSITION_X    00004000
            [   14710.430824] EV_ABS       ABS_MT_POSITION_Y    00004000
            [   14710.430824] EV_SYN       SYN_REPORT           00000000
            [   14710.638222] EV_ABS       ABS_MT_TRACKING_ID   ffffffff
            [   14710.638222] EV_SYN       SYN_REPORT           00000000
            [   14711.225767] EV_ABS       ABS_MT_TRACKING_ID   00000008
            [   14711.225767] EV_ABS       ABS_MT_POSITION_Y    00006590
            [   14711.225767] EV_SYN       SYN_REPORT           00000000
            [   14711.406480] EV_ABS       ABS_MT_POSITION_Y    00003e80
            [   14711.406480] EV_SYN       SYN_REPORT           00000000
            [   14711.606093] EV_ABS       ABS_MT_TRACKING_ID   ffffffff
            [   14711.606093] EV_SYN       SYN_REPORT           00000000
        """.trimIndent().lines()
        val touches = lines.mapNotNull(recorder::feed)
        assertEquals(listOf(MacroStep.Tap(5000, 5000), MacroStep.Swipe(5000, 7935, 5000, 4883, 381)), touches.map { it.step })
    }

    @Test
    fun `shortcut store keeps one shortcut per action, renames and migrates legacy data`() {
        val root = java.util.prefs.Preferences.userRoot().node("adbuggerTestShortcuts15")
        val node = root.node("shortcuts"); val legacy = root.node("legacy")
        node.clear(); legacy.clear()
        legacy.put("m", "Alt+F5")
        val store = pref.ShortcutStore(node, legacy)
        val button = CustomButton("b", CustomButtonType.ADB_SHELL, "true", Shortcut(ctrl = true, key = "B"))
        assertTrue(store.migrateLegacy(listOf(button)))
        assertFalse(store.migrateLegacy(listOf(button)))
        assertEquals(0, legacy.keys().size)
        val macro = ShortcutAction.Macro("m")
        assertEquals(
            mapOf(Shortcut(ctrl = true, key = "B") to ShortcutAction.CustomButton("b"), Shortcut(alt = true, key = "F5") to macro),
            store.loadAll()
        )
        store.set(macro, Shortcut(alt = true, key = "F6"))
        store.rename(macro, ShortcutAction.Macro("n"))
        assertEquals(Shortcut(alt = true, key = "F6"), store.loadAll().entries.first { it.value == ShortcutAction.Macro("n") }.key)
        assertEquals(2, store.loadAll().size)
        assertEquals(ShortcutAction.BuiltIn("X"), ShortcutAction.decode(ShortcutAction.BuiltIn("X").encode()))
        assertNull(ShortcutAction.decode("bogus:x"))
        root.removeNode()
    }

    @Test
    fun `moved reorders and ignores out of range indices`() {
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").moved(2, 1))
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(0, 5))
    }

    private val allSteps = listOf(
        MacroStep.Command("input keyevent 4"),
        MacroStep.Delay(300),
        MacroStep.Tap(5000, 2500),
        MacroStep.Swipe(5000, 8000, 5000, 2000, 300),
        MacroStep.Adb("install a.apk"),
        MacroStep.Local("ls"),
        MacroStep.LaunchApp("com.example.app"),
        MacroStep.StopApp("com.example.app"),
        MacroStep.Screenshot("shot"),
        MacroStep.Wait(MacroStep.Condition.ACTIVITY, ".Main", 20),
        MacroStep.Wait(MacroStep.Condition.LOG, "ok"),
        MacroStep.Wait(MacroStep.Condition.UI, "Login", 5),
        MacroStep.Assert(MacroStep.Condition.ACTIVITY, ".Main"),
        MacroStep.Assert(MacroStep.Condition.LOG, "FATAL"),
        MacroStep.Assert(MacroStep.Condition.UI, "Home"),
        MacroStep.RunMacro("other"),
        MacroStep.OpenUrl("https://example.com"),
    )

    @Test
    fun `every step type round trips and has a label`() {
        allSteps.forEach { step ->
            assertEquals(step, MacroStep.decode(step.encode()), step.label())
            assertEquals(step, step.type.create(step.editText()), step.label())
            assertEquals(step, step.withEditText(step.editText()))
            assertTrue(step.label().isNotBlank())
        }
        assertEquals(MacroStepType.entries.toSet(), allSteps.map { it.type }.toSet())
    }

    @Test
    fun `labels describe the step`() {
        assertEquals("Wait 300 ms", MacroStep.Delay(300).label())
        assertEquals("Tap 50%, 25%", MacroStep.Tap(5000, 2500).label())
        assertEquals("Screenshot", MacroStep.Screenshot().label())
        assertEquals("Wait for activity .Main (up to 20 s)", allSteps[9].label())
        assertEquals("Check no log /FATAL/ since the start", allSteps[13].label())
        assertEquals("Run macro \"other\"", allSteps[15].label())
    }

    @Test
    fun `map text and texts cover free text steps`() {
        assertEquals(
            listOf("input keyevent 4", "install a.apk", "ls", "com.example.app", "com.example.app", "shot", ".Main", "ok", "Login", ".Main", "FATAL", "Home", "https://example.com"),
            allSteps.flatMap { it.texts },
        )
        val upper = allSteps.map { it.mapText(String::uppercase) }
        assertEquals(MacroStep.Command("INPUT KEYEVENT 4"), upper[0])
        assertEquals(allSteps[1], upper[1])
        assertEquals(allSteps[15], upper[15])
        assertEquals(MacroStep.Screenshot("SHOT"), upper[8])
    }

    @Test
    fun `shell commands depend on the screen`() {
        val screen = ScreenSize(1000, 2000)
        assertEquals("input tap 500 500", allSteps[2].shellCommand(screen))
        assertEquals("input swipe 500 1600 500 400 300", allSteps[3].shellCommand(screen))
        assertNull(allSteps[2].shellCommand(null))
        assertEquals("am force-stop com.example.app", allSteps[7].shellCommand(null))
        assertTrue(allSteps[6].shellCommand(null)!!.startsWith("monkey -p com.example.app"))
        assertNull(allSteps[1].shellCommand(screen))
        assertTrue(allSteps[2].needsScreen)
        assertFalse(allSteps[0].needsScreen)
        assertFalse(allSteps[1].runsOnDevice)
        assertFalse(allSteps[5].runsOnDevice)
        assertTrue(allSteps[0].runsOnDevice)
    }

    @Test
    fun `invalid step text is rejected`() {
        assertNull(MacroStep.decode("unknown:x"))
        assertNull(MacroStep.decode("cmd:  "))
        assertNull(MacroStep.decode("delay:-1"))
        assertNull(MacroStep.decode("tap:50"))
        assertNull(MacroStep.decode("tap:50,100"))
        assertNull(MacroStep.decode("swipe:1,2,3,4,0"))
        assertNull(MacroStep.decode("waitUi:@5s"))
        assertNull(MacroStepType.DELAY.create("0"))
        assertEquals(MacroStep.Wait(MacroStep.Condition.UI, "ok", 7), MacroStep.decode("waitUi:ok @7s"))
    }

    @Test
    fun `screen size parsing, fractions and helpers`() {
        assertEquals(ScreenSize(1080, 2400), ScreenSize.parse(listOf("Physical size: 1080x2340", "Override size: 1080x2400")))
        assertNull(ScreenSize.parse(listOf("nothing")))
        assertNull(ScreenSize.parse(listOf("0x0")))
        assertEquals(0, MacroStep.fraction(-5, 100))
        assertEquals(9999, MacroStep.fraction(500, 100))
        assertEquals("a_b", MacroStep.safeName("a b"))
        assertEquals("macro_dev_1.png", MacroStep.Screenshot().fileName("dev", 1))
        assertEquals(listOf(1, 3, 2), listOf(1, 2, 3).moved(1, 2))
        assertEquals(listOf(1, 2, 3), listOf(1, 2, 3).moved(5, 0))
        assertTrue(Macro("m", allSteps.take(2)).toCliCommand().isNotBlank())
    }
}

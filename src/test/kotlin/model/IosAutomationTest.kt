package model

import model.ios.IosCommandVariables
import model.ios.IosMacroCli
import model.ios.IosMacroRouting
import model.ios.IosStepRoute
import model.ios.IosUiTree
import terminal.ios.SimctlCommands
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosAutomationTest {
    @Test
    fun commandVariables() {
        assertEquals(
            "xcrun simctl launch ABC-123 com.example.app",
            IosCommandVariables.expand("xcrun simctl launch \${udid} \${bundle}", "ABC-123", "com.example.app")
        )
        assertNull(IosCommandVariables.expand("echo \${bundle}", "ABC-123", null))
        assertNull(IosCommandVariables.expand("echo \${udid}", "a; rm -rf /", null))
        assertEquals("echo ABC", IosCommandVariables.expand("echo \${udid}", "ABC", null))
    }

    @Test
    fun androidOnlyBuiltInsAreHiddenOnIos() {
        assertFalse(BuiltInAction.BACK.supportedOn(Platform.IOS))
        assertTrue(BuiltInAction.BACK.supportedOn(Platform.ANDROID))
        assertTrue(BuiltInAction.entries.all { it.supportedOn(Platform.ANDROID) })
        assertFalse(CustomButtonType.ADB_SHELL.supportedOn(Platform.IOS))
        assertTrue(CustomButtonType.IOS_COMMAND.supportedOn(Platform.IOS))
        assertFalse(CustomButtonType.IOS_COMMAND.supportedOn(Platform.ANDROID))
    }

    @Test
    fun iosMacroKeepsItsPlatform() {
        val macro = Macro("m", listOf(MacroStep.OpenUrl("https://example.com")), platform = Platform.IOS)
        val decoded = Macro.decodeSteps("m", macro.encodeSteps())
        assertEquals(Platform.IOS, decoded.platform)
        assertEquals(macro.steps, decoded.steps)
        assertEquals(Platform.ANDROID, Macro.decodeSteps("a", "delay:100").platform)
    }

    @Test
    fun routing() {
        assertEquals(IosStepRoute.UNSUPPORTED, IosMacroRouting.route(MacroStep.Adb("devices")))
        assertEquals(IosStepRoute.SIMULATOR, IosMacroRouting.route(MacroStep.Tap(10, 10)))
        assertEquals(IosStepRoute.BOTH, IosMacroRouting.route(MacroStep.OpenUrl("https://example.com")))
    }

    @Test
    fun uiTreeSearchMatchesLabels() {
        val tree = listOf("""[{"AXLabel":"Sign In","type":"Button"}]""")
        assertTrue(IosUiTree.contains(tree, "sign in"))
        assertFalse(IosUiTree.contains(tree, "Button"))
    }

    @Test
    fun cliAndSpawn() {
        val cli = IosMacroCli.oneLiner(listOf(MacroStep.OpenUrl("https://example.com")), listOf("ABC"))
        assertTrue("simctl" in cli && "ABC" in cli)
        assertTrue(SimctlCommands.spawn("ABC", "ls").contains("simctl spawn"))
    }
}

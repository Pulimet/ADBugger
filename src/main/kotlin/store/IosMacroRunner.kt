package store

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import model.MacroStep
import model.ScreenSize
import model.ios.IosAppParser
import model.ios.IosDeviceInfoParser
import model.ios.IosMacroRouting
import model.ios.IosScreen
import model.ios.IosStepRoute
import model.ios.IosTarget
import model.ios.IosUiTree
import model.ios.UiNodeMatcher
import model.ios.UiNodeParser
import model.ios.WdaAction
import model.ios.WdaKeys
import terminal.ios.WdaClient
import terminal.ios.WdaException
import terminal.ios.AxeCommands
import terminal.ios.DevicectlCommands
import terminal.ios.IdeviceCommands
import terminal.ios.IosTerminal
import terminal.ios.SimctlCommands
import terminal.process.CommandResult
import utils.ShellQuote
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

/** Plays macro steps on iOS targets. Input and UI steps run through AXe on simulators and WebDriverAgent on real devices. */
class IosMacroRunner(
    private val terminal: IosTerminal,
    private val targets: () -> List<IosTarget>,
    /** The ready WebDriverAgent client of a real device, or null. */
    private val wda: (String) -> WdaClient? = { null },
    /** The screen size in points of a real device with a ready WebDriverAgent. */
    private val window: (String) -> ScreenSize? = { null },
) {
    private var startedAt = System.currentTimeMillis()

    fun markStart() {
        startedAt = System.currentTimeMillis()
    }

    suspend fun run(step: MacroStep, udids: List<String>, screens: MutableMap<String, ScreenSize?>): Map<String, CommandResult> =
        coroutineScope {
            udids.map { udid -> async { udid to runOn(step, udid, screens) } }.awaitAll().toMap()
        }

    private suspend fun runOn(step: MacroStep, udid: String, screens: MutableMap<String, ScreenSize?>): CommandResult {
        val target = targets().firstOrNull { it.udid == udid } ?: return failure("Target $udid is not connected")
        when (IosMacroRouting.route(step)) {
            IosStepRoute.UNSUPPORTED -> return failure("${step.type.title}: ${IosMacroRouting.UNSUPPORTED_MESSAGE}")
            IosStepRoute.SIMULATOR -> if (!target.isSimulator) {
                val client = wda(udid)
                if (client == null || !wdaCapable(step)) return CommandResult(0, listOf(IosMacroRouting.DEVICE_SKIP_MESSAGE))
                return runWda(step, client, udid)
            }
            IosStepRoute.BOTH -> {}
        }
        return when (step) {
            is MacroStep.Local -> exec(step.command)
            is MacroStep.Command -> exec(SimctlCommands.spawn(udid, step.command))
            is MacroStep.Tap -> point(udid, screens) { size -> AxeCommands.tap(udid, size.xPx(step.x), size.yPx(step.y)) }
            is MacroStep.Swipe -> point(udid, screens) { size ->
                AxeCommands.swipe(udid, size.xPx(step.x1), size.yPx(step.y1), size.xPx(step.x2), size.yPx(step.y2), step.ms)
            }

            is MacroStep.OpenUrl -> exec(if (target.isSimulator) SimctlCommands.openUrl(udid, step.url) else DevicectlCommands.openUrl(udid, step.url))
            is MacroStep.LaunchApp -> exec(
                if (target.isSimulator) SimctlCommands.launch(udid, step.packageName) else DevicectlCommands.launch(udid, step.packageName)
            )

            is MacroStep.StopApp -> stop(target, step.packageName)
            is MacroStep.Screenshot -> screenshot(target, step)
            is MacroStep.Wait -> if (step.condition == MacroStep.Condition.UI) waitUi(udid, step) else waitLog(udid, step)
            is MacroStep.Assert -> if (step.condition == MacroStep.Condition.UI) assertUi(udid, step) else assertNoLog(udid, step)
            is MacroStep.Delay, is MacroStep.RunMacro, is MacroStep.Adb -> CommandResult(0, emptyList())
        }
    }

    private fun wdaCapable(step: MacroStep) = when (step) {
        is MacroStep.Tap, is MacroStep.Swipe -> true
        is MacroStep.Local -> WdaAction.fromAxe(step.command) != null
        is MacroStep.Wait -> step.condition == MacroStep.Condition.UI
        is MacroStep.Assert -> step.condition == MacroStep.Condition.UI
        else -> false
    }

    /** Input and UI steps on a real device go through WebDriverAgent, one session per device. */
    private suspend fun runWda(step: MacroStep, client: WdaClient, udid: String): CommandResult = try {
        when (step) {
            is MacroStep.Tap -> pointsOf(udid) { size -> client.tap(size.xPx(step.x), size.yPx(step.y)) }
            is MacroStep.Swipe -> pointsOf(udid) { size ->
                client.swipe(size.xPx(step.x1), size.yPx(step.y1), size.xPx(step.x2), size.yPx(step.y2), step.ms)
            }

            is MacroStep.Local -> {
                when (val action = WdaAction.fromAxe(step.command)) {
                    is WdaAction.Type -> client.keys(action.text)
                    is WdaAction.Button -> when (action.name) {
                        "home" -> client.pressButton("home")
                        "lock", "side-button" -> client.lock()
                        else -> client.siri("")
                    }

                    is WdaAction.Key -> client.keys(WdaKeys.forHid(action.hidCode) ?: throw WdaException("this key is not supported on real devices"))
                    null -> {}
                }
                CommandResult(0, emptyList())
            }

            is MacroStep.Wait -> {
                val found = withTimeoutOrNull(step.timeoutSec * 1000L) {
                    while (!UiNodeMatcher.contains(client.source(), step.target)) delay(POLL_MS)
                    true
                }
                if (found == true) CommandResult(0, emptyList()) else failure("\"${step.target}\" did not appear within ${step.timeoutSec} s")
            }

            is MacroStep.Assert ->
                if (UiNodeMatcher.contains(client.source(), step.target)) CommandResult(0, emptyList()) else failure("\"${step.target}\" is not on screen")

            else -> CommandResult(0, listOf(IosMacroRouting.DEVICE_SKIP_MESSAGE))
        }
    } catch (e: Exception) {
        failure("WebDriverAgent: ${e.message}")
    }

    private suspend fun pointsOf(udid: String, action: suspend (ScreenSize) -> Unit): CommandResult {
        val size = window(udid) ?: return failure("Could not read the screen size of $udid")
        action(size)
        return CommandResult(0, emptyList())
    }

    private fun failure(message: String) = CommandResult(-1, emptyList(), listOf(message))

    private suspend fun exec(command: String) = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)

    private suspend fun point(udid: String, screens: MutableMap<String, ScreenSize?>, command: (ScreenSize) -> String): CommandResult {
        if (udid !in screens) screens[udid] = screenPoints(udid)
        val size = screens[udid] ?: return failure("Could not read the screen size of $udid")
        return exec(command(size))
    }

    private suspend fun screenPoints(udid: String): ScreenSize? {
        val env = IosDeviceInfoParser.keyValues(terminal.simulatorEnv(udid).output)
        return IosScreen.pointsFromEnv(env)
            ?: IosScreen.pointsFromDescribeUi(terminal.run(AxeCommands.describeUi(udid), IosTerminal.LIST_TIMEOUT_SECONDS).output)
    }

    private suspend fun stop(target: IosTarget, bundleId: String): CommandResult {
        if (target.isSimulator) {
            // Stopping an app that is not running makes terminate fail, which is fine
            exec(SimctlCommands.terminate(target.udid, bundleId))
            return CommandResult(0, emptyList())
        }
        val apps = IosAppParser.parseDeviceApps(terminal.run(DevicectlCommands.listApps(target.udid, true), IosTerminal.LIST_TIMEOUT_SECONDS).output)
        val processes = IosAppParser.parseProcesses(terminal.run(DevicectlCommands.processes(target.udid), IosTerminal.LIST_TIMEOUT_SECONDS).output)
        val pid = apps.firstOrNull { it.bundleId == bundleId }?.let { IosAppParser.pidOf(it, processes) }
            ?: return CommandResult(0, listOf("$bundleId is not running"))
        return exec(DevicectlCommands.terminate(target.udid, pid))
    }

    private suspend fun screenshot(target: IosTarget, step: MacroStep.Screenshot): CommandResult {
        val file = File(File(System.getProperty("user.home"), "Desktop"), step.fileName(target.udid, System.currentTimeMillis()))
        val path = file.absolutePath
        if (target.isSimulator) return exec(SimctlCommands.screenshot(target.udid, path))
        val result = exec(DevicectlCommands.screenshot(target.udid, path))
        return if (result.isSuccess) result else exec(IdeviceCommands.screenshot(target.udid, path))
    }

    private suspend fun uiHas(udid: String, target: String): Boolean {
        val lines = terminal.run(AxeCommands.describeUi(udid), IosTerminal.LIST_TIMEOUT_SECONDS).output
        return UiNodeParser.fromAxe(lines)?.let { UiNodeMatcher.contains(it, target) } ?: IosUiTree.contains(lines, target)
    }

    private suspend fun waitUi(udid: String, step: MacroStep.Wait): CommandResult {
        val found = withTimeoutOrNull(step.timeoutSec * 1000L) {
            while (!uiHas(udid, step.target)) delay(POLL_MS)
            true
        }
        return if (found == true) CommandResult(0, emptyList()) else failure("\"${step.target}\" did not appear within ${step.timeoutSec} s")
    }

    private suspend fun assertUi(udid: String, step: MacroStep.Assert) =
        if (uiHas(udid, step.target)) CommandResult(0, emptyList()) else failure("\"${step.target}\" is not on screen")

    private suspend fun waitLog(udid: String, step: MacroStep.Wait): CommandResult {
        val regex = runCatching { Regex(step.target) }.getOrElse { return failure("Invalid regex: ${step.target}") }
        val found = coroutineScope {
            val hit = CompletableDeferred<Boolean>()
            val job = launch {
                terminal.stream(SimctlCommands.logStream(udid, "debug", null)) { if (regex.containsMatchIn(it)) hit.complete(true) }
                hit.complete(false)
            }
            val ok = withTimeoutOrNull(step.timeoutSec * 1000L) { hit.await() } ?: false
            job.cancel()
            ok
        }
        return if (found) CommandResult(0, emptyList()) else failure("No log matching /${step.target}/ within ${step.timeoutSec} s")
    }

    private suspend fun assertNoLog(udid: String, step: MacroStep.Assert): CommandResult {
        val start = SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(Date(startedAt))
        val command = "xcrun simctl spawn ${ShellQuote.single(udid)} log show --start ${ShellQuote.single(start)} --style compact" +
            " | grep -E ${ShellQuote.single(step.target)} | head -n 3"
        val lines = exec(command).output.filter { it.isNotBlank() }
        return if (lines.isEmpty()) CommandResult(0, emptyList()) else CommandResult(1, lines, listOf("Found a log matching /${step.target}/"))
    }

    private companion object {
        const val POLL_MS = 1000L
    }
}

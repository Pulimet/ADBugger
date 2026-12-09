package store

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import model.BugReport
import model.Gallery
import model.MacroStep
import model.MacroVariables
import model.ScreenSize
import model.ios.IosKeys
import model.ios.IosScreen
import model.ios.IosDeviceInfoParser
import model.ios.IosTarget
import model.ios.IosTool
import terminal.ios.AxeCommands
import terminal.ios.DevicectlCommands
import terminal.ios.IdeviceCommands
import terminal.ios.IosTerminal
import terminal.ios.SimctlCommands

/** iOS input and capture: simulator touch and keyboard through AXe, clipboard, screenshots, recording and mirroring. */
interface IosInputOps : IosAppOps {
    private fun simulatorsOrLog(what: String): List<IosTarget> {
        val targets = resolveIosTargets()
        val sims = targets.filter { it.isSimulator }
        if (targets.isEmpty()) log("Boot a simulator first")
        else if (sims.isEmpty()) log("$what works on simulators only")
        return sims
    }

    private fun axeMissing(output: List<String>) = output.any { it.contains("command not found") }

    private fun runAxe(title: String, command: (String) -> String) {
        val terminal = iosTerminal ?: return
        val sims = simulatorsOrLog("Touch and keyboard input")
        if (sims.isEmpty()) return
        launch {
            coroutineScope {
                sims.map { sim ->
                    async {
                        val result = terminal.run(command(sim.udid), IosTerminal.ACTION_TIMEOUT_SECONDS)
                        if (result.isSuccess) return@async
                        if (axeMissing(result.lines)) {
                            log("AXe is not installed. Install it with: ${IosTool.AXE.installHint}")
                            updateIos { copy(tools = tools + (IosTool.AXE to tools.getValue(IosTool.AXE).copy(status = Status.FAIL))) }
                        } else {
                            log("$title failed on ${sim.name}: ${result.lines.lastOrNull().orEmpty()}")
                        }
                    }
                }.awaitAll()
            }
        }
    }

    // Buttons, keys and text are recorded as AXe commands; ${serial} becomes the UDID of each target when the macro plays
    fun onIosButton(button: AxeCommands.Button) {
        recordMacroStep(MacroStep.Local(AxeCommands.button(MacroVariables.SERIAL, button)))
        runAxe("Button ${button.arg}") { AxeCommands.button(it, button) }
    }

    fun onIosKey(hidCode: Int) {
        recordMacroStep(MacroStep.Local(AxeCommands.key(MacroVariables.SERIAL, hidCode)))
        runAxe("Key") { AxeCommands.key(it, hidCode) }
    }

    fun onIosSendText(text: String) {
        if (text.isEmpty()) return
        recordMacroStep(MacroStep.Local(AxeCommands.type(MacroVariables.SERIAL, text)))
        runAxe("Typing") { AxeCommands.type(it, text) }
    }

    fun onIosTap(x: Int, y: Int) {
        macroRecorder.screen?.let { recordMacroStep(MacroStep.Tap(MacroStep.fraction(x, it.width), MacroStep.fraction(y, it.height))) }
        runAxe("Tap") { AxeCommands.tap(it, x, y) }
    }

    fun onIosSwipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) {
        macroRecorder.screen?.let {
            fun fx(px: Int) = MacroStep.fraction(px, it.width)
            fun fy(px: Int) = MacroStep.fraction(px, it.height)
            recordMacroStep(MacroStep.Swipe(fx(x1), fy(y1), fx(x2), fy(y2), durationMs))
        }
        runAxe("Swipe") { AxeCommands.swipe(it, x1, y1, x2, y2, durationMs) }
    }

    /** Forwards the computer keyboard to the simulators while the Input toggle is on. */
    fun onIosKeyEvent(event: KeyEvent): Boolean {
        if (!state.isUserForwardInputEnabled || event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed) return false
        IosKeys.forKey(event.key)?.let {
            onIosKey(it)
            return true
        }
        val code = event.utf16CodePoint
        if (code < ' '.code || code == DELETE_CODE) return false
        onIosSendText(String(Character.toChars(code)))
        return true
    }

    fun iosCopyToDevice(text: String) {
        val terminal = iosTerminal ?: return
        val target = infoIosTarget ?: return log("Connect or boot an iOS target first")
        launch {
            val command = if (target.isSimulator) SimctlCommands.pasteboardCopy(target.udid, text)
            else DevicectlCommands.pasteboardCopy(target.udid, text)
            val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
            if (!result.isSuccess) log("Copy to ${target.name} failed: ${result.lines.lastOrNull().orEmpty()}")
        }
    }

    fun iosPasteFromDevice() {
        val terminal = iosTerminal ?: return
        val target = infoIosTarget ?: return log("Connect or boot an iOS target first")
        launch {
            val command = if (target.isSimulator) SimctlCommands.pasteboardPaste(target.udid)
            else DevicectlCommands.pasteboardPaste(target.udid)
            val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
            if (!result.isSuccess) return@launch log("Read from ${target.name} failed: ${result.lines.lastOrNull().orEmpty()}")
            val text = result.output.joinToString("\n").trimEnd('\n')
            updateIos { copy(deviceClipboard = text) }
            runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
        }
    }

    /** Saves a screenshot of [target] to [file]. A real device falls back to libimobiledevice when devicectl fails. */
    suspend fun screenshot(terminal: IosTerminal, target: IosTarget, file: File): Boolean {
        val path = file.absolutePath
        if (target.isSimulator) return terminal.run(SimctlCommands.screenshot(target.udid, path), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess
        if (terminal.run(DevicectlCommands.screenshot(target.udid, path), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess) return true
        return terminal.run(IdeviceCommands.screenshot(target.udid, path), IosTerminal.ACTION_TIMEOUT_SECONDS).isSuccess
    }

    /** Names a gallery file per target; names that two targets share get the start of the UDID. */
    fun iosSnapshotName(target: IosTarget, all: List<IosTarget>, stamp: Long): String {
        val duplicate = all.count { it.name == target.name } > 1
        return Gallery.fileName(if (duplicate) "${target.name}_${target.udid.take(UDID_PREFIX)}" else target.name, stamp)
    }

    fun onIosSnapshot() {
        val terminal = iosTerminal ?: return
        val targets = resolveIosTargets()
        if (targets.isEmpty()) return log("Connect or boot an iOS target first")
        val stamp = System.currentTimeMillis()
        launch {
            utils.SafeFiles.privateDir(galleryDir)
            coroutineScope {
                targets.map { target ->
                    async {
                        val file = File(galleryDir, iosSnapshotName(target, targets, stamp))
                        if (!screenshot(terminal, target, file)) log("Screenshot of ${target.name} failed")
                    }
                }.awaitAll()
            }
            setState { copy(galleryFiles = Gallery.list(galleryDir)) }
        }
    }

    /** Screenshot of the first selected target in a temp file, or null when it cannot be taken. */
    suspend fun capturePreviewIos(): File? {
        val terminal = iosTerminal ?: return null
        val target = infoIosTarget ?: run {
            log("Connect or boot an iOS target first")
            return null
        }
        val file = File.createTempFile("adbugger_ios_preview", ".png")
        if (screenshot(terminal, target, file) && file.length() > 0) return file
        file.delete()
        log("Screenshot of ${target.name} failed")
        return null
    }

    /** The size of the first simulator's screen in points, which is what taps use. Null for a real device. */
    suspend fun iosScreenPoints(): ScreenSize? {
        val terminal = iosTerminal ?: return null
        val sim = resolveIosTargets().firstOrNull { it.isSimulator } ?: return null
        val env = IosDeviceInfoParser.keyValues(terminal.simulatorEnv(sim.udid).output)
        return IosScreen.pointsFromEnv(env)
            ?: IosScreen.pointsFromDescribeUi(terminal.run(AxeCommands.describeUi(sim.udid), IosTerminal.LIST_TIMEOUT_SECONDS).output)
    }

    /** Touch input needs a simulator, so the touch pad is view only for real devices. */
    val isIosInputViewOnly: Boolean get() = resolveIosTargets().none { it.isSimulator }

    fun onIosRecord() {
        val terminal = iosTerminal ?: return
        if (state.isRecording) {
            launch { resolveIosTargets().filter { it.isSimulator }.forEach { terminal.run(SimctlCommands.stopRecording(it.udid), IosTerminal.TOOL_TIMEOUT_SECONDS) } }
            return
        }
        val sims = simulatorsOrLog("Screen recording")
        if (sims.isEmpty()) return
        setState { copy(isRecording = true) }
        val stamp = System.currentTimeMillis()
        val desktop = File(System.getProperty("user.home"), "Desktop")
        launch {
            try {
                coroutineScope {
                    sims.map { sim ->
                        async {
                            val file = File(desktop, "rec_${BugReport.safeName(sim.name)}_${sim.udid.take(UDID_PREFIX)}_$stamp.mp4")
                            terminal.stream(SimctlCommands.recordVideo(sim.udid, file.absolutePath)) { }
                            if (file.exists()) log("Recording saved to ${file.absolutePath}") else log("Recording of ${sim.name} failed")
                        }
                    }.awaitAll()
                }
            } finally {
                setState { copy(isRecording = false) }
            }
        }
    }

    /** Brings the Simulator window of the first selected simulator to the front. */
    fun onIosMirror() {
        val terminal = iosTerminal ?: return
        val sim = simulatorsOrLog("Mirroring").firstOrNull() ?: return
        launch { terminal.run(SimctlCommands.openInSimulator(sim.udid), IosTerminal.TOOL_TIMEOUT_SECONDS) }
    }

    private companion object {
        const val DELETE_CODE = 127
        const val UDID_PREFIX = 8
    }
}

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
import model.ios.IosInputRoute
import model.ios.IosInputRouting
import model.ios.IosKeys
import model.ios.IosScreen
import model.ios.MirrorQuality
import model.ios.UiNodeParser
import model.ios.WdaKeys
import model.ios.WdaState
import terminal.ios.WdaClient
import terminal.ios.WdaCommands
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
    /** WebDriverAgent of the real devices. Null when iOS tooling is not available. */
    val iosWda: WdaManager?
    val iosWdaBuilder: WdaBuilder?

    private fun simulatorsOrLog(what: String): List<IosTarget> {
        val targets = resolveIosTargets()
        val sims = targets.filter { it.isSimulator }
        if (targets.isEmpty()) log("Boot a simulator first")
        else if (sims.isEmpty()) log("$what works on simulators only")
        return sims
    }

    private fun axeMissing(output: List<String>) = output.any { it.contains("command not found") }

    private suspend fun runAxeOn(terminal: IosTerminal, title: String, target: IosTarget, command: String) {
        val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
        if (result.isSuccess) return
        if (axeMissing(result.lines)) {
            log("AXe is not installed. Install it with: ${IosTool.AXE.installHint}")
            updateIos { copy(tools = tools + (IosTool.AXE to tools.getValue(IosTool.AXE).copy(status = Status.FAIL))) }
        } else {
            log("$title failed on ${target.name}: ${result.lines.lastOrNull().orEmpty()}")
        }
    }

    /**
     * Sends one input to every selected target: simulators through AXe, real devices through WebDriverAgent when it is ready.
     * A null [wda] means the input has no WebDriverAgent counterpart.
     */
    private fun runInput(title: String, axe: ((String) -> String)?, wda: (suspend (WdaClient, WdaState) -> Unit)?) {
        val terminal = iosTerminal ?: return
        val targets = resolveIosTargets()
        if (targets.isEmpty()) return log("Connect or boot an iOS target first")
        launch {
            coroutineScope {
                targets.map { target ->
                    async {
                        val wdaState = state.ios.wda[target.udid] ?: WdaState()
                        when (IosInputRouting.route(target.isSimulator, wdaState.isReady)) {
                            IosInputRoute.AXE -> if (axe != null) runAxeOn(terminal, title, target, axe(target.udid))
                            else log("$title is not available on simulators")

                            IosInputRoute.WDA -> {
                                val client = iosWda?.client(target.udid)
                                if (wda == null || client == null) return@async log("$title is not available through WebDriverAgent")
                                try {
                                    wda(client, wdaState)
                                } catch (e: Exception) {
                                    log("$title failed on ${target.name}: ${e.message}")
                                }
                            }

                            IosInputRoute.DISABLED -> log("$title on ${target.name} needs WebDriverAgent. Start it on the Devices page")
                        }
                    }
                }.awaitAll()
            }
        }
    }

    // Buttons, keys and text are recorded as AXe commands; ${serial} becomes the UDID of each target when the macro plays
    fun onIosButton(button: AxeCommands.Button) {
        recordMacroStep(MacroStep.Local(AxeCommands.button(MacroVariables.SERIAL, button)))
        runInput("Button ${button.arg}", { AxeCommands.button(it, button) }) { client, _ ->
            when (button) {
                AxeCommands.Button.HOME -> client.pressButton("home")
                AxeCommands.Button.LOCK, AxeCommands.Button.SIDE -> client.lock()
                AxeCommands.Button.SIRI -> client.siri("")
            }
        }
    }

    fun onIosWdaButton(name: String) = runInput("Button $name", null) { client, _ -> client.pressButton(name) }

    fun onIosUnlock() = runInput("Unlock", null) { client, _ -> client.unlock() }

    fun onIosSiri(text: String) = runInput("Siri", null) { client, _ -> client.siri(text) }

    fun onIosKey(hidCode: Int) {
        recordMacroStep(MacroStep.Local(AxeCommands.key(MacroVariables.SERIAL, hidCode)))
        runInput("Key", { AxeCommands.key(it, hidCode) }) { client, _ ->
            client.keys(WdaKeys.forHid(hidCode) ?: throw IllegalStateException("this key is not supported on real devices"))
        }
    }

    fun onIosSendText(text: String) {
        if (text.isEmpty()) return
        recordMacroStep(MacroStep.Local(AxeCommands.type(MacroVariables.SERIAL, text)))
        runInput("Typing", { AxeCommands.type(it, text) }) { client, _ -> client.keys(text) }
    }

    fun onIosTap(x: Int, y: Int) {
        macroRecorder.screen?.let { recordMacroStep(MacroStep.Tap(MacroStep.fraction(x, it.width), MacroStep.fraction(y, it.height))) }
        runInput("Tap", { AxeCommands.tap(it, x, y) }) { client, _ -> client.tap(x, y) }
    }

    fun onIosSwipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) {
        macroRecorder.screen?.let {
            fun fx(px: Int) = MacroStep.fraction(px, it.width)
            fun fy(px: Int) = MacroStep.fraction(px, it.height)
            recordMacroStep(MacroStep.Swipe(fx(x1), fy(y1), fx(x2), fy(y2), durationMs))
        }
        runInput("Swipe", { AxeCommands.swipe(it, x1, y1, x2, y2, durationMs) }) { client, _ -> client.swipe(x1, y1, x2, y2, durationMs) }
    }

    fun onIosLongPress(x: Int, y: Int, durationMs: Int) = runInput("Long press", null) { client, _ -> client.longPress(x, y, durationMs) }

    /** Starts WebDriverAgent on every selected real device that has it stopped. */
    fun startIosWda() {
        val wda = iosWda ?: return
        val devices = resolveIosTargets().filter { !it.isSimulator }
        if (devices.isEmpty()) return log("Connect a real device first")
        devices.forEach { wda.start(it) }
    }

    fun startIosWda(target: IosTarget) {
        iosWda?.start(target)
    }

    fun stopIosWda(udid: String) {
        iosWda?.stop(udid)
    }

    /** Reads the alert on the first target with a ready runner. Empty when there is none. */
    fun refreshIosAlert() {
        val target = resolveIosTargets().firstOrNull { iosWda?.client(it.udid) != null } ?: return
        launch {
            val text = iosWda?.client(target.udid)?.alertText().orEmpty()
            if (text != state.ios.wdaAlert) updateIos { copy(wdaAlert = text) }
        }
    }

    /** Accepts or dismisses the alert, optionally by the name of one of its buttons. */
    fun answerIosAlert(accept: Boolean, button: String? = null) {
        runInput(if (accept) "Accept alert" else "Dismiss alert", null) { client, _ ->
            if (accept) client.acceptAlert(button) else client.dismissAlert(button)
        }
        updateIos { copy(wdaAlert = "") }
    }

    /** Loads the screen hierarchy of the first target: WebDriverAgent for a real device, AXe for a simulator. */
    fun loadIosUiTree() {
        val terminal = iosTerminal ?: return
        val target = infoIosTarget ?: return log("Connect or boot an iOS target first")
        updateIos { copy(isUiTreeLoading = true) }
        launch {
            val tree = try {
                if (target.isSimulator) UiNodeParser.fromAxe(terminal.run(AxeCommands.describeUi(target.udid), IosTerminal.LIST_TIMEOUT_SECONDS).output)
                else iosWda?.client(target.udid)?.source()
            } catch (e: Exception) {
                log("UI hierarchy failed: ${e.message}")
                null
            }
            if (tree == null) log("No UI hierarchy. " + if (target.isSimulator) "Is AXe installed?" else "Start WebDriverAgent first.")
            updateIos { copy(uiTree = tree, isUiTreeLoading = false) }
        }
    }

    /** Finds the element named [query] and clicks it, or types [text] into it when given. */
    fun iosElementAction(query: String, text: String?) {
        val target = infoIosTarget ?: return log("Connect or boot an iOS target first")
        val client = iosWda?.client(target.udid) ?: return log("Element actions need WebDriverAgent. Start it on the Devices page")
        launch {
            try {
                val id = client.findElement(query) ?: return@launch log("No element matches \"$query\"")
                if (text == null) client.click(id) else client.typeInto(id, text)
            } catch (e: Exception) {
                log("Element action failed: ${e.message}")
            }
        }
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

    /** A real device uses devicectl first (WebDriverAgent cannot read the pasteboard on recent iOS versions) and WebDriverAgent as the fallback. */
    fun iosCopyToDevice(text: String) {
        val terminal = iosTerminal ?: return
        val target = infoIosTarget ?: return log("Connect or boot an iOS target first")
        val client = iosWda?.client(target.udid)
        launch {
            val command = if (target.isSimulator) SimctlCommands.pasteboardCopy(target.udid, text)
            else DevicectlCommands.pasteboardCopy(target.udid, text)
            val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
            if (result.isSuccess) return@launch
            if (!target.isSimulator && client != null) {
                runCatching { client.setPasteboard(text) }.onFailure { log("Copy to ${target.name} failed: ${it.message}") }
            } else {
                log("Copy to ${target.name} failed: ${result.lines.lastOrNull().orEmpty()}")
            }
        }
    }

    fun iosPasteFromDevice() {
        val terminal = iosTerminal ?: return
        val target = infoIosTarget ?: return log("Connect or boot an iOS target first")
        val client = iosWda?.client(target.udid)
        launch {
            val command = if (target.isSimulator) SimctlCommands.pasteboardPaste(target.udid)
            else DevicectlCommands.pasteboardPaste(target.udid)
            val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
            val text = when {
                result.isSuccess -> result.output.joinToString("\n").trimEnd('\n')
                !target.isSimulator && client != null ->
                    try { client.getPasteboard() } catch (e: Exception) { return@launch log("Read from ${target.name} failed: ${e.message}") }
                else -> return@launch log("Read from ${target.name} failed: ${result.lines.lastOrNull().orEmpty()}")
            }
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

    /** The size of the screen of the first target in points, which is what taps use. A real device needs a ready WebDriverAgent. */
    suspend fun iosScreenPoints(): ScreenSize? {
        val terminal = iosTerminal ?: return null
        val first = resolveIosTargets().firstOrNull() ?: return null
        if (!first.isSimulator) return state.ios.wda[first.udid]?.takeIf { it.isReady }?.window
        val sim = first
        val env = IosDeviceInfoParser.keyValues(terminal.simulatorEnv(sim.udid).output)
        return IosScreen.pointsFromEnv(env)
            ?: IosScreen.pointsFromDescribeUi(terminal.run(AxeCommands.describeUi(sim.udid), IosTerminal.LIST_TIMEOUT_SECONDS).output)
    }

    /** Touch input needs a simulator or a real device with a ready WebDriverAgent, otherwise the touch pad is view only. */
    val isIosInputViewOnly: Boolean get() = resolveIosTargets().none { it.isSimulator || state.ios.wda[it.udid]?.isReady == true }

    fun setIosMirrorQuality(quality: MirrorQuality) =
        runInput("Mirror quality", null) { client, _ -> client.setMirrorQuality(quality.framerate, quality.scaling, quality.quality) }

    /** Records the mirror of the first real device with a ready WebDriverAgent as MP4 through ffmpeg. */
    private fun toggleMirrorRecording(): Boolean {
        val wda = iosWda ?: return false
        val device = resolveIosTargets().firstOrNull { !it.isSimulator && state.ios.wda[it.udid]?.isReady == true } ?: return false
        if (state.ios.isRecordingMirror) {
            wda.stopRecording(device.udid, WdaCommands.stopRecordMirror(state.ios.wda.getValue(device.udid).mjpegUrl))
            return true
        }
        if (state.ios.tools.getValue(IosTool.FFMPEG).status != Status.OK) {
            log("Recording a real device needs ffmpeg. Install it with: ${IosTool.FFMPEG.installHint}")
            return true
        }
        val file = File(File(System.getProperty("user.home"), "Desktop"), "rec_${BugReport.safeName(device.name)}_${device.udid.take(UDID_PREFIX)}_${System.currentTimeMillis()}.mp4")
        updateIos { copy(isRecordingMirror = true) }
        wda.startRecording(device.udid, WdaCommands.recordMirror(state.ios.wda.getValue(device.udid).mjpegUrl, file.absolutePath)) { code ->
            updateIos { copy(isRecordingMirror = false) }
            if (file.exists() && file.length() > 0) log("Recording saved to ${file.absolutePath}") else log("Recording of ${device.name} failed (code $code)")
        }
        return true
    }

    fun onIosRecord() {
        val terminal = iosTerminal ?: return
        if (state.isRecording) {
            launch { resolveIosTargets().filter { it.isSimulator }.forEach { terminal.run(SimctlCommands.stopRecording(it.udid), IosTerminal.TOOL_TIMEOUT_SECONDS) } }
            return
        }
        if (toggleMirrorRecording()) return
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

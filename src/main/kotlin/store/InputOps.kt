package store

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import model.Annotation
import model.Annotator
import model.DeviceInfo
import model.Gallery
import model.MacroStep
import model.ScreenSize
import model.UpdateChecker
import store.AppStore.Companion.MAX_UI_SCALE
import store.AppStore.Companion.MIN_UI_SCALE
import store.AppStore.Companion.UI_SCALE_STEP
import terminal.commands.AmCommands
import terminal.commands.InputCommands
import utils.Escaping
import utils.KeysConverter

interface InputOps : StoreContext {
    fun onHomeClick() {
        recordMacroCommand(AmCommands.getShowHome())
        launch { terminal.showHome(state.selectedTargetsList) }
    }

    fun checkForUpdates() {
        launch(Dispatchers.IO) {
            UpdateChecker.check(version)?.let { setState { copy(updateInfo = it) } }
        }
    }

    fun openReleasePage() {
        val url = state.updateInfo?.url?.takeIf(UpdateChecker::isTrustedReleaseUrl) ?: UpdateChecker.RELEASES_PAGE
        runCatching { Desktop.getDesktop().browse(URI.create(url)) }
    }

    fun copyBrewUpdateCommand() {
        Toolkit.getDefaultToolkit().systemClipboard
            .setContents(StringSelection(UpdateChecker.BREW_COMMAND), null)
    }

    fun onSettingsClick() {
        recordMacroCommand(AmCommands.getShowSettings())
        launch { terminal.showSettings(state.selectedTargetsList) }
    }

    fun onRecentClick() {
        recordMacroCommand(InputCommands.getShowRecentApps())
        launch { terminal.showRecentApps(state.selectedTargetsList) }
    }

    fun onBackClick() {
        recordMacroCommand(InputCommands.getPressBack())
        launch { terminal.pressBack(state.selectedTargetsList) }
    }

    fun onTabClick() {
        recordMacroCommand(InputCommands.getPressTab())
        launch { terminal.pressTab(state.selectedTargetsList) }
    }

    fun onEnterClick() {
        recordMacroCommand(InputCommands.getPressEnter())
        launch { terminal.pressEnter(state.selectedTargetsList) }
    }

    fun onPowerClick() {
        recordMacroCommand(InputCommands.getPressPower())
        launch { terminal.pressPower(state.selectedTargetsList) }
    }

    fun onSnapClick() {
        launch {
            terminal.takeSnapshot(state.selectedTargetsList)
            refreshGallery()
        }
    }

    /** Reads the summary of one device and keeps it by serial. */
    fun loadDeviceInfo(serial: String) {
        launch {
            val result = terminal.runScriptPerDevice(
                mapOf(serial to DeviceInfo.SCRIPT), DeviceInfo.SCRIPT_TIMEOUT_SECONDS
            )[serial] ?: return@launch
            val info = DeviceInfo.parse(result.output)
            setState { copy(deviceInfo = deviceInfo + (serial to info)) }
        }
    }

    fun refreshGallery() {
        setState { copy(galleryFiles = Gallery.list(galleryDir)) }
    }

    fun openGalleryFolder() {
        galleryDir.mkdirs()
        folderOpener(galleryDir)
    }

    fun copyGalleryImage(file: File) {
        val image = runCatching { javax.imageio.ImageIO.read(file) }.getOrNull()
        if (image == null) log("Cannot read ${file.name}") else imageCopier(image)
    }

    fun deleteGalleryImage(file: File) {
        file.delete()
        refreshGallery()
    }

    /** Saves a copy of [file] with the marks drawn on it, so the original stays as it was. */
    fun saveAnnotatedImage(file: File, marks: List<Annotation>): File? {
        val saved = Annotator.saveCopy(file, marks)
        if (saved == null) log("Cannot annotate ${file.name}")
        refreshGallery()
        return saved
    }

    fun onRecordClick() {
        if (state.isRecording) {
            launch { terminal.stopRecording(state.selectedTargetsList) }
            return
        }
        setState { copy(isRecording = true) }
        launch {
            try {
                terminal.startRecording(state.selectedTargetsList)
            } finally {
                setState { copy(isRecording = false) }
            }
        }
    }

    fun onDayClick() {
        launch { terminal.setDarkModeOff(state.selectedTargetsList) }
    }

    fun onNightClick() {
        launch { terminal.setDarkModeOn(state.selectedTargetsList) }
    }

    fun onUpClick() {
        recordMacroCommand(InputCommands.getUp())
        launch { terminal.pressUp(state.selectedTargetsList) }
    }

    fun onDownClick() {
        recordMacroCommand(InputCommands.getDown())
        launch { terminal.pressDown(state.selectedTargetsList) }
    }

    fun onLeftClick() {
        recordMacroCommand(InputCommands.getLeft())
        launch { terminal.pressLeft(state.selectedTargetsList) }
    }

    fun onRightClick() {
        recordMacroCommand(InputCommands.getRight())
        launch { terminal.pressRight(state.selectedTargetsList) }
    }


    fun onBackSpaceClick() {
        recordMacroCommand(InputCommands.getDelete())
        launch { terminal.pressDelete(state.selectedTargetsList) }
    }


    fun onSendTextClick(value: String) {
        if (Escaping.hasUntypeableCharacters(value)) {
            log("Warning: input text cannot type non-ASCII characters, they may be dropped or garbled on the device")
        }
        recordMacroCommand(textCommand(value))
        launch { terminal.sendText(state.selectedTargetsList, value) }
    }

    fun onSendInputClick(value: Int) {
        recordMacroCommand(InputCommands.sendInputCommand(value))
        launch { terminal.sendInput(state.selectedTargetsList, value) }
    }

    /** [screen] is the resolution [x] and [y] refer to; without it the recording device's size is used. */
    fun onTapClick(x: Int, y: Int, screen: ScreenSize? = null) {
        val size = screen ?: macroRecorder.screen
        if (size == null) recordMacroCommand(InputCommands.getTap(x, y))
        else recordMacroStep(MacroStep.Tap(MacroStep.fraction(x, size.width), MacroStep.fraction(y, size.height)))
        launch { terminal.sendTap(state.selectedTargetsList, x, y) }
    }

    fun onSwipeClick(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int, screen: ScreenSize? = null) {
        val size = screen ?: macroRecorder.screen
        if (size == null) {
            recordMacroCommand(InputCommands.getSwipe(x1, y1, x2, y2, durationMs))
        } else {
            fun fx(px: Int) = MacroStep.fraction(px, size.width)
            fun fy(px: Int) = MacroStep.fraction(px, size.height)
            recordMacroStep(MacroStep.Swipe(fx(x1), fy(y1), fx(x2), fy(y2), durationMs))
        }
        launch { terminal.sendSwipe(state.selectedTargetsList, x1, y1, x2, y2, durationMs) }
    }

    fun onNumberClick(i: Int) {
        recordMacroCommand(InputCommands.sendInputCommand(i + 7))
        launch { terminal.sendInputNum(state.selectedTargetsList, i) }
    }

    fun onLetterClick(letter: String) {
        val key = KeysConverter.convertLetterToKeyCode(letter)
        recordMacroCommand(InputCommands.sendInputCommand(key))
        launch { terminal.sendInput(state.selectedTargetsList, key) }
    }

    fun onForwardUserInputToggle(value: Boolean) {
        setState { copy(isUserForwardInputEnabled = value) }
    }

    fun onChangeAlwaysShowLog(alwaysShowLogsEnabled: Boolean) {
        setState { copy(isLogsAlwaysShown = alwaysShowLogsEnabled) }
    }

    /** Ctrl+K, or Cmd+K on a Mac, opens the command palette from anywhere. */
    fun onPreviewKeyEvent(event: KeyEvent): Boolean {
        if (event.type == KeyEventType.KeyDown && (event.isCtrlPressed || event.isMetaPressed)) {
            val next = when (event.key) {
                Key.Equals, Key.Plus, Key.NumPadAdd -> state.uiScale + UI_SCALE_STEP
                Key.Minus, Key.NumPadSubtract -> state.uiScale - UI_SCALE_STEP
                Key.Zero, Key.NumPad0 -> 1f
                else -> null
            }
            if (next != null) {
                val scale = next.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
                uiScalePref = scale
                setState { copy(uiScale = scale) }
                return true
            }
        }
        if (event.type != KeyEventType.KeyDown || event.key != Key.K || !(event.isCtrlPressed || event.isMetaPressed)) return false
        togglePalette()
        return true
    }

    fun onKeyEvent(event: KeyEvent): Boolean {
        if (!state.isUserForwardInputEnabled || event.type != KeyEventType.KeyDown) {
            return false
        }
        val key: Int = KeysConverter.covertEventKeyToKeyCode(event)
        if (key != -1) {
            recordMacroCommand(InputCommands.sendInputCommand(key))
            launch { terminal.sendInput(state.selectedTargetsList, key) }
            return true
        }
        val char = KeysConverter.convertEventKeyToChar(event)
        if (char.isNotEmpty()) {
            recordMacroCommand(textCommand(char))
            launch { terminal.sendText(state.selectedTargetsList, char) }
            return true
        }

        log("Ket not handled by a system: ${event.key}")

        return false
    }
}

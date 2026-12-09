package ui.sections.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.ArrowDown
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.ArrowRight
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.Backspace
import compose.icons.tablericons.Clipboard
import compose.icons.tablericons.Copy
import compose.icons.tablericons.Download
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Microphone
import compose.icons.tablericons.Power
import compose.icons.tablericons.Send
import compose.icons.tablericons.Typography
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import model.ios.IosKeys
import model.ios.IosTool
import model.ios.UiNode
import org.koin.compose.koinInject
import store.AppStore
import store.Status
import terminal.ios.AxeCommands
import ui.sections.input.InputPhone
import ui.sections.input.InputTouch
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@Composable
fun IosInputPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    LaunchedEffect(Unit) {
        if (model.state.ios.tools.getValue(IosTool.AXE).status == Status.UNKNOWN) model.checkIosTools()
    }
    var inspecting by remember { mutableStateOf(false) }
    var highlight by remember { mutableStateOf<UiNode?>(null) }
    if (inspecting) IosUiInspectorDialog(highlight, { highlight = it }, { inspecting = false; highlight = null })
    Row(modifier = modifier.padding(top = 8.dp)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
        ) {
            val targets = model.resolveIosTargets()
            if (model.state.ios.tools.getValue(IosTool.AXE).status == Status.FAIL && (targets.isEmpty() || targets.any { it.isSimulator })) AxeMissingCard()
            IosWdaInputCard(onInspect = { inspecting = true })
            IosMirrorCard(highlight)
            IosTypeCard(model)
            IosClipboardCard(model)
            InputTouch()
        }
        Spacer(Modifier.width(12.dp))
        InputPhone(Modifier.width(250.dp))
    }
}

@Composable
private fun AxeMissingCard() {
    SectionCard(
        title = "AXe is not installed",
        icon = TablerIcons.AlertTriangle,
        description = "Simulator touch and keyboard input is sent by AXe. Install it with: ${IosTool.AXE.installHint}",
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun IosTypeCard(model: AppStore) {
    var text by remember { mutableStateOf(TextFieldValue("")) }
    SectionCard(
        title = "Type on the device",
        icon = TablerIcons.Keyboard,
        description = "Tap a text field first so it has focus, then send text or a key. " +
            "To type with your computer keyboard instead, turn on Input in the top bar. Real devices need WebDriverAgent.",
        modifier = Modifier.fillMaxWidth(),
    ) {
        SubHeader("Text", TablerIcons.Typography, Modifier.padding(top = 12.dp, bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextFieldX(
                modifier = Modifier.weight(1f),
                singleLine = true,
                value = text,
                label = "Text to type",
                onValueChange = { text = it },
            )
            ActionButton("Send", TablerIcons.Send, { model.onIosSendText(text.text) }, primary = true, enabled = text.text.isNotEmpty())
            ActionButton("Delete", TablerIcons.Backspace, { model.onIosKey(IosKeys.BACKSPACE) })
        }
        SubHeader("Hardware buttons", TablerIcons.Power, Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Home", null, { model.onIosButton(AxeCommands.Button.HOME) })
            ActionButton("Lock", TablerIcons.Lock, { model.onIosButton(AxeCommands.Button.LOCK) })
            ActionButton("Side", TablerIcons.Power, { model.onIosButton(AxeCommands.Button.SIDE) })
            ActionButton("Siri", TablerIcons.Microphone, { model.onIosButton(AxeCommands.Button.SIRI) })
        }
        SubHeader("Keys", TablerIcons.Keyboard, Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("Enter", null, { model.onIosKey(IosKeys.ENTER) })
            ActionButton("Tab", null, { model.onIosKey(IosKeys.TAB) })
            ActionButton("", TablerIcons.ArrowUp, { model.onIosKey(IosKeys.UP) })
            ActionButton("", TablerIcons.ArrowDown, { model.onIosKey(IosKeys.DOWN) })
            ActionButton("", TablerIcons.ArrowLeft, { model.onIosKey(IosKeys.LEFT) })
            ActionButton("", TablerIcons.ArrowRight, { model.onIosKey(IosKeys.RIGHT) })
        }
    }
}

@Composable
private fun IosClipboardCard(model: AppStore) {
    var text by remember { mutableStateOf(TextFieldValue("")) }
    val pasted = model.state.ios.deviceClipboard
    SectionCard(
        title = "Clipboard",
        icon = TablerIcons.Clipboard,
        description = "Copy text to the pasteboard of the selected target, or read it back. Works on simulators and real devices.",
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextFieldX(
                modifier = Modifier.weight(1f),
                singleLine = true,
                value = text,
                label = "Text to copy to the device",
                onValueChange = { text = it },
            )
            ActionButton("Copy", TablerIcons.Copy, { model.iosCopyToDevice(text.text) }, primary = true, enabled = text.text.isNotEmpty())
            ActionButton("Paste", TablerIcons.Download, { model.iosPasteFromDevice() })
        }
        if (pasted.isNotEmpty()) {
            HelpText("From the device (also copied to this computer): $pasted", Modifier.fillMaxWidth().padding(top = 6.dp))
        }
    }
}

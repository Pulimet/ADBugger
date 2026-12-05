package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.Send
import compose.icons.tablericons.X
import org.koin.compose.koinInject
import store.AppStore
import terminal.commands.TelephonyCommands
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@Composable
fun TelephonyTab(model: AppStore = koinInject()) {
    var number by remember { mutableStateOf(TextFieldValue("")) }
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var body by remember { mutableStateOf(TextFieldValue("")) }
    var confirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    val normalized = TelephonyCommands.normalizeNumber(number.text)
    val hasDevice = model.state.selectedTargetsList.isNotEmpty()
    val invalid = "Enter a valid phone number"

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(
            title = "Calls, SMS and contacts",
            icon = TablerIcons.Send,
            description = "Drive the phone app on the selected devices. Compose screens open on the device.",
        ) {
            TextFieldX(value = number, onValueChange = { number = it }, label = "Phone number")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                ActionButton("Call", TablerIcons.Send, { model.telephony(normalized?.let(TelephonyCommands::call), invalid) }, enabled = hasDevice && normalized != null, primary = true)
                ActionButton("End call", TablerIcons.X, { model.telephony(TelephonyCommands.END_CALL, "") }, enabled = hasDevice)
            }
            SubHeader("Add contact", modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextFieldX(value = name, onValueChange = { name = it }, label = "Name", modifier = Modifier.weight(1f))
                ActionButton("Add", TablerIcons.Send, { model.telephony(normalized?.let { TelephonyCommands.addContact(name.text.trim(), it) }, invalid) }, enabled = hasDevice && normalized != null && name.text.isNotBlank())
            }
            SubHeader("Send SMS", modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextFieldX(value = body, onValueChange = { body = it }, label = "Message", modifier = Modifier.weight(1f))
                ActionButton("Compose", TablerIcons.Send, { model.telephony(normalized?.let { TelephonyCommands.composeSms(it, body.text) }, invalid) }, enabled = hasDevice && normalized != null && body.text.isNotBlank())
            }
            HelpText("Calls need the phone permission. SMS opens the default messaging app with the draft, tap send on the device.")
        }
        SectionCard(
            title = "Clear data",
            icon = TablerIcons.Eraser,
            description = "Wipes the provider databases for the selected devices.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Clear messages", TablerIcons.Eraser, { confirm = "Clear all messages?" to TelephonyCommands.clearMessages() }, enabled = hasDevice, danger = true)
                ActionButton("Clear contacts", TablerIcons.Eraser, { confirm = "Clear all contacts?" to TelephonyCommands.clearContacts() }, enabled = hasDevice, danger = true)
            }
            HelpText("This cannot be undone. It may need a reboot on some Android builds.")
        }
    }

    confirm?.let { (title, command) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text("Runs `$command` on every selected device.") },
            confirmButton = { TextButton({ model.runShellShowing(command); confirm = null }) { Text("Confirm") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
        )
    }
}

package ui.sections.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import compose.icons.tablericons.Backspace
import compose.icons.tablericons.Hash
import compose.icons.tablericons.Keyboard
import compose.icons.tablericons.Send
import compose.icons.tablericons.Typography
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.keycodes_int
import net.alexandroid.adbugger.adbugger.generated.resources.keycodes_string
import org.jetbrains.compose.resources.stringArrayResource
import org.koin.compose.koinInject
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldAuto
import ui.widgets.TextFieldX

@Composable
fun InputCustom(model: AppStore = koinInject()) {
    var text by remember { mutableStateOf(TextFieldValue("")) }
    var keyCode by remember { mutableStateOf(TextFieldValue("")) }
    val keyCodeValue = keyCode.text.trim().toIntOrNull()

    SectionCard(
        title = "Type on the device",
        icon = TablerIcons.Keyboard,
        description = "Tap a text field on the device first so it has focus, then send text or a key.",
        modifier = Modifier.fillMaxWidth()
    ) {
        SubHeader("Text", TablerIcons.Typography, Modifier.padding(top = 12.dp, bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextFieldX(
                modifier = Modifier.weight(1f),
                singleLine = true,
                value = text,
                label = "Text to type",
                onValueChange = { text = it }
            )
            ActionButton(
                text = "Send",
                icon = TablerIcons.Send,
                primary = true,
                enabled = text.text.isNotEmpty(),
                onClick = { model.onSendTextClick(text.text) }
            )
            ActionButton(
                text = "Backspace",
                icon = TablerIcons.Backspace,
                onClick = {
                    model.onBackSpaceClick()
                    if (text.text.isNotEmpty()) text = TextFieldValue(text.text.dropLast(1))
                }
            )
        }
        HelpText("Typed as if from a keyboard. Backspace deletes one character on the device.", Modifier.padding(top = 4.dp))

        SubHeader("Key code", TablerIcons.Hash, Modifier.padding(top = 14.dp, bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                TextFieldAuto(
                    modifier = Modifier,
                    value = keyCode,
                    label = "Key code number or name",
                    width = maxWidth,
                    onValueChange = { keyCode = it },
                    suggestionsList = stringArrayResource(Res.array.keycodes_int),
                    suggestionsDescriptionList = stringArrayResource(Res.array.keycodes_string),
                    onSuggestionSelected = { keyCode = it }
                )
            }
            Spacer(Modifier.width(8.dp))
            ActionButton(
                text = "Send key",
                icon = TablerIcons.Send,
                primary = true,
                enabled = keyCodeValue != null,
                onClick = { keyCodeValue?.let(model::onSendInputClick) }
            )
        }
        HelpText(
            "Sends an Android KEYCODE, for example 3 Home, 4 Back, 66 Enter, 24 Volume up. Start typing to search the list.",
            Modifier.padding(top = 4.dp)
        )
    }
}

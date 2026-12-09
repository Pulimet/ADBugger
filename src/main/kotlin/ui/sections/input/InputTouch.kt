package ui.sections.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import model.Platform
import compose.icons.tablericons.ArrowsRight
import compose.icons.tablericons.Click
import compose.icons.tablericons.HandFinger
import compose.icons.tablericons.HandTwoFingers
import org.koin.compose.koinInject
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@Composable
fun InputTouch(model: AppStore = koinInject()) {
    var tapX by remember { mutableStateOf(TextFieldValue("")) }
    var tapY by remember { mutableStateOf(TextFieldValue("")) }
    var fromX by remember { mutableStateOf(TextFieldValue("")) }
    var fromY by remember { mutableStateOf(TextFieldValue("")) }
    var toX by remember { mutableStateOf(TextFieldValue("")) }
    var toY by remember { mutableStateOf(TextFieldValue("")) }
    var duration by remember { mutableStateOf(TextFieldValue("300")) }

    val isIos = model.state.platform == Platform.IOS

    fun TextFieldValue.int() = text.trim().toIntOrNull()?.takeIf { it >= 0 }

    SectionCard(
        title = "Tap and swipe by coordinates",
        icon = TablerIcons.HandFinger,
        description = if (isIos) {
            "Coordinates are screen points, not pixels. 0,0 is the top-left corner, X grows to the right and Y grows down. " +
                "To find a point, use the touch pad on the right. Simulators only."
        } else {
            "Coordinates are screen pixels. 0,0 is the top-left corner, X grows to the right and Y grows down. " +
                "To find a point, turn on Developer options > Pointer location on the device, or use the touch pad on the right."
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        SubHeader("Tap (click)", TablerIcons.Click, Modifier.padding(top = 12.dp, bottom = 2.dp))
        HelpText("A single short touch at one point, like a finger click on a button.", Modifier.padding(bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(tapX, "X", Modifier.weight(1f)) { tapX = it }
            NumberField(tapY, "Y", Modifier.weight(1f)) { tapY = it }
            val x = tapX.int()
            val y = tapY.int()
            ActionButton(
                text = "Tap",
                icon = TablerIcons.Click,
                primary = true,
                enabled = x != null && y != null,
                onClick = { model.onTapClick(x!!, y!!) },
                modifier = Modifier.width(110.dp)
            )
        }

        SubHeader("Swipe (drag)", TablerIcons.HandTwoFingers, Modifier.padding(top = 16.dp, bottom = 2.dp))
        HelpText(
            "Press at the start point, move to the end point and release. Use about 300 ms to scroll, " +
                "100 ms for a fast fling and 1000 ms or more for a slow drag. Same start and end with a long duration is a long press.",
            Modifier.padding(bottom = 6.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                HelpText("From")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(fromX, "X", Modifier.weight(1f)) { fromX = it }
                    NumberField(fromY, "Y", Modifier.weight(1f)) { fromY = it }
                }
            }
            Column(Modifier.weight(1f)) {
                HelpText("To")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(toX, "X", Modifier.weight(1f)) { toX = it }
                    NumberField(toY, "Y", Modifier.weight(1f)) { toY = it }
                }
            }
            Column(Modifier.width(110.dp)) {
                HelpText(" ")
                NumberField(duration, "Duration ms", Modifier.fillMaxWidth()) { duration = it }
            }
        }
        Spacer(Modifier.padding(top = 8.dp))
        val x1 = fromX.int()
        val y1 = fromY.int()
        val x2 = toX.int()
        val y2 = toY.int()
        val ms = duration.int()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            ActionButton(
                text = "Swipe",
                icon = TablerIcons.ArrowsRight,
                primary = true,
                enabled = x1 != null && y1 != null && x2 != null && y2 != null && ms != null,
                onClick = { model.onSwipeClick(x1!!, y1!!, x2!!, y2!!, ms!!) },
                modifier = Modifier.width(110.dp)
            )
        }
    }
}

@Composable
private fun NumberField(value: TextFieldValue, label: String, modifier: Modifier, onChange: (TextFieldValue) -> Unit) {
    TextFieldX(
        modifier = modifier,
        singleLine = true,
        value = value,
        label = label,
        keyboardType = KeyboardType.Number,
        onValueChange = onChange
    )
}

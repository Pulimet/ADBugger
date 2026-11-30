package ui.sections.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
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
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.input_btn_swipe
import net.alexandroid.adbugger.adbugger.generated.resources.input_btn_tap
import net.alexandroid.adbugger.adbugger.generated.resources.input_label_duration
import net.alexandroid.adbugger.adbugger.generated.resources.input_label_swipe
import net.alexandroid.adbugger.adbugger.generated.resources.input_label_tap
import net.alexandroid.adbugger.adbugger.generated.resources.input_label_x
import net.alexandroid.adbugger.adbugger.generated.resources.input_label_x2
import net.alexandroid.adbugger.adbugger.generated.resources.input_label_y
import net.alexandroid.adbugger.adbugger.generated.resources.input_label_y2
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.widgets.CardX
import ui.widgets.TextFieldX
import ui.widgets.buttons.BtnIcon

@Composable
fun InputTouch(model: AppStore = koinInject()) {
    var x by remember { mutableStateOf(TextFieldValue("")) }
    var y by remember { mutableStateOf(TextFieldValue("")) }
    var x2 by remember { mutableStateOf(TextFieldValue("")) }
    var y2 by remember { mutableStateOf(TextFieldValue("")) }
    var duration by remember { mutableStateOf(TextFieldValue("300")) }

    val xv = x.text.toIntOrNull()
    val yv = y.text.toIntOrNull()
    val x2v = x2.text.toIntOrNull()
    val y2v = y2.text.toIntOrNull()
    val durationV = duration.text.toIntOrNull()

    @Composable
    fun Field(
        value: TextFieldValue,
        label: String,
        onChange: (TextFieldValue) -> Unit,
        modifier: Modifier = Modifier
    ) = TextFieldX(
        modifier = modifier.padding(6.dp),
        singleLine = true,
        value = value,
        label = label,
        keyboardType = KeyboardType.Number,
        onValueChange = onChange
    )

    CardX {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Field(x, stringResource(Res.string.input_label_x), { x = it }, Modifier.weight(1f))
                Field(y, stringResource(Res.string.input_label_y), { y = it }, Modifier.weight(1f))
                BtnIcon(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                    enabled = xv != null && yv != null,
                    onClick = { model.onTapClick(xv!!, yv!!) },
                    description = stringResource(Res.string.input_btn_tap)
                )
            }
            Row(
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Field(x2, stringResource(Res.string.input_label_x2), { x2 = it }, Modifier.weight(1f))
                Field(y2, stringResource(Res.string.input_label_y2), { y2 = it }, Modifier.weight(1f))
                Field(duration, stringResource(Res.string.input_label_duration), { duration = it }, Modifier.weight(1f))
                BtnIcon(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                    enabled = xv != null && yv != null && x2v != null && y2v != null && durationV != null,
                    onClick = { model.onSwipeClick(xv!!, yv!!, x2v!!, y2v!!, durationV!!) },
                    description = stringResource(Res.string.input_btn_swipe)
                )
            }
        }
    }
}

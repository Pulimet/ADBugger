package ui.sections.emulator.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.Dropdown
import ui.widgets.LoadingSpinner
import ui.widgets.TextFieldX
import ui.widgets.buttons.BtnWithText

@Composable
fun EmulatorsCreateTab(model: AppStore = koinInject()) {
    val images = model.state.systemImages
    val devices = listOf("") + model.state.avdDevices
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var image by remember(images) { mutableStateOf(images.firstOrNull().orEmpty()) }
    var device by remember(devices) { mutableStateOf("") }

    LaunchedEffect(Unit) { model.loadAvdOptions() }

    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text(
            "Creates a virtual device with avdmanager from an installed system image.",
            color = MyColors.textSecondary
        )
        if (images.isEmpty()) {
            Text(
                "No installed system images found in the SDK. Install one with sdkmanager first.",
                color = MyColors.textMuted,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
            TextFieldX(
                modifier = Modifier.weight(1f),
                value = name,
                label = "Name (letters, digits, . _ -)",
                onValueChange = { name = it },
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
            key(images) {
                Dropdown(
                    options = images,
                    title = "System image",
                    minWidth = 360.dp,
                    onOptionSelected = { image = it },
                )
            }
            key(devices) {
                Dropdown(
                    options = devices,
                    optionsDetails = devices.map { if (it.isEmpty()) "Default profile" else it },
                    title = "Device profile",
                    minWidth = 200.dp,
                    onOptionSelected = { device = it },
                )
            }
            BtnWithText(
                icon = Icons.Rounded.Add,
                description = "Create",
                width = 70.dp,
                enabled = name.text.isNotBlank() && image.isNotEmpty() && !model.state.isAvdBusy,
                onClick = { model.onCreateEmulator(name.text.trim(), image, device) },
            )
        }
        if (model.state.isAvdBusy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LoadingSpinner(Modifier.padding(8.dp))
                Text("Creating...", color = MyColors.textSecondary)
            }
        }
    }
}

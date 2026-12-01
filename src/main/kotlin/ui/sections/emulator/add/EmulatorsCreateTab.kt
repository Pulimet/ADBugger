package ui.sections.emulator.add

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Copy
import compose.icons.tablericons.Download
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Refresh
import org.koin.compose.koinInject
import store.AppStore
import terminal.commands.EmulatorCommands
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.Dropdown
import ui.widgets.HelpText
import ui.widgets.LoadingSpinner
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.StepRow
import ui.widgets.TextFieldX
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

@Composable
fun EmulatorsCreateTab(model: AppStore = koinInject()) {
    val images = model.state.systemImages
    val devices = listOf("") + model.state.avdDevices
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var image by remember(images) { mutableStateOf(images.firstOrNull().orEmpty()) }
    var device by remember(devices) { mutableStateOf("") }
    var api by remember { mutableStateOf(TextFieldValue("35")) }
    var tag by remember { mutableStateOf(TextFieldValue("google_apis")) }
    var abi by remember { mutableStateOf(TextFieldValue("x86_64")) }
    val imageToInstall = EmulatorCommands.systemImageId(api.text.trim(), tag.text.trim(), abi.text.trim())
    val installCommand = imageToInstall?.let { "sdkmanager --install \"$it\"" }.orEmpty()
    val nameText = name.text.trim()
    val isNameValid = nameText.isEmpty() || EmulatorCommands.isValidAvdName(nameText)

    LaunchedEffect(Unit) { model.loadAvdOptions() }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())
    ) {
        SectionCard(
            title = "Create a virtual device",
            icon = TablerIcons.Plus,
            description = "Creates a new Android Virtual Device (AVD) with avdmanager. " +
                    "It then appears in the Run Emulator tab.",
            trailing = {
                RowIconButton(TablerIcons.Refresh, "Reload images and profiles", onClick = { model.loadAvdOptions() })
            }
        ) {
            Column(Modifier.padding(top = 10.dp)) {
                StepRow(1, "Name the device. Use letters, digits, dot, underscore or dash, no spaces.")
                StepRow(2, "Pick a system image. It sets the Android version, Google services and CPU type.")
                StepRow(3, "Pick a hardware profile for screen size and density, or keep the default.")
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Column {
                    TextFieldX(
                        modifier = Modifier.fillMaxWidth(),
                        value = name,
                        label = "Name, for example Pixel_8_API_35",
                        isError = !isNameValid,
                        onValueChange = { name = it },
                    )
                    if (!isNameValid) {
                        HelpText("Only letters, digits, dot, underscore and dash are allowed.", Modifier.padding(start = 4.dp, top = 2.dp), MyColors.fail)
                    }
                }
                if (images.isEmpty()) {
                    HelpText("No installed system images found. Install one first (see below), then press reload.", color = MyColors.warn)
                } else {
                    key(images) {
                        Dropdown(
                            options = images,
                            optionsDetails = images.map(::describeSystemImage),
                            title = "System image",
                            showDetailsInSelection = true,
                            minWidth = 300.dp,
                            modifier = Modifier.fillMaxWidth(),
                            contentModifier = Modifier.fillMaxWidth(),
                            onOptionSelected = { image = it },
                        )
                    }
                }
                key(devices) {
                    Dropdown(
                        options = devices,
                        optionsDetails = devices.map { if (it.isEmpty()) "Default profile (generic phone)" else it },
                        title = "Hardware profile",
                        minWidth = 300.dp,
                        modifier = Modifier.fillMaxWidth(),
                        contentModifier = Modifier.fillMaxWidth(),
                        onOptionSelected = { device = it },
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActionButton(
                        text = "Create device",
                        icon = TablerIcons.Plus,
                        primary = true,
                        enabled = nameText.isNotEmpty() && isNameValid && image.isNotEmpty() && !model.state.isAvdBusy,
                        onClick = { model.onCreateEmulator(nameText, image, device) },
                    )
                    if (model.state.isAvdBusy) {
                        LoadingSpinner(Modifier.padding(start = 12.dp).size(24.dp))
                        Text("Creating...", color = MyColors.textSecondary, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }

        SectionCard(
            title = "Need another Android version?",
            icon = TablerIcons.Download,
            description = "Enter an API level, image type and CPU architecture to install an SDK system image. " +
                    "Accept any required SDK licenses in Android Studio or with sdkmanager --licenses first.",
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                TextFieldX(api, { api = it }, Modifier.weight(1f), label = "API level")
                TextFieldX(tag, { tag = it }, Modifier.weight(1f), label = "Image type")
                TextFieldX(abi, { abi = it }, Modifier.weight(1f), label = "CPU architecture")
            }
            if (imageToInstall == null) {
                HelpText(
                    "Use a numeric API level and letters, digits, dot, underscore or dash for image type and CPU architecture.",
                    Modifier.padding(top = 4.dp),
                    MyColors.fail
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(Dimensions.controlCornerRadius))
                    .background(MyColors.bgDeep)
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Text(
                    if (installCommand.isEmpty()) "Enter valid values to build the command" else "$ $installCommand",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = MyColors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (installCommand.isNotEmpty()) {
                    RowIconButton(TablerIcons.Copy, "Copy command", onClick = {
                        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(installCommand), null)
                    })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                ActionButton(
                    text = "Install system image",
                    icon = TablerIcons.Download,
                    enabled = imageToInstall != null && !model.state.isSystemImageInstalling,
                    onClick = { model.onInstallSystemImage(api.text.trim(), tag.text.trim(), abi.text.trim()) },
                )
                if (model.state.isSystemImageInstalling) {
                    LoadingSpinner(Modifier.padding(start = 12.dp).size(24.dp))
                }
            }
            if (model.state.systemImageInstallStatus.isNotEmpty()) {
                HelpText(model.state.systemImageInstallStatus, Modifier.padding(top = 6.dp))
            }
        }
    }
}

// "system-images;android-35;google_apis;x86_64" -> "API 35 · Google APIs · x86_64"
internal fun describeSystemImage(id: String): String {
    val parts = id.split(";")
    if (parts.size < 4) return id
    val api = parts[1].removePrefix("android-")
    val tag = when (parts[2]) {
        "default" -> "AOSP"
        "google_apis" -> "Google APIs"
        "google_apis_playstore" -> "Google Play"
        else -> parts[2].split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
    }
    return "API $api · $tag · ${parts[3]}"
}

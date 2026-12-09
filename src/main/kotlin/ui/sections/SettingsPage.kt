package ui.sections

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Folder
import compose.icons.tablericons.Moon
import compose.icons.tablericons.Palette
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Sun
import compose.icons.tablericons.Terminal2
import compose.icons.tablericons.Variable
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.settings_desc_check
import net.alexandroid.adbugger.adbugger.generated.resources.settings_desc_refresh
import net.alexandroid.adbugger.adbugger.generated.resources.settings_env_vars
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import pref.preference
import store.AppStore
import store.Status
import terminal.DefaultPath
import compose.icons.tablericons.BrandApple
import model.Platform
import model.ios.IosTool
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.hover
import ui.theme.rememberHoverState
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.HelpText
import ui.widgets.Pill
import ui.widgets.RowIconButton
import ui.widgets.SectionCard
import ui.widgets.SegmentedControl
import ui.widgets.TextFieldX
import ui.widgets.tabs.Tabs
import ui.widgets.buttons.StatusIcon
import ui.widgets.list.SearchBox
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File

@Composable
fun SettingsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Tabs(
                listOf("General", "Environment", "Shortcuts"),
                saveSelectedTabKey = "settingsTab"
            ) {
                when (it) {
                    0 -> SettingsTab {
                        if (model.state.platform == Platform.IOS) {
                            IosToolsCard(model)
                            ui.sections.ios.IosWdaSettingsCard(model)
                        } else SdkPathsCard(model)
                        AppearanceCard()
                    }
                    1 -> SettingsTab { EnvironmentCard(model) }
                    2 -> ShortcutsPage(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(content: @Composable () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp, bottom = 8.dp).verticalScroll(rememberScrollState())
    ) {
        content()
    }
}

@Composable
private fun SdkPathsCard(model: AppStore) {
    var adbPath: String by preference("adbPath", DefaultPath.getPlatformToolsDefaultPath())
    var emulatorPath: String by preference("emulatorPath", DefaultPath.getEmulatorDefaultPath())
    var scrcpyPath: String by preference("scrcpyPath", "")

    SectionCard(
        title = "Android SDK",
        icon = TablerIcons.Folder,
        description = "Folders that contain the adb, emulator and optional scrcpy binaries. Check verifies that ADBugger can run them.",
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 14.dp)) {
            PathRow(
                icon = TablerIcons.Terminal2,
                label = "Platform tools",
                hint = "Folder with adb",
                value = adbPath,
                defaultValue = DefaultPath.getPlatformToolsDefaultPath(),
                status = model.state.isAdbAccessOk,
                onChange = { adbPath = it },
                onCheck = model::checkPlatformTools,
            )
            PathRow(
                icon = TablerIcons.DeviceMobile,
                label = "Emulator",
                hint = "Folder with emulator",
                value = emulatorPath,
                defaultValue = DefaultPath.getEmulatorDefaultPath(),
                status = model.state.isEmulatorAccessOk,
                onChange = { emulatorPath = it },
                onCheck = model::checkEmulators,
            )
            PathRow(
                icon = TablerIcons.DeviceDesktop,
                label = "scrcpy",
                hint = "Folder with scrcpy, empty uses the PATH",
                value = scrcpyPath,
                defaultValue = "",
                status = model.state.isScrcpyAccessOk,
                onChange = { scrcpyPath = it },
                onCheck = model::checkScrcpy,
                detail = model.state.scrcpyResolvedPath.takeIf { scrcpyPath.isEmpty() }
                    ?.let { "Using $it" }.orEmpty(),
            )
        }
    }
}

@Composable
private fun IosToolsCard(model: AppStore) {
    LaunchedEffect(Unit) {
        if (model.state.ios.tools.values.all { it.status == Status.UNKNOWN }) model.checkIosTools()
    }
    SectionCard(
        title = "iOS tools",
        icon = TablerIcons.BrandApple,
        description = "Xcode tools are required. The others are optional and install with the commands shown.",
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 14.dp)) {
            IosTool.entries.forEach { tool ->
                val item = model.state.ios.tools.getValue(tool)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.width(160.dp)) {
                        Text(tool.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MyColors.textPrimary)
                        HelpText(tool.purpose)
                    }
                    Column(Modifier.weight(1f)) {
                        when (item.status) {
                            Status.OK -> HelpText(listOf(item.version, item.path).filter { it.isNotEmpty() }.joinToString("  "))
                            Status.FAIL -> {
                                HelpText(tool.installHint)
                                if (tool.note.isNotEmpty()) HelpText(tool.note)
                            }
                            Status.UNKNOWN -> {}
                        }
                    }
                    Box(Modifier.width(78.dp)) {
                        when (item.status) {
                            Status.OK -> Pill("Found", MyColors.ok)
                            Status.FAIL -> Pill("Not found", MyColors.fail)
                            Status.UNKNOWN -> Pill("Not checked", MyColors.textMuted)
                        }
                    }
                }
            }
            ActionButton(stringResource(Res.string.settings_desc_check), TablerIcons.Check, model::checkIosTools)
        }
    }
}

@Composable
private fun PathRow(
    icon: ImageVector,
    label: String,
    hint: String,
    value: String,
    defaultValue: String,
    status: Status,
    onChange: (String) -> Unit,
    onCheck: () -> Unit,
    detail: String = "",
) {
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = MyColors.textSecondary, modifier = Modifier.size(18.dp))
        Column(Modifier.width(130.dp)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MyColors.textPrimary)
            HelpText(hint)
        }
        Column(Modifier.weight(1f)) {
            TextFieldX(
                value = field,
                onValueChange = {
                    field = it
                    onChange(it.text)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (detail.isNotEmpty() && status == Status.OK) HelpText(detail)
        }
        if (field.text != defaultValue) {
            RowIconButton(TablerIcons.Refresh, "Reset to default", {
                field = TextFieldValue(defaultValue)
                onChange(defaultValue)
            })
        }
        StatusIcon(status = status, onClick = onCheck, description = stringResource(Res.string.settings_desc_check))
        Box(Modifier.width(78.dp)) {
            when (status) {
                Status.OK -> Pill("Found", MyColors.ok)
                Status.FAIL -> Pill("Not found", MyColors.fail)
                Status.UNKNOWN -> Pill("Not checked", MyColors.textMuted)
            }
        }
        ActionButton(stringResource(Res.string.settings_desc_check), TablerIcons.Check, onCheck)
    }
}

@Composable
private fun AppearanceCard() {
    SectionCard(
        title = "Appearance",
        icon = TablerIcons.Palette,
        description = "Choose the color theme for the whole app.",
        modifier = Modifier.fillMaxWidth(),
        trailing = {
            SegmentedControl(
                options = listOf(TablerIcons.Moon to "Dark", TablerIcons.Sun to "Light"),
                selectedIndex = if (MyColors.isLight) 1 else 0,
                onSelect = { MyColors.isLight = it == 1 },
            )
        }
    )
}

@Composable
private fun EnvironmentCard(model: AppStore) {
    val variables = model.state.environmentVariables
    var query by remember { mutableStateOf("") }
    val filtered = remember(variables, query) {
        variables.entries
            .sortedBy { it.key }
            .filter { query.isEmpty() || it.key.contains(query, true) || it.value.contains(query, true) }
    }

    LaunchedEffect(Unit) {
        if (variables.isEmpty()) model.onGetEnvironmentVariables()
    }

    SectionCard(
        title = stringResource(Res.string.settings_env_vars),
        icon = TablerIcons.Variable,
        description = "What ADBugger sees when it runs commands. Click a row to copy it as KEY=value.",
        badge = if (variables.isEmpty()) "" else "${variables.size}",
        modifier = Modifier.fillMaxWidth(),
        trailing = {
            SearchBox(query, { query = it }, Modifier.width(200.dp), placeholder = "Filter")
            Spacer(Modifier.width(8.dp))
            ActionButton(stringResource(Res.string.settings_desc_refresh), TablerIcons.Refresh, model::onGetEnvironmentVariables)
        }
    ) {
        Column(Modifier.padding(top = 12.dp)) {
            when {
                variables.isEmpty() -> HelpText("Loading environment variables...")
                filtered.isEmpty() -> HelpText("No variables match \"$query\".")
                else -> filtered.forEachIndexed { index, (key, value) ->
                    if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(MyColors.border))
                    EnvRow(key, value)
                }
            }
        }
    }
}

@Composable
private fun EnvRow(key: String, value: String) {
    val hover = rememberHoverState()
    val bg by animateColorAsState(if (hover.isHovered) MyColors.bgHover else MyColors.bgHover.copy(alpha = 0f), Motion.fast())
    val entries = if (key.endsWith("PATH") && value.contains(File.pathSeparator)) {
        value.split(File.pathSeparator).filter { it.isNotBlank() }
    } else {
        listOf(value)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .hover(hover)
            .clickable { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection("$key=$value"), null) }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            key,
            color = MyColors.accent2,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(220.dp).padding(end = 12.dp)
        )
        Column(Modifier.weight(1f)) {
            entries.forEach {
                Text(it, color = MyColors.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

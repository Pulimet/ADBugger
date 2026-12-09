package ui.navigation.topbar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import model.UpdateInfo
import androidx.compose.ui.Modifier
import compose.icons.LineaIcons
import compose.icons.Octicons
import compose.icons.TablerIcons
import compose.icons.WeatherIcons
import compose.icons.lineaicons.Basic
import compose.icons.lineaicons.basic.Photo
import compose.icons.octicons.ArrowSwitch24
import compose.icons.tablericons.ArrowBack
import compose.icons.tablericons.Download
import compose.icons.tablericons.LayersSubtract
import compose.icons.tablericons.LetterA
import compose.icons.tablericons.Notes
import compose.icons.tablericons.Video
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Power
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.Users
import net.alexandroid.adbugger.adbugger.generated.resources.record
import net.alexandroid.adbugger.adbugger.generated.resources.stop_recording
import compose.icons.weathericons.DaySunny
import compose.icons.weathericons.NightClear
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.back
import net.alexandroid.adbugger.adbugger.generated.resources.day_mode
import net.alexandroid.adbugger.adbugger.generated.resources.enter
import net.alexandroid.adbugger.adbugger.generated.resources.home
import net.alexandroid.adbugger.adbugger.generated.resources.input
import net.alexandroid.adbugger.adbugger.generated.resources.logs
import net.alexandroid.adbugger.adbugger.generated.resources.night_mode
import net.alexandroid.adbugger.adbugger.generated.resources.lock
import net.alexandroid.adbugger.adbugger.generated.resources.power
import net.alexandroid.adbugger.adbugger.generated.resources.recent
import net.alexandroid.adbugger.adbugger.generated.resources.settings
import net.alexandroid.adbugger.adbugger.generated.resources.snapshot
import net.alexandroid.adbugger.adbugger.generated.resources.tab
import model.Platform
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import pref.preference
import store.AppStore
import ui.theme.MyColors
import ui.widgets.buttons.BtnWithText

@Composable
fun TopBarIcons(model: AppStore = koinInject()) {
    val stateHorizontal = rememberScrollState(0)

    var forwardUserInputState: Boolean by preference("Btn_ForwardUserInput", false)
    var alwaysShowLogsEnabled: Boolean by preference("Btn_alwaysShowLogsEnabled", false)

    LaunchedEffect(Unit) {
        model.onForwardUserInputToggle(forwardUserInputState)
        model.onChangeAlwaysShowLog(alwaysShowLogsEnabled)
        model.checkForUpdates()
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.horizontalScroll(stateHorizontal).padding(horizontal = 8.dp),
    ) {
        model.state.updateInfo?.let { ActionGroup { UpdateButton(it, model) } }
        if (model.state.profiles.isNotEmpty()) {
            ActionGroup {
                BtnWithText(
                    icon = TablerIcons.Users,
                    onClick = { model.switchToNextProfile() },
                    description = model.activeProfile?.name?.take(8) ?: "Profile",
                    toggle = model.activeProfile != null,
                    highlightWhenToggled = true,
                    width = BAR_BTN_WIDTH,
                    height = BAR_BTN_HEIGHT,
                )
            }
        }
        val isIos = model.state.platform == Platform.IOS
        ActionGroup {
            BarBtn(Icons.Rounded.Home, stringResource(Res.string.home)) { model.onHomeClick() }
            if (!isIos) {
                BarBtn(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(Res.string.back)) { model.onBackClick() }
                BarBtn(TablerIcons.LayersSubtract, stringResource(Res.string.recent)) { model.onRecentClick() }
                BarBtn(Octicons.ArrowSwitch24, stringResource(Res.string.tab)) { model.onTabClick() }
                BarBtn(TablerIcons.ArrowBack, stringResource(Res.string.enter)) { model.onEnterClick() }
            }
        }
        ActionGroup {
            if (!isIos) BarBtn(Icons.Rounded.Settings, stringResource(Res.string.settings)) { model.onSettingsClick() }
            BarBtn(TablerIcons.Power, stringResource(if (isIos) Res.string.lock else Res.string.power)) { model.onPowerClick() }
            if (!isIos) {
                BarBtn(WeatherIcons.DaySunny, stringResource(Res.string.day_mode)) { model.onDayClick() }
                BarBtn(WeatherIcons.NightClear, stringResource(Res.string.night_mode)) { model.onNightClick() }
            }
            BarBtn(LineaIcons.Basic.Photo, stringResource(Res.string.snapshot)) { model.onSnapClick() }
            BarBtn(TablerIcons.DeviceDesktop, "Mirror") { model.mirrorScreen() }
            BtnWithText(
                icon = if (model.state.isRecording) TablerIcons.PlayerStop else TablerIcons.Video,
                onClick = { model.onRecordClick() },
                description = stringResource(if (model.state.isRecording) Res.string.stop_recording else Res.string.record),
                toggle = model.state.isRecording,
                highlightWhenToggled = true,
                width = BAR_BTN_WIDTH,
                height = BAR_BTN_HEIGHT,
            )
        }
        ActionGroup {
            BtnWithText(
                icon = TablerIcons.LetterA,
                onClick = {
                    forwardUserInputState = !forwardUserInputState
                    model.onForwardUserInputToggle(forwardUserInputState)
                },
                description = stringResource(Res.string.input),
                toggle = model.state.isUserForwardInputEnabled,
                highlightWhenToggled = true,
                width = BAR_BTN_WIDTH,
                height = BAR_BTN_HEIGHT,
            )
            BtnWithText(
                icon = TablerIcons.Notes,
                onClick = {
                    alwaysShowLogsEnabled = !alwaysShowLogsEnabled
                    model.onChangeAlwaysShowLog(alwaysShowLogsEnabled)
                },
                description = stringResource(Res.string.logs),
                toggle = alwaysShowLogsEnabled,
                highlightWhenToggled = true,
                width = BAR_BTN_WIDTH,
                height = BAR_BTN_HEIGHT,
            )
        }
        Spacer(Modifier.width(4.dp))
    }
    }
}

private val BAR_BTN_WIDTH = 58.dp
private val BAR_BTN_HEIGHT = 44.dp

@Composable
private fun BarBtn(icon: ImageVector, description: String, onClick: () -> Unit) {
    BtnWithText(
        icon = icon,
        onClick = onClick,
        description = description,
        width = BAR_BTN_WIDTH,
        height = BAR_BTN_HEIGHT,
    )
}

@Composable
private fun ActionGroup(content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius + 4.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(MyColors.bg2)
            .border(1.dp, MyColors.border, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
private fun UpdateButton(info: UpdateInfo, model: AppStore) {
    var open by remember { mutableStateOf(false) }
    val isMac = System.getProperty("os.name").contains("Mac", ignoreCase = true)
    Box {
        BtnWithText(
            icon = TablerIcons.Download,
            onClick = { open = true },
            description = "Update",
            toggle = true,
            highlightWhenToggled = true,
            width = BAR_BTN_WIDTH,
            height = BAR_BTN_HEIGHT,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(onClick = { open = false; model.openReleasePage() }) {
                Text("Version ${info.version} available: open release page", color = MyColors.textPrimary)
            }
            if (isMac) {
                DropdownMenuItem(onClick = { open = false; model.copyBrewUpdateCommand() }) {
                    Text("Copy Homebrew update command", color = MyColors.textPrimary)
                }
            }
        }
    }
}

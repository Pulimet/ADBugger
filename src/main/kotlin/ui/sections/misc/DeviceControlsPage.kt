package ui.sections.misc

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Bug
import compose.icons.tablericons.DeviceMobileRotated
import compose.icons.tablericons.Video
import compose.icons.tablericons.Lock
import compose.icons.tablericons.MapPin
import compose.icons.tablericons.MapPinOff
import compose.icons.tablericons.Plane
import compose.icons.tablericons.Power
import compose.icons.tablericons.Rotate
import compose.icons.tablericons.Wifi
import compose.icons.tablericons.WifiOff
import org.koin.compose.koinInject
import store.AppStore
import ui.sections.ScalingPage
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState
import ui.widgets.ActionButton
import ui.widgets.CardX
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.tabs.Tabs

@Composable
fun DeviceControlsPage(modifier: Modifier = Modifier) {
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            Tabs(
                listOf("Display", "Connectivity", "System", "Settings", "Telephony"),
                saveSelectedTabKey = "deviceControlsTab"
            ) {
                when (it) {
                    0 -> ScalingPage(header = { RotationCard() })
                    1 -> ConnectivityTab()
                    2 -> SystemTab()
                    3 -> SettingsBrowserTab()
                    4 -> TelephonyTab()
                }
            }
        }
    }
}

@Composable
private fun SystemTab(model: AppStore = koinInject()) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())
    ) {
        TimeAndBatteryCard(model)
        ScreenPowerCard(model)
        CarSensorsCard(model)
        DefaultAppsCard(model)
        DeveloperOptionsCard(model)
    }
}

@Composable
private fun ConnectivityTab(model: AppStore = koinInject()) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)
        ) {
            ToggleCard(
                title = "Airplane mode",
                icon = TablerIcons.Plane,
                description = "Cuts all radios at once. Use it to test offline states and how the app recovers.",
                onIcon = TablerIcons.Plane,
                offIcon = TablerIcons.Power,
                onOn = model::onAirplaneOn,
                onOff = model::onAirplaneOff,
            )
            ToggleCard(
                title = "Wi-Fi",
                icon = TablerIcons.Wifi,
                description = "Turns only Wi-Fi on or off. Mobile data stays as it is. " +
                        "Do not use it when connected with adb over Wi-Fi.",
                onIcon = TablerIcons.Wifi,
                offIcon = TablerIcons.WifiOff,
                onOn = model::onWifiOn,
                onOff = model::onWifiOff,
            )
            ToggleCard(
                title = "Location",
                icon = TablerIcons.MapPin,
                description = "Turns location services on or off, to test permission prompts and no-location flows.",
                onIcon = TablerIcons.MapPin,
                offIcon = TablerIcons.MapPinOff,
                onOn = model::onGpsOn,
                onOff = model::onGpsOff,
            )
        }

        NetworkSimulationCard(model)
        HotspotNetworkCard(model)
        MockLocationCard(model)
    }
}

@Composable
private fun RotationCard(model: AppStore = koinInject()) {
        SectionCard(
            title = "Screen rotation",
            icon = TablerIcons.Rotate,
            description = "Turn auto-rotate on to follow the device sensor, or lock the screen in one orientation.",
        ) {
            SubHeader("Auto-rotate", modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Turn on", TablerIcons.Rotate, model::onRotationAutoTurnOn)
                ActionButton("Turn off", TablerIcons.Lock, model::onRotationAutoTurnOff)
            }
            SubHeader("Lock orientation", modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrientationTile("Portrait", TablerIcons.DeviceMobile, 0f) {
                    model.onRotationAutoTurnOff()
                    model.onRotationPortrait()
                }
                OrientationTile("Landscape", TablerIcons.DeviceMobileRotated, 0f) {
                    model.onRotationAutoTurnOff()
                    model.onRotationLandscape()
                }
                OrientationTile("Portrait, upside down", TablerIcons.DeviceMobile, 180f) {
                    model.onRotationAutoTurnOff()
                    model.onRotationPortraitUpSideDown()
                }
                OrientationTile("Landscape, reversed", TablerIcons.DeviceMobileRotated, 180f) {
                    model.onRotationAutoTurnOff()
                    model.onRotationLandscapeUpSideDow()
                }
            }
            HelpText("Locking an orientation turns auto-rotate off first, otherwise Android ignores it.")
        }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ToggleCard(
    title: String,
    icon: ImageVector,
    description: String,
    onIcon: ImageVector,
    offIcon: ImageVector,
    onOn: () -> Unit,
    onOff: () -> Unit,
) {
    SectionCard(
        title = title,
        icon = icon,
        description = description,
        modifier = Modifier.weight(1f).fillMaxHeight(),
    ) {
        Column(Modifier.weight(1f)) {}
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            ActionButton("Turn on", onIcon, onOn, primary = true)
            ActionButton("Turn off", offIcon, onOff)
        }
    }
}

@Composable
private fun OrientationTile(title: String, icon: ImageVector, rotation: Float, onClick: () -> Unit) {
    val hover = rememberHoverState()
    val shape = RoundedCornerShape(10.dp)
    val bg by animateColorAsState(
        if (hover.isHovered) MyColors.accent.copy(alpha = 0.14f) else MyColors.surfaceRaised,
        Motion.fast()
    )
    val fg by animateColorAsState(if (hover.isHovered) MyColors.accent else MyColors.textPrimary, Motion.fast())
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .width(170.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (hover.isHovered) MyColors.accent.copy(alpha = 0.5f) else MyColors.border, shape)
            .hover(hover, true)
            .bounceClick(onClick, true, 0.95f)
            .padding(vertical = 12.dp, horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(28.dp).rotate(rotation))
        Text(title, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

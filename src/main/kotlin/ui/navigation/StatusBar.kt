package ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Package
import compose.icons.tablericons.Wifi
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.status_none
import net.alexandroid.adbugger.adbugger.generated.resources.status_package
import net.alexandroid.adbugger.adbugger.generated.resources.status_target
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import model.Platform
import model.WirelessTargets
import model.ios.IosConnection
import model.ios.WdaPhase
import model.ios.WdaState
import net.alexandroid.adbugger.adbugger.generated.resources.ios_all_targets
import net.alexandroid.adbugger.adbugger.generated.resources.ios_status_app
import store.AppStore
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors

@Composable
fun StatusBar(model: AppStore = koinInject()) {
    val isIos = model.state.platform == Platform.IOS
    val ios = model.state.ios
    val selectedTarget = if (isIos) {
        ios.targets.filter { it.udid in ios.selected }.joinToString { it.name }.ifEmpty { stringResource(Res.string.ios_all_targets) }
    } else {
        model.state.selectedTargetsList.joinToString().ifEmpty { AppStore.ALL_DEVICES }
    }
    val hasDevices = if (isIos) ios.targets.isNotEmpty() else model.state.targetsList.isNotEmpty()
    val selectedPackage = (if (model.state.platform == Platform.IOS) model.state.ios.selectedApp else model.state.selectedPackage).ifEmpty { stringResource(Res.string.status_none) }

    Row(
        modifier = Modifier.fillMaxWidth().height(Dimensions.statusBarHeight).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PulseDot(active = hasDevices)
        StatusItem(TablerIcons.DeviceMobile, stringResource(Res.string.status_target), selectedTarget)
        val wireless = if (isIos) ios.targets.count { it.connection == IosConnection.NETWORK } else WirelessTargets.count(model.state.targetsList.map { it.serial })
        if (wireless > 0) StatusItem(TablerIcons.Wifi, "Wi-Fi", "$wireless device${if (wireless == 1) "" else "s"} over network")
        StatusItem(TablerIcons.Package, stringResource(if (isIos) Res.string.ios_status_app else Res.string.status_package), selectedPackage)
        if (isIos) {
            model.infoIosTarget?.takeIf { !it.isSimulator }?.let { device ->
                StatusItem(TablerIcons.DeviceMobile, "WDA", (ios.wda[device.udid] ?: WdaState()).phase.statusText())
            }
        }
    }
}

@Composable
private fun PulseDot(active: Boolean) {
    val color by animateColorAsState(if (active) MyColors.ok else MyColors.textMuted, Motion.medium())
    val pulse by rememberInfiniteTransition().animateFloat(
        initialValue = 1f,
        targetValue = 2.4f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart)
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(14.dp)) {
        if (active) {
            Box(
                Modifier.size(7.dp).scale(pulse).alpha((2.4f - pulse) / 1.4f * 0.5f)
                    .background(color, CircleShape)
            )
        }
        Box(Modifier.size(7.dp).background(color, CircleShape))
    }
}

@Composable
private fun StatusItem(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MyColors.textMuted, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            "$label:",
            fontSize = Dimensions.statusBarFontSize,
            lineHeight = Dimensions.statusBarFontSize,
            color = MyColors.textMuted,
        )
        Spacer(Modifier.width(4.dp))
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (fadeIn(Motion.medium()) + slideInVertically(Motion.medium()) { it / 2 })
                    .togetherWith(fadeOut(Motion.fast()) + slideOutVertically(Motion.fast()) { -it / 2 })
            },
            label = "status",
        ) {
            Text(
                it,
                fontSize = Dimensions.statusBarFontSize,
                lineHeight = Dimensions.statusBarFontSize,
                fontWeight = FontWeight.Medium,
                color = if (it.isEmpty()) Color.Transparent else MyColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun WdaPhase.statusText() = when (this) {
    WdaPhase.STOPPED -> "Stopped"
    WdaPhase.BUILDING -> "Building"
    WdaPhase.STARTING -> "Starting"
    WdaPhase.READY -> "Ready"
    WdaPhase.ERROR -> "Error"
}

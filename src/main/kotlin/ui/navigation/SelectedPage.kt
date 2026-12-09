package ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import model.Platform
import org.koin.compose.koinInject
import ui.sections.ios.IosAppsPage
import ui.sections.ios.IosDeviceControlsPage
import ui.sections.ios.IosFilesPage
import ui.sections.ios.IosPortsPage
import ui.sections.ios.IosInputPage
import ui.sections.ios.IosLogsPage
import ui.sections.ios.IosPerformancePage
import ui.sections.ios.IosPermissionsPage
import ui.sections.ios.IosPropsPage
import ui.sections.ios.IosSimulatorsPage
import store.AppStore
import ui.navigation.sidebar.MenuItemId
import ui.sections.CustomButtonsPage
import ui.sections.FilesPage
import ui.sections.PerformancePage
import ui.sections.GalleryPage
import ui.sections.DevicePropsPage
import ui.sections.MacrosPage
import ui.sections.PermissionsPage
import ui.sections.PortsPage
import ui.sections.SettingsPage
import ui.sections.ShellPage
import ui.sections.emulator.EmulatorsPage
import ui.sections.input.InputPage
import ui.sections.logcat.LogsPage
import ui.sections.misc.DeviceControlsPage
import ui.sections.packages.PackagesPage
import ui.sections.target.TargetsPage
import ui.sections.welcome.WelcomePage
import ui.theme.Motion

@Composable
fun SelectedPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    AnimatedContent(
        targetState = model.state.menuItemSelected,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
            (fadeIn(tween(Motion.MEDIUM, delayMillis = 60, easing = Motion.emphasized)) +
                    slideInVertically(tween(Motion.SLOW, easing = Motion.emphasized)) { direction * it / 14 } +
                    scaleIn(tween(Motion.SLOW, easing = Motion.emphasized), initialScale = 0.985f))
                .togetherWith(fadeOut(tween(Motion.FAST)))
        },
        label = "page",
    ) { page ->
        val pageModifier = Modifier.fillMaxSize()
        val isIos = model.state.platform == Platform.IOS
        when (page) {
            MenuItemId.WELCOME -> WelcomePage(pageModifier)
            MenuItemId.DEVICES -> TargetsPage(pageModifier)
            MenuItemId.EMULATORS -> if (isIos) IosSimulatorsPage(pageModifier) else EmulatorsPage(pageModifier)
            MenuItemId.PACKAGES -> if (isIos) IosAppsPage(pageModifier) else PackagesPage(pageModifier)
            MenuItemId.PERMISSIONS -> if (isIos) IosPermissionsPage(pageModifier) else PermissionsPage(pageModifier)
            MenuItemId.KEYBOARD -> if (isIos) IosInputPage(pageModifier) else InputPage(pageModifier)
            MenuItemId.PORTS -> if (isIos) IosPortsPage(pageModifier) else PortsPage(pageModifier)
            MenuItemId.LOGS -> if (isIos) IosLogsPage(pageModifier) else LogsPage(pageModifier)
            MenuItemId.PROPS -> if (isIos) IosPropsPage(pageModifier) else DevicePropsPage(pageModifier)
            MenuItemId.DEVICE_CONTROLS -> if (isIos) IosDeviceControlsPage(pageModifier) else DeviceControlsPage(pageModifier)
            MenuItemId.MACROS -> MacrosPage(pageModifier)
            MenuItemId.CUSTOM_BUTTONS -> CustomButtonsPage(pageModifier)
            MenuItemId.GALLERY -> GalleryPage(pageModifier)
            MenuItemId.FILES -> if (isIos) IosFilesPage(pageModifier) else FilesPage(pageModifier)
            MenuItemId.PERFORMANCE -> if (isIos) IosPerformancePage(pageModifier) else PerformancePage(pageModifier)
            MenuItemId.SHELL -> ShellPage(pageModifier)
            MenuItemId.SETTINGS -> SettingsPage(pageModifier)
        }
    }
}

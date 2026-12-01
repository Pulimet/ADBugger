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
import org.koin.compose.koinInject
import store.AppStore
import ui.navigation.sidebar.MenuItemId
import ui.sections.AdbLogsPage
import ui.sections.CustomButtonsPage
import ui.sections.FilesPage
import ui.sections.PerformancePage
import ui.sections.GalleryPage
import ui.sections.ShortcutsPage
import ui.sections.DevicePropsPage
import ui.sections.MacrosPage
import ui.sections.PermissionsPage
import ui.sections.PortsPage
import ui.sections.ScalingPage
import ui.sections.SettingsPage
import ui.sections.ShellPage
import ui.sections.emulator.EmulatorsPage
import ui.sections.input.InputPage
import ui.sections.logcat.LogcatPage
import ui.sections.misc.MiscPage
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
        when (page) {
            MenuItemId.WELCOME -> WelcomePage(pageModifier)
            MenuItemId.DEVICES -> TargetsPage(pageModifier)
            MenuItemId.EMULATORS -> EmulatorsPage(pageModifier)
            MenuItemId.PACKAGES -> PackagesPage(pageModifier)
            MenuItemId.PERMISSIONS -> PermissionsPage(pageModifier)
            MenuItemId.KEYBOARD -> InputPage(pageModifier)
            MenuItemId.PORTS -> PortsPage(pageModifier)
            MenuItemId.SCALING -> ScalingPage(pageModifier)
            MenuItemId.LOGCAT -> LogcatPage(pageModifier)
            MenuItemId.LOGS -> AdbLogsPage(pageModifier)
            MenuItemId.PROPS -> DevicePropsPage(pageModifier)
            MenuItemId.MISC -> MiscPage(pageModifier)
            MenuItemId.MACROS -> MacrosPage(pageModifier)
            MenuItemId.CUSTOM_BUTTONS -> CustomButtonsPage(pageModifier)
            MenuItemId.SHORTCUTS -> ShortcutsPage(pageModifier)
            MenuItemId.GALLERY -> GalleryPage(pageModifier)
            MenuItemId.FILES -> FilesPage(pageModifier)
            MenuItemId.PERFORMANCE -> PerformancePage(pageModifier)
            MenuItemId.SHELL -> ShellPage(pageModifier)
            MenuItemId.SETTINGS -> SettingsPage(pageModifier)
        }
    }
}

import androidx.compose.material.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import koin.appModule
import org.koin.compose.koinInject
import org.koin.core.context.startKoin
import store.AppStore
import ui.MainContent
import ui.theme.MyColors
import ui.widgets.FileDialog

fun main() = application {
    // The application body recomposes, and Koin may only be started once
    remember { startKoin { modules(appModule()) } }

    val windowState = rememberWindowState(position = getPosition(), size = getSize())

    val appStore = koinInject<AppStore>()
    val model = remember { appStore }

    WindowPosition(windowState)
    LaunchedEffect(model.state.windowToggleCount) {
        if (model.state.windowToggleCount > 0) windowState.isMinimized = !windowState.isMinimized
    }
    ApplicationTray(windowState)

    Window(
        title = "ADBugger",
        state = windowState,
        onCloseRequest = { model.onAppExit(); exitApplication() },
        onPreviewKeyEvent = { model.onPreviewKeyEvent(it) },
        onKeyEvent = { model.onKeyEvent(it) }
    ) {
        setMinimumSize()
        val focused = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(focused, windowState.isMinimized) { model.setWindowActive(focused && !windowState.isMinimized) }

        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * model.state.uiScale, density.fontScale)) {
            Surface(color = MyColors.bgDeep) {
                MainContent()
            }
        }

        if (model.state.isFilePickerShown) {
            FileDialog { dir, file -> model.onFilePickerResult(dir, file) }
        }

        TopMenuBar(this@application)
    }


}

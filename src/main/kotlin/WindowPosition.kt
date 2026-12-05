import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import pref.preference
import java.awt.Dimension

var width: Float by preference("WindowWidth", 1200f)
var height: Float by preference("WindowHeight", 800f)
var x: Float by preference("WindowX", 0f)
var y: Float by preference("WindowY", 0f)

// The saved spot can be off screen after a monitor was unplugged
private fun isOnScreen(px: Float, py: Float): Boolean = runCatching {
    java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any {
        it.defaultConfiguration.bounds.contains(px.toInt() + VISIBLE_MARGIN, py.toInt() + VISIBLE_MARGIN)
    }
}.getOrDefault(true)

private const val VISIBLE_MARGIN = 40

fun getPosition() = if (x != 0f && y != 0f && isOnScreen(x, y)) {
    WindowPosition(x.dp, y.dp)
} else {
    WindowPosition(alignment = Alignment.Center)
}

fun getSize() = DpSize(width.dp, height.dp)

@OptIn(FlowPreview::class)
@Composable
fun WindowPosition(windowState: WindowState) {
    LaunchedEffect(windowState) {
        // Saved once the window stops moving, not on every frame of a drag or resize
        snapshotFlow { windowState.size }.debounce(SAVE_DEBOUNCE_MS).onEach(::onWindowResize).launchIn(this)
        snapshotFlow { windowState.position }.filter { it.isSpecified }.debounce(SAVE_DEBOUNCE_MS)
            .onEach(::onWindowRelocate).launchIn(this)
    }
}

private const val SAVE_DEBOUNCE_MS = 500L

private fun onWindowResize(size: DpSize) {
    width = size.width.value
    height = size.height.value
}

private fun onWindowRelocate(it: WindowPosition) {
    x = it.x.value
    y = it.y.value
}

@Composable
fun FrameWindowScope.setMinimumSize() {
    val minWidth = 464.dp
    val minHeight = 340.dp

    val density = LocalDensity.current
    LaunchedEffect(density) {
        window.minimumSize = with(density) {
            Dimension(minWidth.toPx().toInt(), minHeight.toPx().toInt())
        }
    }
}
package ui.sections.input

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import compose.icons.tablericons.Camera
import compose.icons.tablericons.DeviceDesktop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.imageio.ImageIO
import ui.theme.MyColors
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowsRight
import compose.icons.tablericons.Click
import compose.icons.tablericons.HandFinger
import compose.icons.tablericons.HandTwoFingers
import org.koin.compose.koinInject
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX

@Composable
fun InputTouch(model: AppStore = koinInject()) {
    var tapX by remember { mutableStateOf(TextFieldValue("")) }
    var tapY by remember { mutableStateOf(TextFieldValue("")) }
    var fromX by remember { mutableStateOf(TextFieldValue("")) }
    var fromY by remember { mutableStateOf(TextFieldValue("")) }
    var toX by remember { mutableStateOf(TextFieldValue("")) }
    var toY by remember { mutableStateOf(TextFieldValue("")) }
    var duration by remember { mutableStateOf(TextFieldValue("300")) }

    fun TextFieldValue.int() = text.trim().toIntOrNull()?.takeIf { it >= 0 }

    ScreenPreview(
        onTap = { x, y -> tapX = TextFieldValue("$x"); tapY = TextFieldValue("$y") },
        onSwipe = { x1, y1, x2, y2 ->
            fromX = TextFieldValue("$x1"); fromY = TextFieldValue("$y1")
            toX = TextFieldValue("$x2"); toY = TextFieldValue("$y2")
        },
        model = model,
    )
    SectionCard(
        title = "Tap and swipe by coordinates",
        icon = TablerIcons.HandFinger,
        description = "Coordinates are screen pixels. 0,0 is the top-left corner, X grows to the right and Y grows down. " +
            "To find a point, turn on Developer options > Pointer location on the device, or use the touch pad on the right.",
        modifier = Modifier.fillMaxWidth()
    ) {
        SubHeader("Tap (click)", TablerIcons.Click, Modifier.padding(top = 12.dp, bottom = 2.dp))
        HelpText("A single short touch at one point, like a finger click on a button.", Modifier.padding(bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(tapX, "X", Modifier.weight(1f)) { tapX = it }
            NumberField(tapY, "Y", Modifier.weight(1f)) { tapY = it }
            val x = tapX.int()
            val y = tapY.int()
            ActionButton(
                text = "Tap",
                icon = TablerIcons.Click,
                primary = true,
                enabled = x != null && y != null,
                onClick = { model.onTapClick(x!!, y!!) },
                modifier = Modifier.width(110.dp)
            )
        }

        SubHeader("Swipe (drag)", TablerIcons.HandTwoFingers, Modifier.padding(top = 16.dp, bottom = 2.dp))
        HelpText(
            "Press at the start point, move to the end point and release. Use about 300 ms to scroll, " +
                "100 ms for a fast fling and 1000 ms or more for a slow drag. Same start and end with a long duration is a long press.",
            Modifier.padding(bottom = 6.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                HelpText("From")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(fromX, "X", Modifier.weight(1f)) { fromX = it }
                    NumberField(fromY, "Y", Modifier.weight(1f)) { fromY = it }
                }
            }
            Column(Modifier.weight(1f)) {
                HelpText("To")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(toX, "X", Modifier.weight(1f)) { toX = it }
                    NumberField(toY, "Y", Modifier.weight(1f)) { toY = it }
                }
            }
            Column(Modifier.width(110.dp)) {
                HelpText(" ")
                NumberField(duration, "Duration ms", Modifier.fillMaxWidth()) { duration = it }
            }
        }
        Spacer(Modifier.padding(top = 8.dp))
        val x1 = fromX.int()
        val y1 = fromY.int()
        val x2 = toX.int()
        val y2 = toY.int()
        val ms = duration.int()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            ActionButton(
                text = "Swipe",
                icon = TablerIcons.ArrowsRight,
                primary = true,
                enabled = x1 != null && y1 != null && x2 != null && y2 != null && ms != null,
                onClick = { model.onSwipeClick(x1!!, y1!!, x2!!, y2!!, ms!!) },
                modifier = Modifier.width(110.dp)
            )
        }
    }
}

@Composable
private fun ScreenPreview(onTap: (Int, Int) -> Unit, onSwipe: (Int, Int, Int, Int) -> Unit, model: AppStore) {
    val scope = rememberCoroutineScope()
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    var marker by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var dragEnd by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            val file = model.capturePreview()
            image = withContext(Dispatchers.IO) {
                file?.let { runCatching { ImageIO.read(it).toComposeImageBitmap() }.getOrNull() }
            }
            file?.delete()
            marker = null
            dragEnd = null
            loading = false
        }
    }

    SectionCard(
        title = "Screen preview",
        icon = TablerIcons.DeviceDesktop,
        description = "See what you are touching. Click the screenshot to fill the tap point, or drag to fill a swipe. " +
            "For a live view use Mirror.",
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                text = if (loading) "Capturing..." else "Capture screen",
                icon = TablerIcons.Camera,
                primary = true,
                enabled = !loading,
                onClick = ::refresh,
            )
            ActionButton(text = "Mirror", icon = TablerIcons.DeviceDesktop, onClick = { model.mirrorScreen() })
        }
        val bitmap = image
        if (bitmap == null) {
            HelpText("No preview yet. Press Capture screen.", Modifier.padding(top = 10.dp))
            return@SectionCard
        }
        val aspect = bitmap.width.toFloat() / bitmap.height
        Box(
            Modifier.padding(top = 10.dp).height(360.dp).aspectRatio(aspect)
                .pointerInput(bitmap) {
                    detectTapGestures { pos ->
                        marker = pos.x to pos.y
                        dragEnd = null
                        onTap((pos.x / size.width * bitmap.width).toInt(), (pos.y / size.height * bitmap.height).toInt())
                    }
                }
                .pointerInput(bitmap) {
                    var start = Offset.Zero
                    var last = Offset.Zero
                    detectDragGestures(
                        onDragStart = { start = it; last = it; marker = it.x to it.y; dragEnd = null },
                        onDrag = { change, _ -> last = change.position; dragEnd = last.x to last.y },
                        onDragEnd = {
                            fun Float.px(of: Int, view: Int) = (this / view * of).toInt().coerceIn(0, of - 1)
                            onSwipe(
                                start.x.px(bitmap.width, size.width), start.y.px(bitmap.height, size.height),
                                last.x.px(bitmap.width, size.width), last.y.px(bitmap.height, size.height),
                            )
                        },
                    )
                }
        ) {
            Image(bitmap = bitmap, contentDescription = "Device screen", modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                marker?.let { (x, y) ->
                    drawCircle(MyColors.accent, radius = 10f, center = Offset(x, y), style = Stroke(3f))
                    dragEnd?.let { (ex, ey) ->
                        drawLine(MyColors.accent, Offset(x, y), Offset(ex, ey), strokeWidth = 3f)
                        drawCircle(MyColors.accent, radius = 6f, center = Offset(ex, ey))
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberField(value: TextFieldValue, label: String, modifier: Modifier, onChange: (TextFieldValue) -> Unit) {
    TextFieldX(
        modifier = modifier,
        singleLine = true,
        value = value,
        label = label,
        keyboardType = KeyboardType.Number,
        onValueChange = onChange
    )
}

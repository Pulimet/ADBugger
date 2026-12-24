package ui.sections.input

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import compose.icons.tablericons.Camera
import compose.icons.tablericons.DeviceDesktop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.imageio.ImageIO
import ui.widgets.ActionButton
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.input_phone_hint
import net.alexandroid.adbugger.adbugger.generated.resources.input_phone_height
import net.alexandroid.adbugger.adbugger.generated.resources.input_phone_width
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.SectionCard
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceMobile
import ui.widgets.TextFieldX
import kotlin.math.hypot
import kotlin.math.roundToInt
import model.Platform
import model.ScreenSize

private const val TAP_SLOP_PX = 10f
private const val MIN_SWIPE_MS = 50L
private const val REFRESH_DELAY_MS = 800L

@Composable
fun InputPhone(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val isIos = model.state.platform == Platform.IOS
    // iOS touches use points, not pixels
    var deviceW by remember { mutableStateOf(TextFieldValue(if (isIos) "393" else "1080")) }
    var deviceH by remember { mutableStateOf(TextFieldValue(if (isIos) "852" else "2400")) }
    val viewOnly = isIos && model.isIosInputViewOnly
    var scale by remember { mutableStateOf(1f) }
    var screenSize by remember { mutableStateOf(IntSize.Zero) }
    var start by remember { mutableStateOf<Offset?>(null) }
    var current by remember { mutableStateOf<Offset?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var capturing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val liveDevice = if (isIos) model.resolveIosTargets().firstOrNull { !it.isSimulator }?.let { model.state.ios.wda[it.udid] }?.takeIf { it.isReady } else null
    val live by ui.sections.ios.rememberMjpegFrame(liveDevice?.mjpegUrl)
    LaunchedEffect(liveDevice?.window) {
        liveDevice?.window?.let {
            deviceW = TextFieldValue("${it.width}")
            deviceH = TextFieldValue("${it.height}")
        }
    }

    fun capture() {
        if (capturing) return
        scope.launch {
            capturing = true
            val file = model.capturePreview()
            val bitmap = withContext(Dispatchers.IO) {
                file?.let { runCatching { ImageIO.read(it).toComposeImageBitmap() }.getOrNull() }
            }
            file?.delete()
            if (bitmap != null) {
                preview = bitmap
                val points = if (isIos) model.iosScreenPoints() else null
                deviceW = TextFieldValue("${points?.width ?: bitmap.width}")
                deviceH = TextFieldValue("${points?.height ?: bitmap.height}")
            }
            capturing = false
        }
    }

    // Shows the result of a tap or swipe once the screen has had time to react
    fun refreshAfterGesture() {
        if (preview == null) return
        scope.launch {
            delay(REFRESH_DELAY_MS)
            capture()
        }
    }

    val w = deviceW.text.toIntOrNull()?.takeIf { it > 0 }
    val h = deviceH.text.toIntOrNull()?.takeIf { it > 0 }

    SectionCard(
        title = "Touch pad",
        icon = TablerIcons.DeviceMobile,
        description = if (viewOnly) {
            "Press Capture to see the device screen here. Touch input on a real device needs WebDriverAgent, so it is view only until it is started."
        } else {
            "Click to tap, drag to swipe. Press Capture to see the device screen here; " +
                "it refreshes after each touch. Positions are scaled to the " + (if (isIos) "size in points" else "resolution") + " below."
        },
        modifier = modifier.width(maxOf(250f, 170f * scale + 80f).dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(width = (170 * scale).dp, height = (350 * scale).dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(MyColors.bgDeep)
                    .border(3.dp, MyColors.borderStrong, RoundedCornerShape(26.dp))
                    .padding(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MyColors.bg)
                        .onSizeChanged { screenSize = it }
                        .drawWithContent {
                            drawContent()
                            val s = start
                            val c = current
                            if (s != null && c != null) {
                                drawLine(MyColors.accent, s, c, strokeWidth = 3f)
                                drawCircle(MyColors.accent, 8f, s)
                                drawCircle(MyColors.accent2, 8f, c, style = Stroke(3f))
                            }
                        }
                        .pointerInput(w, h, viewOnly) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val startPos = down.position
                                val startTime = down.uptimeMillis
                                start = startPos
                                current = startPos
                                var last = startPos
                                var lastTime = startTime
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    last = change.position
                                    lastTime = change.uptimeMillis
                                    current = last
                                    if (change.positionChange() != Offset.Zero) change.consume()
                                    if (event.type == PointerEventType.Release || !change.pressed) break
                                }
                                start = null
                                current = null
                                val size = screenSize
                                if (!viewOnly && w != null && h != null && size.width > 0 && size.height > 0) {
                                    fun mx(p: Offset) = (p.x / size.width * w).roundToInt().coerceIn(0, w - 1)
                                    fun my(p: Offset) = (p.y / size.height * h).roundToInt().coerceIn(0, h - 1)
                                    val moved = hypot(last.x - startPos.x, last.y - startPos.y)
                                    if (moved < TAP_SLOP_PX) {
                                        model.onTapClick(mx(startPos), my(startPos), ScreenSize(w, h))
                                        refreshAfterGesture()
                                    } else {
                                        val duration = (lastTime - startTime).coerceAtLeast(MIN_SWIPE_MS).toInt()
                                        model.onSwipeClick(
                                            mx(startPos), my(startPos), mx(last), my(last), duration, ScreenSize(w, h)
                                        )
                                        refreshAfterGesture()
                                    }
                                }
                            }
                        }
                ) {
                    val bitmap = live.image ?: preview
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Device screen",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.input_phone_hint),
                            color = MyColors.textMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.Center).padding(12.dp)
                        )
                    }
                }
            }
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Size", color = MyColors.textMuted, fontSize = 11.sp)
                Slider(
                    value = scale,
                    onValueChange = { scale = it },
                    valueRange = 1f..2.5f,
                    modifier = Modifier.width(160.dp).padding(start = 8.dp),
                    colors = SliderDefaults.colors(thumbColor = MyColors.accent, activeTrackColor = MyColors.accent)
                )
            }
            Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionButton(
                    text = if (capturing) "..." else "Capture",
                    icon = TablerIcons.Camera,
                    primary = true,
                    enabled = !capturing,
                    onClick = ::capture,
                )
                ActionButton(text = "Mirror", icon = TablerIcons.DeviceDesktop, onClick = { model.mirrorScreen() })
            }
            Row(modifier = Modifier.padding(top = 8.dp)) {
                TextFieldX(
                    modifier = Modifier.width(80.dp).padding(end = 4.dp),
                    value = deviceW,
                    label = stringResource(Res.string.input_phone_width),
                    keyboardType = KeyboardType.Number,
                    onValueChange = { deviceW = it }
                )
                TextFieldX(
                    modifier = Modifier.width(80.dp),
                    value = deviceH,
                    label = stringResource(Res.string.input_phone_height),
                    keyboardType = KeyboardType.Number,
                    onValueChange = { deviceH = it }
                )
            }
        }
    }
}

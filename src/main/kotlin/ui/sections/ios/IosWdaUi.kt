package ui.sections.ios

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.Copy
import compose.icons.tablericons.Tool
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Microphone
import compose.icons.tablericons.Search
import compose.icons.tablericons.Sitemap
import compose.icons.tablericons.Volume
import compose.icons.tablericons.Volume2
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Refresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import model.ios.IosKeys
import model.ios.IosTarget
import model.ios.IosTool
import model.ios.MirrorQuality
import model.ios.MirrorGesture
import model.ios.UiNode
import model.ios.UiNodeMatcher
import model.ios.WdaCoordinates
import model.ios.WdaPhase
import model.ios.WdaState
import model.ios.MjpegParser
import org.jetbrains.skia.Image as SkiaImage
import org.koin.compose.koinInject
import store.AppStore
import store.Status
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.Pill
import ui.widgets.SectionCard
import ui.widgets.SubHeader
import ui.widgets.TextFieldX
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

/** The latest frame of an MJPEG stream and its frame rate. */
class MirrorFrame(val image: ImageBitmap?, val fps: Int)

/** Reads the MJPEG stream at [url] off the main thread, reconnecting when it drops. A null [url] shows nothing. */
@Composable
fun rememberMjpegFrame(url: String?): State<MirrorFrame> {
    val frame = remember(url) { mutableStateOf(MirrorFrame(null, 0)) }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            while (isActive) {
                runCatching {
                    val connection = URI(url).toURL().openConnection().apply { connectTimeout = CONNECT_MS; readTimeout = READ_MS }
                    var count = 0
                    var since = System.currentTimeMillis()
                    var fps = 0
                    connection.getInputStream().use { stream ->
                        MjpegParser.read(stream) { bytes ->
                            val image = runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                            count++
                            val now = System.currentTimeMillis()
                            if (now - since >= FPS_WINDOW_MS) {
                                fps = (count * FPS_WINDOW_MS / (now - since)).toInt()
                                count = 0
                                since = now
                            }
                            if (image != null) frame.value = MirrorFrame(image, fps)
                            isActive
                        }
                    }
                }
                delay(RECONNECT_MS)
            }
        }
    }
    return frame
}

private const val CONNECT_MS = 3000
private const val READ_MS = 15000
private const val FPS_WINDOW_MS = 1000L
private const val RECONNECT_MS = 1000L

private fun WdaState.chip() = when (phase) {
    WdaPhase.STOPPED -> "Stopped" to MyColors.textMuted
    WdaPhase.BUILDING -> "Building" to MyColors.warn
    WdaPhase.STARTING -> "Starting" to MyColors.warn
    WdaPhase.READY -> "Ready" to MyColors.ok
    WdaPhase.ERROR -> "Error" to MyColors.fail
}

/** Start and stop of WebDriverAgent for one real device, with its state. */
@Composable
fun IosWdaControls(target: IosTarget, modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val wda = model.state.ios.wda[target.udid] ?: WdaState()
    val (label, color) = wda.chip()
    val busy = wda.phase == WdaPhase.STARTING || wda.phase == WdaPhase.BUILDING
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        Pill("WDA: $label", color)
        if (wda.phase == WdaPhase.STOPPED || wda.phase == WdaPhase.ERROR) {
            ActionButton("Start WebDriverAgent", TablerIcons.PlayerPlay, { model.startIosWda(target) })
        } else {
            ActionButton(if (busy) "Cancel" else "Stop", TablerIcons.PlayerStop, { model.stopIosWda(target.udid) })
        }
        if (wda.reason.isNotEmpty()) HelpText(wda.reason, Modifier.weight(1f))
    }
}

/** Settings card that builds WebDriverAgent and checks the device. */
@Composable
fun IosWdaSettingsCard(model: AppStore = koinInject()) {
    val ios = model.state.ios
    var team by remember { mutableStateOf(TextFieldValue(model.wdaTeamId)) }
    var prefix by remember { mutableStateOf(TextFieldValue(model.wdaBundlePrefix)) }
    var path by remember { mutableStateOf(TextFieldValue(model.wdaPath)) }
    var tag by remember { mutableStateOf(TextFieldValue(model.wdaTag)) }
    val target = model.infoIosTarget
    LaunchedEffect(Unit) { model.iosWdaBuilder?.loadIdentities() }
    LaunchedEffect(target?.udid) { target?.let { model.iosWdaBuilder?.checkDevice(it) } }
    SectionCard(
        title = "WebDriverAgent",
        icon = TablerIcons.Tool,
        description = "Optional. WebDriverAgent adds touch, keyboard, alerts, the live mirror and the UI inspector on real devices. " +
            "It is signed with your Apple ID: a free account expires every 7 days, a paid account lasts a year.",
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldX(
                    modifier = Modifier.weight(1f), value = team, label = "Team ID",
                    onValueChange = { team = it; model.wdaTeamId = it.text },
                )
                TextFieldX(
                    modifier = Modifier.weight(1f), value = prefix, label = "Bundle id prefix",
                    onValueChange = { prefix = it; model.wdaBundlePrefix = it.text },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldX(
                    modifier = Modifier.weight(1f), value = path, label = "WebDriverAgent folder (empty clones it)",
                    onValueChange = { path = it; model.wdaPath = it.text },
                )
                TextFieldX(
                    modifier = Modifier.width(140.dp), value = tag, label = "Tag",
                    onValueChange = { tag = it; model.wdaTag = it.text },
                )
            }
            if (ios.wdaIdentities.isNotEmpty()) {
                HelpText("Team IDs on this Mac (click to use):")
                ios.wdaIdentities.forEach { identity ->
                    Text(
                        "${identity.teamId}  ${identity.name}", fontSize = 12.sp, color = MyColors.accent,
                        modifier = Modifier.clickable { team = TextFieldValue(identity.teamId); model.wdaTeamId = identity.teamId },
                    )
                }
            } else {
                HelpText("No codesigning identity found. Sign in to Xcode > Settings > Accounts first.")
            }
            Checklist(target, ios.wdaDeveloperMode, ios.wdaSigning)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionButton(
                    if (ios.isWdaBuilding) "Building..." else "Build for ${target?.name ?: "a target"}",
                    TablerIcons.Tool,
                    { target?.let { model.iosWdaBuilder?.build(it) } },
                    primary = true,
                    enabled = target != null && !ios.isWdaBuilding,
                )
                if (target != null) ActionButton("Recheck", TablerIcons.Refresh, { model.iosWdaBuilder?.checkDevice(target) })
            }
            if (ios.wdaBuildLog.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(Dimensions.controlCornerRadius)).background(MyColors.bgDeep).padding(8.dp)) {
                    LazyColumn { items(ios.wdaBuildLog.takeLast(LOG_TAIL)) { Text(it, fontSize = 11.sp, color = MyColors.textSecondary) } }
                }
            }
        }
    }
}

private const val LOG_TAIL = 200

@Composable
private fun Checklist(target: IosTarget?, developerMode: Status, signing: String) {
    HelpText("Device checklist", color = MyColors.textPrimary)
    val items = buildList {
        add(
            Triple(
                "Developer Mode is on", when (developerMode) { Status.OK -> true; Status.FAIL -> false; Status.UNKNOWN -> null },
                "Settings > Privacy and Security > Developer Mode",
            )
        )
        add(Triple("Developer certificate is trusted", null, "Settings > General > VPN and Device Management"))
        add(Triple("UI Automation is enabled", null, "Settings > Developer > Enable UI Automation"))
        add(Triple("The device is unlocked while building", null, "The first build needs it"))
    }
    items.forEach { (title, ok, hint) ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(when (ok) { true -> "OK"; false -> "Off"; null -> "Check" }, when (ok) { true -> MyColors.ok; false -> MyColors.fail; null -> MyColors.textMuted })
            Text(title, fontSize = 12.sp, color = MyColors.textPrimary)
            HelpText(hint)
        }
    }
    if (target?.isSimulator == false && signing.isNotEmpty()) HelpText(signing)
}

/** Alerts, hardware buttons, Siri and the UI inspector for devices with WebDriverAgent. */
@Composable
fun IosWdaInputCard(onInspect: () -> Unit, model: AppStore = koinInject()) {
    val ios = model.state.ios
    val device = model.resolveIosTargets().firstOrNull { !it.isSimulator } ?: return
    val ready = ios.wda[device.udid]?.isReady == true
    var siri by remember { mutableStateOf(TextFieldValue("")) }
    LaunchedEffect(ready) {
        while (ready) {
            model.refreshIosAlert()
            delay(ALERT_POLL_MS)
        }
    }
    SectionCard(
        title = "Real device input (WebDriverAgent)",
        icon = TablerIcons.DeviceMobile,
        description = if (ready) "WebDriverAgent is ready on ${device.name}. Input, alerts and the inspector work."
        else "Start WebDriverAgent to send input to ${device.name}.",
        modifier = Modifier.fillMaxWidth(),
    ) {
        IosWdaControls(device, Modifier.padding(top = 12.dp))
        if (ios.wdaAlert.isNotEmpty()) {
            SubHeader("Alert on the device", TablerIcons.AlertTriangle, Modifier.padding(top = 12.dp, bottom = 4.dp))
            Text(ios.wdaAlert, fontSize = 13.sp, color = MyColors.textPrimary, fontWeight = FontWeight.Medium)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Accept", null, { model.answerIosAlert(true) }, primary = true)
                ActionButton("Dismiss", null, { model.answerIosAlert(false) })
            }
        }
        if (ready) {
            SubHeader("Buttons", TablerIcons.Lock, Modifier.padding(top = 12.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Volume up", TablerIcons.Volume2, { model.onIosWdaButton("volumeUp") })
                ActionButton("Volume down", TablerIcons.Volume, { model.onIosWdaButton("volumeDown") })
                ActionButton("Unlock", TablerIcons.Lock, { model.onIosUnlock() })
            }
            SubHeader("Siri", TablerIcons.Microphone, Modifier.padding(top = 12.dp, bottom = 6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldX(modifier = Modifier.weight(1f), value = siri, label = "Ask Siri", onValueChange = { siri = it })
                ActionButton("Send", null, { model.onIosSiri(siri.text) }, enabled = siri.text.isNotEmpty())
            }
            ActionButton("UI inspector", TablerIcons.Sitemap, onInspect, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

private const val ALERT_POLL_MS = 2000L

/** The live screen of a real device. Click to tap, drag to swipe, scroll to swipe, type to send keys. */
@Composable
fun IosMirrorCard(highlight: UiNode?, model: AppStore = koinInject()) {
    val ios = model.state.ios
    val device = model.resolveIosTargets().firstOrNull { !it.isSimulator } ?: return
    val wda = ios.wda[device.udid]?.takeIf { it.isReady } ?: return
    val window = wda.window ?: return
    val frame by rememberMjpegFrame(wda.mjpegUrl)
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val focus = remember { FocusRequester() }
    var pressAt by remember { mutableStateOf<Offset?>(null) }
    var pressTime by remember { mutableStateOf(0L) }
    val ffmpeg = ios.tools[IosTool.FFMPEG]?.status == Status.OK
    SectionCard(
        title = "Live mirror",
        icon = TablerIcons.DeviceMobile,
        description = "Click to tap, drag to swipe, scroll to swipe, hold to long press. Type here to send keys. ${frame.fps} fps",
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SubHeader("Quality")
            ActionButton("Low", null, { model.setIosMirrorQuality(MirrorQuality.LOW) })
            ActionButton("Medium", null, { model.setIosMirrorQuality(MirrorQuality.MEDIUM) })
            ActionButton("High", null, { model.setIosMirrorQuality(MirrorQuality.HIGH) })
            ActionButton(
                if (ios.isRecordingMirror) "Stop recording" else "Record MP4", null,
                { model.onIosRecord() },
                enabled = ffmpeg || ios.isRecordingMirror,
            )
            if (!ffmpeg) HelpText("Recording needs ffmpeg: ${IosTool.FFMPEG.installHint}")
        }
        val image = frame.image
        val aspect = (image?.let { it.width.toFloat() / it.height } ?: (window.width.toFloat() / window.height))
        Box(
            Modifier.padding(top = 8.dp).height(MIRROR_HEIGHT).aspectRatio(aspect)
                .clip(RoundedCornerShape(Dimensions.controlCornerRadius))
                .background(MyColors.bgDeep)
                .border(1.dp, MyColors.borderStrong, RoundedCornerShape(Dimensions.controlCornerRadius))
                .onSizeChanged { viewSize = it }
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed) return@onKeyEvent false
                    val hid = IosKeys.forKey(event.key)
                    if (hid != null) {
                        model.onIosKey(hid)
                        return@onKeyEvent true
                    }
                    val code = event.utf16CodePoint
                    if (code < ' '.code || code == DELETE_CODE) return@onKeyEvent false
                    model.onIosSendText(String(Character.toChars(code)))
                    true
                }
                .pointerInput(window) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val position = event.changes.firstOrNull()?.position ?: continue
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            fun pt(o: Offset) = WdaCoordinates.viewToPoints(o.x, o.y, w, h, window)
                            when (event.type) {
                                PointerEventType.Press -> {
                                    focus.requestFocus()
                                    pressAt = position
                                    pressTime = System.currentTimeMillis()
                                }

                                PointerEventType.Release -> pressAt?.let { start ->
                                    pressAt = null
                                    val elapsed = System.currentTimeMillis() - pressTime
                                    when (val gesture = MirrorGesture.classify(start.x, start.y, position.x, position.y, elapsed)) {
                                        is MirrorGesture.Tap -> pt(Offset(gesture.x, gesture.y)).let { model.onIosTap(it.first, it.second) }
                                        is MirrorGesture.LongPress -> pt(Offset(gesture.x, gesture.y)).let { model.onIosLongPress(it.first, it.second, gesture.durationMs) }
                                        is MirrorGesture.Swipe -> {
                                            val a = pt(Offset(gesture.x1, gesture.y1))
                                            val b = pt(Offset(gesture.x2, gesture.y2))
                                            model.onIosSwipe(a.first, a.second, b.first, b.second, gesture.durationMs)
                                        }
                                    }
                                }

                                PointerEventType.Scroll -> {
                                    val delta = event.changes.first().scrollDelta.y
                                    val swipe = MirrorGesture.scroll(position.x, position.y, delta, h)
                                    val a = pt(Offset(swipe.x1, swipe.y1))
                                    val b = pt(Offset(swipe.x2, swipe.y2))
                                    model.onIosSwipe(a.first, a.second, b.first, b.second, swipe.durationMs)
                                }

                                else -> {}
                            }
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (highlight != null && highlight.hasFrame) {
                        val sx = size.width / window.width
                        val sy = size.height / window.height
                        drawRect(
                            MyColors.accent, Offset((highlight.x * sx).toFloat(), (highlight.y * sy).toFloat()),
                            Size((highlight.width * sx).toFloat(), (highlight.height * sy).toFloat()), style = Stroke(3f),
                        )
                    }
                },
        ) {
            if (image != null) {
                Image(bitmap = image, contentDescription = "Device screen", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            } else {
                Text("Waiting for the stream", color = MyColors.textMuted, fontSize = 11.sp, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

private val MIRROR_HEIGHT = 520.dp
private const val DELETE_CODE = 127

/** Searchable tree of the screen. Select a row to highlight it on the mirror, copy its attributes or act on it. */
@Composable
fun IosUiInspectorDialog(
    selected: UiNode?,
    onSelect: (UiNode?) -> Unit,
    onClose: () -> Unit,
    model: AppStore = koinInject(),
) {
    val ios = model.state.ios
    var query by remember { mutableStateOf(TextFieldValue("")) }
    LaunchedEffect(Unit) { model.loadIosUiTree() }
    val rows = remember(ios.uiTree, query.text) {
        val tree = ios.uiTree
        when {
            tree == null -> emptyList()
            query.text.isBlank() -> tree.flatten()
            else -> tree.flatten().filter { UiNodeMatcher.matches(it.second, query.text) }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("UI inspector") },
        text = {
            Column(Modifier.width(560.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextFieldX(modifier = Modifier.weight(1f), value = query, label = "Search label, identifier or type", onValueChange = { query = it })
                    ActionButton(if (ios.isUiTreeLoading) "..." else "Reload", TablerIcons.Search, { model.loadIosUiTree() }, enabled = !ios.isUiTreeLoading)
                }
                Box(Modifier.fillMaxWidth().height(260.dp).background(MyColors.bgDeep)) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(rows) { (depth, node) ->
                            Text(
                                node.title, fontSize = 12.sp, maxLines = 1,
                                color = if (node == selected) MyColors.accent else MyColors.textPrimary,
                                modifier = Modifier.fillMaxWidth().clickable { onSelect(node) }.padding(start = (8 + depth * 10).dp, top = 2.dp, bottom = 2.dp),
                            )
                        }
                    }
                }
                if (selected != null) {
                    selected.attributes().forEach { (key, value) -> HelpText("$key: $value") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("Copy", TablerIcons.Copy, {
                            val text = selected.attributes().joinToString("\n") { "${it.first}: ${it.second}" }
                            runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
                        })
                        val name = selected.identifier.ifEmpty { selected.label }
                        ActionButton("Click", null, { model.iosElementAction(name, null) }, enabled = name.isNotEmpty())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

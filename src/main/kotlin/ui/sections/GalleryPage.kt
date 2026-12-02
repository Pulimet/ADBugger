package ui.sections

import ui.navigation.sidebar.MenuItemId
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.ArrowUpRight
import compose.icons.tablericons.Camera
import compose.icons.tablericons.Copy
import compose.icons.tablericons.DeviceFloppy
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.Folder
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Square
import compose.icons.tablericons.Trash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import model.Annotation
import model.Gallery
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.SegmentedControl
import java.io.File
import javax.imageio.ImageIO

@Composable
fun GalleryPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    LaunchedEffect(Unit) { model.refreshGallery() }
    var editing by remember { mutableStateOf<File?>(null) }
    val files = model.state.galleryFiles
    val open = editing?.takeIf { it.exists() }

    SectionCard(
        title = "Screenshots",
        icon = TablerIcons.Camera,
        badge = files.size.toString(),
        description = "Screenshots taken with the camera button or the shortcut are kept here. " +
                "Click one to copy it or to mark it with rectangles and arrows.",
        modifier = modifier.fillMaxSize().padding(top = 8.dp),
    ) {
        if (open != null) {
            Editor(open, model, onClose = { editing = null })
            return@SectionCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)) {
            ActionButton("Take screenshot", TablerIcons.Camera, model::onSnapClick, primary = true)
            ActionButton("Open folder", TablerIcons.Folder, model::openGalleryFolder)
            ActionButton("Refresh", TablerIcons.Refresh, model::refreshGallery)
        }
        if (files.isEmpty()) {
            HelpText(
                "No screenshots yet. Select a target and press Take screenshot.",
                links = mapOf("Select a target" to MenuItemId.DEVICES),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(190.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(files, key = { it.absolutePath }) { file -> Tile(file) { editing = file } }
            }
        }
    }
}

@Composable
private fun Tile(file: File, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    val thumb by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { Gallery.thumbnail(file, 360)?.toComposeImageBitmap() }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clip(shape).background(MyColors.surfaceRaised).border(1.dp, MyColors.border, shape)
            .clickable(onClick = onClick).padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(6.dp)).background(MyColors.bgDeep)) {
            thumb?.let { Image(it, file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
        }
        Text(file.nameWithoutExtension, color = MyColors.textSecondary, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun Editor(file: File, model: AppStore, onClose: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { runCatching { ImageIO.read(file).toComposeImageBitmap() }.getOrNull() }
    }
    var marks by remember(file) { mutableStateOf(listOf<Annotation>()) }
    var tool by remember { mutableStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)) {
        ActionButton("Back", TablerIcons.ArrowLeft, onClose)
        SegmentedControl(
            listOf(TablerIcons.Square to "Rectangle", TablerIcons.ArrowUpRight to "Arrow"), tool, { tool = it },
        )
        ActionButton("Undo", TablerIcons.ArrowBackUp, { marks = marks.dropLast(1) }, enabled = marks.isNotEmpty())
        ActionButton("Clear", TablerIcons.Eraser, { marks = emptyList() }, enabled = marks.isNotEmpty())
        ActionButton(
            "Save copy", TablerIcons.DeviceFloppy,
            { model.saveAnnotatedImage(file, marks)?.let { onClose() } }, enabled = marks.isNotEmpty(), primary = true,
        )
        ActionButton("Copy", TablerIcons.Copy, { model.copyGalleryImage(file) })
        ActionButton("Delete", TablerIcons.Trash, { model.deleteGalleryImage(file); onClose() }, danger = true)
    }
    val bitmap = image ?: return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        var size by remember { mutableStateOf(IntSize.Zero) }
        var drag by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
        fun mark(a: Offset, b: Offset): Annotation? {
            if (size.width == 0 || size.height == 0) return null
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            val args = listOf(a.x / w, a.y / h, b.x / w, b.y / h).map { it.coerceIn(0f, 1f) }
            return if (tool == 0) Annotation.Rectangle(args[0], args[1], args[2], args[3])
            else Annotation.Arrow(args[0], args[1], args[2], args[3])
        }
        Box(
            Modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height).onSizeChanged { size = it }
                .pointerInput(tool) {
                    detectDragGestures(
                        onDragStart = { drag = it to it },
                        onDrag = { change, _ -> drag = drag?.copy(second = change.position) },
                        onDragEnd = {
                            drag?.let { (a, b) -> mark(a, b)?.let { marks = marks + it } }
                            drag = null
                        },
                        onDragCancel = { drag = null },
                    )
                }
        ) {
            Image(bitmap, file.name, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val live = drag?.let { (a, b) -> mark(a, b) }
                (marks + listOfNotNull(live)).forEach { drawMark(it, MyColors.fail) }
            }
        }
    }
}

private fun DrawScope.drawMark(mark: Annotation, color: androidx.compose.ui.graphics.Color) {
    val a = Offset(mark.x1 * size.width, mark.y1 * size.height)
    val b = Offset(mark.x2 * size.width, mark.y2 * size.height)
    val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    when (mark) {
        is Annotation.Rectangle -> drawRect(
            color, topLeft = Offset(minOf(a.x, b.x), minOf(a.y, b.y)),
            size = androidx.compose.ui.geometry.Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y)),
            style = stroke,
        )
        is Annotation.Arrow -> {
            drawLine(color, a, b, stroke.width, StrokeCap.Round)
            val angle = kotlin.math.atan2(b.y - a.y, b.x - a.x)
            val head = stroke.width * 5
            for (side in listOf(-0.5f, 0.5f)) {
                val end = Offset(b.x - head * kotlin.math.cos(angle + side), b.y - head * kotlin.math.sin(angle + side))
                drawLine(color, b, end, stroke.width, StrokeCap.Round)
            }
        }
    }
}

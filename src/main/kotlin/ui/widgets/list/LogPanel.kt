package ui.widgets.list

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBarToDown
import compose.icons.tablericons.Copy
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.Search
import compose.icons.tablericons.X
import kotlinx.coroutines.launch
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState
import ui.widgets.HelpText
import ui.widgets.Pill
import ui.widgets.RowIconButton
import utils.Clipboard
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/**
 * Terminal-style log viewer: a header with title, line count, search, copy and clear,
 * followed by a scrolling list that keeps following new lines while the user is at the bottom.
 * Clicking a line copies it, or what [lineCopyText] returns. [lineColor] colors each line, for example by log level,
 * and [lineMarked] gives a line a warning background.
 */
@Composable
fun LogPanel(
    title: String,
    icon: ImageVector,
    lines: List<String>,
    emptyText: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    emptyHint: String = "",
    lineColor: (String) -> Color = { MyColors.textPrimary },
    lineMarked: (String) -> Boolean = { false },
    lineCopyText: (lines: List<String>, line: String) -> String = { _, line -> line },
    status: @Composable RowScope.() -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    val panelFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val filtered = remember(lines, query) {
        if (query.isEmpty()) lines else lines.filter { it.contains(query, ignoreCase = true) }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var follow by remember { mutableStateOf(true) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }
            .collect { (scrolling, canScrollForward) -> if (scrolling) follow = !canScrollForward }
    }
    LaunchedEffect(filtered.size) {
        if (follow && filtered.isNotEmpty()) listState.scrollToItem(filtered.lastIndex)
    }

    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MyColors.bgDeep)
            .border(1.dp, MyColors.border, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    panelFocus.requestFocus()
                }
            }
            .focusRequester(panelFocus)
            .onPreviewKeyEvent {
                val isFind = it.type == KeyEventType.KeyDown && it.key == Key.F && (it.isCtrlPressed || it.isMetaPressed)
                if (isFind) searchFocus.requestFocus()
                isFind
            }
            .focusable()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(MyColors.bg2)
                .padding(start = 14.dp, end = 6.dp)
        ) {
            Icon(icon, null, tint = MyColors.accent, modifier = Modifier.size(16.dp))
            Text(
                title,
                color = MyColors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Pill(
                if (query.isEmpty()) "${lines.size} lines" else "${filtered.size} of ${lines.size}",
                MyColors.textSecondary
            )
            status()
            Spacer(Modifier.weight(1f))
            SearchBox(query, onChange = { query = it }, modifier = Modifier.width(220.dp), focusRequester = searchFocus)
            RowIconButton(
                TablerIcons.Copy,
                if (query.isEmpty()) "Copy all" else "Copy matching lines",
                { Clipboard.copyAllLogsToClipboard(Toolkit.getDefaultToolkit().systemClipboard, filtered) },
                enabled = filtered.isNotEmpty()
            )
            RowIconButton(TablerIcons.Eraser, "Clear", onClear, enabled = lines.isNotEmpty())
        }
        Box(Modifier.height(1.dp).fillMaxWidth().background(MyColors.border))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                lines.isEmpty() -> EmptyState(icon, emptyText, emptyHint, Modifier.align(Alignment.Center))
                filtered.isEmpty() -> EmptyState(
                    TablerIcons.Search, "No lines match \"$query\"", "", Modifier.align(Alignment.Center)
                )

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        itemsIndexed(filtered, key = { index, _ -> index }) { _, line -> LogLine(line, query, lineColor(line), lineMarked(line)) { lineCopyText(lines, line) } }
                    }
                    VerticalScrollbar(
                        modifier = Modifier.align(Alignment.CenterEnd).padding(vertical = 4.dp, horizontal = 2.dp),
                        adapter = rememberScrollbarAdapter(listState)
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !follow && filtered.isNotEmpty(),
                enter = fadeIn(Motion.fast()),
                exit = fadeOut(Motion.fast()),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 12.dp)
            ) {
                JumpToLatest {
                    follow = true
                    scope.launch { listState.scrollToItem(filtered.lastIndex) }
                }
            }
        }
    }
}

private val logTextStyle
    get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)

@Composable
private fun LogLine(line: String, query: String, color: Color, marked: Boolean, copyText: () -> String) {
    val hover = rememberHoverState()
    val bg by animateColorAsState(
        when {
            hover.isHovered -> MyColors.bgHover
            marked -> MyColors.fail.copy(alpha = 0.18f)
            else -> Color.Transparent
        },
        Motion.fast()
    )
    SelectionContainer {
        Text(
            text = highlight(line, query),
            style = logTextStyle,
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(bg)
                .hover(hover)
                .clickable { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(copyText()), null) }
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun highlight(line: String, query: String): AnnotatedString {
    if (query.isEmpty()) return AnnotatedString(line)
    val style = SpanStyle(background = MyColors.warn.copy(alpha = 0.3f), fontWeight = FontWeight.Bold)
    return buildAnnotatedString {
        var start = 0
        while (true) {
            val index = line.indexOf(query, start, ignoreCase = true)
            if (index < 0) break
            append(line.substring(start, index))
            withStyle(style) { append(line.substring(index, index + query.length)) }
            start = index + query.length
        }
        append(line.substring(start))
    }
}

/** Compact search input with a leading icon and a clear button. */
@Composable
fun SearchBox(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
    focusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(30.dp)
            .clip(shape)
            .background(MyColors.bg)
            .border(1.dp, if (value.isEmpty()) MyColors.border else MyColors.accent.copy(alpha = 0.6f), shape)
            .padding(start = 8.dp, end = 4.dp)
    ) {
        Icon(TablerIcons.Search, null, tint = MyColors.textMuted, modifier = Modifier.size(14.dp))
        Box(Modifier.weight(1f).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, color = MyColors.textMuted, fontSize = 12.sp, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = MyColors.textPrimary, fontSize = 12.sp),
                cursorBrush = SolidColor(MyColors.accent),
                modifier = Modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                TablerIcons.X, "Clear search",
                tint = MyColors.textSecondary,
                modifier = Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).clickable { onChange("") }.padding(2.dp)
            )
        }
    }
}

@Composable
private fun EmptyState(icon: ImageVector, text: String, hint: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(24.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MyColors.accentSoft)
        ) {
            Icon(icon, null, tint = MyColors.accent, modifier = Modifier.size(22.dp))
        }
        Text(
            text,
            color = MyColors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 10.dp)
        )
        if (hint.isNotEmpty()) HelpText(hint, Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun JumpToLatest(onClick: () -> Unit) {
    val hover = rememberHoverState()
    val shape = RoundedCornerShape(Dimensions.pillCornerRadius)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(if (hover.isHovered) MyColors.accent.copy(alpha = 0.85f) else MyColors.accent)
            .hover(hover)
            .bounceClick(onClick, true, 0.9f)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(TablerIcons.ArrowBarToDown, null, tint = MyColors.onAccent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            "Jump to latest",
            color = MyColors.onAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

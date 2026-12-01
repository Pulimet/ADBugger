package ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.TextFieldX
import model.PaletteItem

/** Ctrl/Cmd+K overlay: type to filter pages, built-in actions, macros and custom buttons, Enter runs the selected one. */
@Composable
fun CommandPalette(model: AppStore = koinInject()) {
    var query by remember { mutableStateOf(TextFieldValue("")) }
    var selected by remember { mutableStateOf(0) }
    val items = remember { model.paletteItems() }
    val results = remember(query.text) { PaletteItem.search(items, query.text) }
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(selected) { if (results.isNotEmpty()) list.animateScrollToItem(selected.coerceIn(0, results.lastIndex)) }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { model.closePalette() },
        contentAlignment = Alignment.TopCenter,
    ) {
        val shape = RoundedCornerShape(Dimensions.controlCornerRadius + 4.dp)
        Column(
            Modifier.padding(top = 80.dp).width(560.dp).clip(shape).background(MyColors.surfaceRaised)
                .border(1.dp, MyColors.borderStrong, shape).padding(12.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            TextFieldX(
                query,
                { query = it; selected = 0 },
                Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { selected = (selected + 1).coerceAtMost(results.lastIndex.coerceAtLeast(0)); true }
                        Key.DirectionUp -> { selected = (selected - 1).coerceAtLeast(0); true }
                        Key.Enter, Key.NumPadEnter -> { results.getOrNull(selected)?.let(model::runPaletteItem); true }
                        Key.Escape -> { model.closePalette(); true }
                        else -> false
                    }
                },
                label = "Search pages, actions, macros and buttons",
            )
            LazyColumn(state = list, modifier = Modifier.padding(top = 8.dp).heightIn(max = 360.dp)) {
                itemsIndexed(results, key = { i, item -> "$i${item.title}" }) { i, item ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimensions.controlCornerRadius))
                            .background(if (i == selected) MyColors.bgSelected else Color.Transparent)
                            .clickable { model.runPaletteItem(item) }.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.title, color = MyColors.textPrimary, fontSize = Dimensions.helpFontSize, modifier = Modifier.weight(1f))
                        Text(item.group, color = MyColors.textMuted, fontSize = Dimensions.helpFontSize)
                    }
                }
            }
            if (results.isEmpty()) Text("No matches", color = MyColors.textMuted, fontSize = Dimensions.helpFontSize, modifier = Modifier.padding(8.dp))
        }
    }
}

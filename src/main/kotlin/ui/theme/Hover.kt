package ui.theme

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon

/** Remembers an interaction source and exposes whether it is hovered. */
class HoverState(val source: MutableInteractionSource, private val hovered: State<Boolean>) {
    val isHovered: Boolean get() = hovered.value
}

@Composable
fun rememberHoverState(): HoverState {
    val source = remember { MutableInteractionSource() }
    val hovered = source.collectIsHoveredAsState()
    return remember(source) { HoverState(source, hovered) }
}

fun Modifier.hover(state: HoverState, enabled: Boolean = true): Modifier =
    this.hoverable(state.source, enabled).then(
        if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier
    )

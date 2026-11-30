package ui.widgets.tabs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import ui.theme.Motion
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pref.preference

@Composable
fun Tabs(
    tabLabels: List<String>,
    saveSelectedTabKey: String = "",
    showTabs: Boolean = true,
    content: @Composable (Int) -> Unit = {},
) {
    var selectedIndex by remember { mutableStateOf(0) }

    var selectedTabPref: Int by preference(saveSelectedTabKey, 0)
    LaunchedEffect(saveSelectedTabKey) {
        if (saveSelectedTabKey.isNotEmpty()) {
            selectedIndex = selectedTabPref
        }
    }

    Column {
        TabsLabels(tabLabels, selectedIndex, showTabs) {
            selectedIndex = it
            if (saveSelectedTabKey.isNotEmpty()) {
                selectedTabPref = it
            }
        }
        AnimatedContent(
            targetState = selectedIndex,
            modifier = Modifier.fillMaxSize().padding(top = if (showTabs) 12.dp else 0.dp),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (fadeIn(tween(Motion.MEDIUM, easing = Motion.emphasized)) +
                        slideInHorizontally(tween(Motion.SLOW, easing = Motion.emphasized)) { dir * it / 20 })
                    .togetherWith(fadeOut(tween(Motion.FAST)))
            },
            label = "tabs",
        ) { index ->
            Box(modifier = Modifier.fillMaxSize()) {
                content(index)
            }
        }
    }
}


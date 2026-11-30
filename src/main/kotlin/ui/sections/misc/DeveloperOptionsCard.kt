package ui.sections.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.Code
import compose.icons.tablericons.X
import model.AnimationScale
import model.DeveloperOption
import store.AppStore
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.ListRowCard
import ui.widgets.SectionCard
import ui.widgets.SubHeader

@Composable
fun DeveloperOptionsCard(model: AppStore, modifier: Modifier = Modifier) {
    SectionCard(
        title = "Developer options",
        icon = TablerIcons.Code,
        description = "Debug overlays and settings, applied to the selected targets (or all when none is selected).",
        modifier = modifier,
    ) {
        DeveloperOption.entries.forEach { option ->
            ListRowCard(
                title = option.title,
                subtitle = option.description,
                modifier = Modifier.padding(bottom = 6.dp),
                trailing = {
                    ActionButton("On", TablerIcons.Check, { model.setDeveloperOption(option, true) }, primary = true)
                    ActionButton(
                        "Off", TablerIcons.X, { model.setDeveloperOption(option, false) },
                        modifier = Modifier.padding(start = 6.dp, end = 6.dp)
                    )
                },
            )
        }
        SubHeader("Animation scale", modifier = Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimationScale.presets.forEach { scale ->
                ActionButton(AnimationScale.label(scale), null, { model.setAnimationScale(scale) })
            }
        }
        HelpText("Sets the window, transition and animator scales together. Off makes UI tests faster and steadier.")
    }
}

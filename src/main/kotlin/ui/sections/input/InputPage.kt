package ui.sections.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceGamepad
import ui.widgets.SectionCard
import ui.widgets.SubHeader

@Composable
fun InputPage(modifier: Modifier = Modifier) {
    Row(modifier = modifier.padding(top = 8.dp)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
        ) {
            InputCustom()
            InputTouch()
            SectionCard(
                title = "On-screen keys",
                icon = TablerIcons.DeviceGamepad,
                description = "Each button sends one key press to the selected targets. " +
                    "To type with your computer keyboard instead, turn on Input in the top bar.",
                modifier = Modifier.fillMaxWidth()
            ) {
                SubHeader("Letters", modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                InputLetters()
                Row(modifier = Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        SubHeader("Numbers", modifier = Modifier.padding(bottom = 6.dp))
                        InputNumbers()
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        SubHeader("Arrows (D-pad)", modifier = Modifier.padding(bottom = 6.dp))
                        InputArrows()
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        InputPhone(Modifier.width(250.dp))
    }
}

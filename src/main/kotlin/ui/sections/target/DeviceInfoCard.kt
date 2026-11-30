package ui.sections.target

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceMobile
import compose.icons.tablericons.Refresh
import model.DeviceInfo
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.HelpText
import ui.widgets.RowIconButton
import ui.widgets.SectionCard

/** Summary of the first selected device (or the first connected one when none is selected). */
@Composable
fun DeviceInfoCard(
    serial: String,
    info: DeviceInfo?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(serial) { if (info == null) onRefresh() }
    SectionCard(
        title = "Device info",
        icon = TablerIcons.DeviceMobile,
        description = serial,
        modifier = modifier,
        trailing = { RowIconButton(TablerIcons.Refresh, "Refresh device info", onRefresh) },
    ) {
        val rows = info?.rows().orEmpty()
        if (rows.isEmpty()) {
            HelpText(if (info == null) "Reading the device..." else "The device did not report any details.")
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimensions.cardPadding),
                verticalArrangement = Arrangement.spacedBy(Dimensions.cardPadding / 2),
            ) {
                rows.forEach { (label, value) ->
                    Column {
                        Text(label, color = MyColors.textMuted, fontSize = 11.sp)
                        Text(value, color = MyColors.textPrimary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

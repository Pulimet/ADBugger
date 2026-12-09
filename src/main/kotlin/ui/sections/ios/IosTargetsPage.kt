package ui.sections.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconToggleButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.EvaIcons
import compose.icons.evaicons.Outline
import compose.icons.evaicons.outline.CheckmarkCircle2
import compose.icons.evaicons.outline.RadioButtonOff
import compose.icons.evaicons.outline.RadioButtonOn
import model.ios.IosConnection
import model.ios.IosTarget
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.ios_all_targets
import net.alexandroid.adbugger.adbugger.generated.resources.ios_kind_device
import net.alexandroid.adbugger.adbugger.generated.resources.ios_kind_simulator
import net.alexandroid.adbugger.adbugger.generated.resources.ios_no_targets
import net.alexandroid.adbugger.adbugger.generated.resources.ios_wifi
import net.alexandroid.adbugger.adbugger.generated.resources.target_btn_refresh_list
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.sections.target.DeviceInfoCard
import ui.sections.target.ProfilesCard
import ui.theme.Dimensions
import ui.theme.MyColors
import ui.widgets.CardX
import ui.widgets.LoadingSpinner
import ui.widgets.Pill
import ui.widgets.buttons.BtnWithText

@Composable
fun IosTargetsPage(modifier: Modifier = Modifier, model: AppStore = koinInject()) {
    val ios = model.state.ios
    CardX(modifier = modifier) {
        Column(modifier = Modifier.padding(Dimensions.cardPadding)) {
            if (ios.isLoadingTargets) {
                LoadingSpinner(Modifier.padding(Dimensions.spinnerPadding).fillMaxSize())
                return@Column
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Dimensions.pageCornerRadius))
                    .background(MyColors.bg).padding(vertical = 8.dp),
            ) {
                IosTargetRow(
                    title = stringResource(Res.string.ios_all_targets),
                    tag = null,
                    isSelected = ios.selected.isEmpty(),
                    isMulti = false,
                    onClick = { model.onIosTargetClick(null, true) },
                    modifier = Modifier.weight(1f),
                )
                BtnWithText(
                    icon = Icons.Rounded.Refresh,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    enabled = true,
                    onClick = { model.refreshIosTargets() },
                    description = stringResource(Res.string.target_btn_refresh_list),
                    width = 120.dp,
                )
            }
            if (ios.targets.isEmpty()) {
                Text(
                    stringResource(Res.string.ios_no_targets),
                    color = MyColors.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(Dimensions.cardPadding),
                )
            }
            LazyColumn(Modifier.weight(1f)) {
                items(ios.targets, key = { it.udid }) { target ->
                    val isSelected = target.udid in ios.selected
                    IosTargetRow(
                        title = target.title(),
                        tag = target,
                        isSelected = isSelected,
                        isMulti = ios.selected.size > 1,
                        onClick = { model.onIosTargetClick(target.udid, !isSelected) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!target.isSimulator) IosWdaControls(target, Modifier.fillMaxWidth().padding(start = 48.dp, bottom = 8.dp))
                }
            }
            ProfilesCard(
                profiles = ios.profiles,
                active = model.activeIosProfile,
                hasSelection = ios.selected.isNotEmpty(),
                onSave = model::saveIosProfile,
                onApply = model::applyIosProfile,
                onDelete = model::deleteIosProfile,
                modifier = Modifier.padding(top = Dimensions.cardPadding),
            )
            model.infoIosTarget?.let { target ->
                DeviceInfoCard(
                    serial = target.udid,
                    rows = ios.info[target.udid]?.summary,
                    onRefresh = { model.loadIosInfo(target) },
                    modifier = Modifier.padding(top = Dimensions.cardPadding),
                )
            }
        }
    }
}

private fun IosTarget.title() = listOf(name, osVersion).filter { it.isNotEmpty() }.joinToString(" - ")

@Composable
private fun IosTargetRow(
    title: String,
    tag: IosTarget?,
    isSelected: Boolean,
    isMulti: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.clickable(onClick = onClick)) {
        IconToggleButton(checked = isSelected, onCheckedChange = { onClick() }) {
            val selectedVector = if (isMulti) EvaIcons.Outline.CheckmarkCircle2 else EvaIcons.Outline.RadioButtonOn
            Icon(
                imageVector = if (isSelected) selectedVector else EvaIcons.Outline.RadioButtonOff,
                contentDescription = null,
                tint = if (isSelected) MyColors.radioButtonSelected else MyColors.radioButtonUnselected,
            )
        }
        Text(
            text = title,
            color = MyColors.textPrimary,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 6.dp).weight(1f),
        )
        if (tag != null) {
            if (tag.connection == IosConnection.NETWORK) {
                Pill(stringResource(Res.string.ios_wifi), MyColors.warn)
            }
            Pill(
                stringResource(if (tag.isSimulator) Res.string.ios_kind_simulator else Res.string.ios_kind_device),
                if (tag.isSimulator) MyColors.accent else MyColors.ok,
            )
        }
    }
}

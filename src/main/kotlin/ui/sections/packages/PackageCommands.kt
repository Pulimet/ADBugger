package ui.sections.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Check
import compose.icons.tablericons.Download
import compose.icons.tablericons.Eraser
import compose.icons.tablericons.Folder
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Apps
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.RotateClockwise
import compose.icons.tablericons.Trash
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.apk_path
import net.alexandroid.adbugger.adbugger.generated.resources.clear_ata
import net.alexandroid.adbugger.adbugger.generated.resources.clear_restart
import net.alexandroid.adbugger.adbugger.generated.resources.close
import net.alexandroid.adbugger.adbugger.generated.resources.install
import net.alexandroid.adbugger.adbugger.generated.resources.open
import net.alexandroid.adbugger.adbugger.generated.resources.restart
import net.alexandroid.adbugger.adbugger.generated.resources.uninstall
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.MyColors
import ui.widgets.ActionButton
import ui.widgets.HelpText

/**
 * Package actions column shown next to every Packages tab. Scrolls when the window is short.
 */
@Composable
fun PackageCommands(
    modifier: Modifier = Modifier,
    model: AppStore = koinInject()
) {
    val state = model.state
    val isPackageSelected = state.selectedPackage != AppStore.PACKAGE_NONE
    val isDeviceSelected = state.selectedTargetsList.isNotEmpty()
    val btn = Modifier.fillMaxWidth()
    var confirm by remember { mutableStateOf<StateConfirm?>(null) }
    var showComponents by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .width(156.dp)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        GroupLabel("Selected package")
        Text(
            text = if (isPackageSelected) state.selectedPackage else "None",
            color = if (isPackageSelected) MyColors.accent else MyColors.textMuted,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!isPackageSelected) {
            HelpText("Pick a package in any tab to enable the actions below.")
        }

        GroupLabel("App")
        ActionButton(stringResource(Res.string.open), TablerIcons.PlayerPlay, { model.onOpenClick() }, btn, isPackageSelected, primary = true)
        ActionButton(stringResource(Res.string.close), TablerIcons.PlayerStop, { model.onCloseClick() }, btn, isPackageSelected)
        ActionButton(stringResource(Res.string.restart), TablerIcons.Refresh, { model.onRestartClick() }, btn, isPackageSelected)

        GroupLabel("Data")
        ActionButton(stringResource(Res.string.clear_ata), TablerIcons.Eraser, { model.onClearDataClick() }, btn, isPackageSelected)
        ActionButton(stringResource(Res.string.clear_restart), TablerIcons.RotateClockwise, { model.onClearAndRestartClick() }, btn, isPackageSelected)

        GroupLabel("APK")
        ActionButton(stringResource(Res.string.install), TablerIcons.Download, { model.openFilePicker() }, btn)
        ActionButton(stringResource(Res.string.apk_path), TablerIcons.Folder, { model.onApkPath() }, btn, isPackageSelected && isDeviceSelected)
        ActionButton(stringResource(Res.string.uninstall), TablerIcons.Trash, { model.onUninstallClick() }, btn, isPackageSelected, danger = true)

        GroupLabel("State")
        ActionButton("Disable", TablerIcons.Ban, { model.onDisablePackageClick() }, btn, isPackageSelected)
        ActionButton("Enable", TablerIcons.Check, { model.onEnablePackageClick() }, btn, isPackageSelected)
        ActionButton("Remove (user 0)", TablerIcons.Trash, { confirm = StateConfirm.RemoveForUser }, btn, isPackageSelected, danger = true)
        ActionButton("Restore", TablerIcons.ArrowBackUp, { model.onRestorePackageClick() }, btn, isPackageSelected)
        HelpText("Remove keeps the APK on the system partition. Restore brings it back. Use the -u and -d list filters to find removed or disabled apps.")

        GroupLabel("Components")
        ActionButton("Components...", TablerIcons.Apps, { showComponents = true }, btn, isPackageSelected && isDeviceSelected)

        GroupLabel("Background apps")
        ActionButton("Stop all 3rd party", TablerIcons.PlayerStop, { model.stopThirdPartyApps() }, btn, isDeviceSelected, danger = true)
        ActionButton("Kill cached", TablerIcons.Eraser, { model.killBackgroundProcesses() }, btn, isDeviceSelected)
        val kept = state.selectedPackage in state.stopKeepList
        ActionButton(if (kept) "Remove from keep list" else "Keep when stopping", TablerIcons.Check, { model.toggleStopKeep(state.selectedPackage) }, btn, isPackageSelected)
        HelpText("Stop all skips your favorites and the keep list (${state.stopKeepList.size}). Also in the command palette and tray.")

        GroupLabel("Play Store")
        ActionButton("Block updates", TablerIcons.Ban, { confirm = StateConfirm.BlockPlayStore }, btn, isDeviceSelected, danger = true)
        ActionButton("Unblock", TablerIcons.Check, { model.onPlayStoreUpdatesBlocked(false) }, btn, isDeviceSelected)
        HelpText("Disables com.android.vending for user 0. This stops the Play Store entirely, not only auto-updates.")
    }

    if (showComponents) ComponentsDialog(model) { showComponents = false }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(action.title) },
            text = { Text(action.message(state.selectedPackage)) },
            confirmButton = {
                TextButton(onClick = {
                    when (action) {
                        StateConfirm.RemoveForUser -> model.onUninstallForUserClick()
                        StateConfirm.BlockPlayStore -> model.onPlayStoreUpdatesBlocked(true)
                    }
                    confirm = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

private enum class StateConfirm(val title: String) {
    RemoveForUser("Remove for user 0?"),
    BlockPlayStore("Block Play Store?");

    fun message(pkg: String) = when (this) {
        RemoveForUser -> "Runs pm uninstall --user 0 on $pkg. The app can be restored with Restore."
        BlockPlayStore -> "This disables the Play Store for user 0, so no app can be installed or updated from it until you unblock."
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text.uppercase(),
        color = MyColors.textMuted,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 6.dp)
    )
}

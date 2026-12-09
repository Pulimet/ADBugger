package ui.navigation.sidebar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.FontAwesomeIcons
import compose.icons.Octicons
import compose.icons.TablerIcons
import compose.icons.tablericons.Keyboard
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Keyboard
import compose.icons.fontawesomeicons.solid.Cat
import compose.icons.octicons.Package24
import compose.icons.tablericons.ArrowsRightLeft
import compose.icons.tablericons.Braces
import compose.icons.tablericons.BrandAndroid
import compose.icons.tablericons.BrandApple
import model.Platform
import compose.icons.tablericons.ChevronsLeft
import compose.icons.tablericons.ChevronsRight
import compose.icons.tablericons.FileInfo
import compose.icons.tablericons.Home
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Terminal
import compose.icons.tablericons.Terminal2
import compose.icons.tablericons.Notes
import compose.icons.tablericons.Activity
import compose.icons.tablericons.Lock
import compose.icons.tablericons.AdjustmentsHorizontal
import compose.icons.tablericons.Folder
import compose.icons.tablericons.Photo
import compose.icons.tablericons.Resize
import compose.icons.tablericons.Ruler
import compose.icons.tablericons.Settings
import compose.icons.tablericons.SettingsAutomation
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.side_collapse
import net.alexandroid.adbugger.adbugger.generated.resources.side_device
import net.alexandroid.adbugger.adbugger.generated.resources.side_device_controls
import net.alexandroid.adbugger.adbugger.generated.resources.side_logs
import net.alexandroid.adbugger.adbugger.generated.resources.side_ports
import net.alexandroid.adbugger.adbugger.generated.resources.side_apps
import net.alexandroid.adbugger.adbugger.generated.resources.side_simulators
import net.alexandroid.adbugger.adbugger.generated.resources.side_section_apps
import net.alexandroid.adbugger.adbugger.generated.resources.side_section_connect
import net.alexandroid.adbugger.adbugger.generated.resources.side_section_diagnose
import net.alexandroid.adbugger.adbugger.generated.resources.side_section_interact
import net.alexandroid.adbugger.adbugger.generated.resources.side_emulators
import net.alexandroid.adbugger.adbugger.generated.resources.side_expand
import net.alexandroid.adbugger.adbugger.generated.resources.side_files
import net.alexandroid.adbugger.adbugger.generated.resources.side_gallery
import net.alexandroid.adbugger.adbugger.generated.resources.side_performance
import net.alexandroid.adbugger.adbugger.generated.resources.side_keyboard
import net.alexandroid.adbugger.adbugger.generated.resources.side_macros
import net.alexandroid.adbugger.adbugger.generated.resources.side_custom_buttons
import net.alexandroid.adbugger.adbugger.generated.resources.side_packages
import net.alexandroid.adbugger.adbugger.generated.resources.side_permissions
import net.alexandroid.adbugger.adbugger.generated.resources.side_shell
import net.alexandroid.adbugger.adbugger.generated.resources.side_section_device
import net.alexandroid.adbugger.adbugger.generated.resources.side_settings
import net.alexandroid.adbugger.adbugger.generated.resources.side_targets
import net.alexandroid.adbugger.adbugger.generated.resources.side_version
import net.alexandroid.adbugger.adbugger.generated.resources.side_welcome
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import pref.preference
import store.AppStore
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors

enum class MenuItemId {
    WELCOME, DEVICES, EMULATORS, PORTS, PACKAGES, PERMISSIONS, PROPS, DEVICE_CONTROLS,
    KEYBOARD, SHELL, MACROS, CUSTOM_BUTTONS, LOGS, PERFORMANCE, GALLERY, FILES, SETTINGS;

    fun supportedOn(platform: Platform) = platform == Platform.ANDROID || this in IosPages.enabled

    companion object {
        fun fromName(name: String): MenuItemId = entries.firstOrNull { it.name == name } ?: WELCOME
    }
}

private data class NavItem(
    val id: MenuItemId,
    val icon: ImageVector,
    val title: StringResource,
    val iosIcon: ImageVector = icon,
    val iosTitle: StringResource = title,
) {
    fun icon(platform: Platform) = if (platform == Platform.IOS) iosIcon else icon
    fun title(platform: Platform) = if (platform == Platform.IOS) iosTitle else title
}
private data class NavSection(val title: StringResource?, val items: List<NavItem>)

private val sections = listOf(
    NavSection(
        null, listOf(
            NavItem(MenuItemId.WELCOME, TablerIcons.Home, Res.string.side_welcome),
        )
    ),
    NavSection(
        Res.string.side_section_connect, listOf(
            NavItem(MenuItemId.DEVICES, TablerIcons.SettingsAutomation, Res.string.side_targets),
            NavItem(
                MenuItemId.EMULATORS, TablerIcons.BrandAndroid, Res.string.side_emulators,
                iosIcon = TablerIcons.BrandApple, iosTitle = Res.string.side_simulators,
            ),
            NavItem(MenuItemId.PORTS, TablerIcons.ArrowsRightLeft, Res.string.side_ports),
        )
    ),
    NavSection(
        Res.string.side_section_apps, listOf(
            NavItem(MenuItemId.PACKAGES, Octicons.Package24, Res.string.side_packages, iosTitle = Res.string.side_apps),
            NavItem(MenuItemId.PERMISSIONS, TablerIcons.Lock, Res.string.side_permissions),
        )
    ),
    NavSection(
        Res.string.side_section_device, listOf(
            NavItem(MenuItemId.PROPS, TablerIcons.FileInfo, Res.string.side_device),
            NavItem(MenuItemId.DEVICE_CONTROLS, TablerIcons.AdjustmentsHorizontal, Res.string.side_device_controls),
        )
    ),
    NavSection(
        Res.string.side_section_interact, listOf(
            NavItem(MenuItemId.KEYBOARD, FontAwesomeIcons.Regular.Keyboard, Res.string.side_keyboard),
            NavItem(MenuItemId.SHELL, TablerIcons.Terminal2, Res.string.side_shell),
            NavItem(MenuItemId.MACROS, TablerIcons.PlayerPlay, Res.string.side_macros),
            NavItem(MenuItemId.CUSTOM_BUTTONS, TablerIcons.Terminal, Res.string.side_custom_buttons),
        )
    ),
    NavSection(
        Res.string.side_section_diagnose, listOf(
            NavItem(MenuItemId.LOGS, FontAwesomeIcons.Solid.Cat, Res.string.side_logs),
            NavItem(MenuItemId.PERFORMANCE, TablerIcons.Activity, Res.string.side_performance),
            NavItem(MenuItemId.GALLERY, TablerIcons.Photo, Res.string.side_gallery),
            NavItem(MenuItemId.FILES, TablerIcons.Folder, Res.string.side_files),
        )
    ),
    NavSection(
        null, listOf(
            NavItem(MenuItemId.SETTINGS, TablerIcons.Settings, Res.string.side_settings),
        )
    ),
)

@Composable
fun SideBar(
    model: AppStore = koinInject(),
    modifier: Modifier = Modifier.fillMaxHeight()
) {
    val stateVertical = rememberScrollState(0)
    var isBarCollapsed: Boolean by preference("isSideBarCollapsed", false)
    var isBarClosedState by remember { mutableStateOf(isBarCollapsed) }

    fun toggleBar() {
        isBarCollapsed = !isBarCollapsed
        isBarClosedState = isBarCollapsed
    }

    var selectedName: String by preference("SideMenuSelectedPage", MenuItemId.WELCOME.name)
    var selected by remember { mutableStateOf(MenuItemId.fromName(selectedName)) }

    LaunchedEffect(Unit) {
        model.showPage(selected)
    }

    fun toggleState(menuItemId: MenuItemId) {
        selectedName = menuItemId.name
        selected = menuItemId
        model.showPage(menuItemId)
    }

    // Keep local selection in sync when pages are changed elsewhere (e.g. command palette / shortcuts)
    LaunchedEffect(model.state.menuItemSelected) {
        selected = model.state.menuItemSelected
        selectedName = selected.name
    }

    val width by animateDpAsState(
        if (isBarClosedState) Dimensions.sideBarWidthCollapsed else Dimensions.sideBarWidth,
        Motion.medium()
    )
    val platform = model.state.platform
    val itemOffsets = remember { mutableStateMapOf<MenuItemId, Dp>() }
    val density = LocalDensity.current
    val indicatorY by animateDpAsState(itemOffsets[selected] ?: 0.dp, Motion.bouncy())

    Column(modifier = modifier.width(width).padding(bottom = 8.dp)) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(stateVertical)) {
            if (itemOffsets.containsKey(selected)) {
                SelectionIndicator(indicatorY)
            }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                sections.forEach { section ->
                    val items = section.items.filter { it.id.supportedOn(platform) }
                    if (items.isEmpty()) return@forEach
                    if (section.title != null) {
                        SectionHeader(stringResource(section.title), isBarClosedState)
                    } else {
                        Spacer(Modifier.height(8.dp))
                    }
                    items.forEach { item ->
                        SideBarItem(
                            toggle = item.id == selected,
                            icon = item.icon(platform),
                            title = stringResource(item.title(platform)),
                            onClick = { toggleState(item.id) },
                            collapsed = isBarClosedState,
                            modifier = Modifier.onPlaced {
                                itemOffsets[item.id] = with(density) { it.positionInParent().y.toDp() }
                            }
                        )
                    }
                }
            }
        }

        SideBarFooter(
            collapsed = isBarClosedState,
            version = stringResource(Res.string.side_version, model.version),
            onToggle = { toggleBar() },
        )
    }
}

@Composable
private fun SelectionIndicator(y: Dp) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    Box(
        modifier = Modifier
            .offset(y = y)
            .padding(horizontal = 10.dp)
            .fillMaxWidth()
            .height(Dimensions.sideBarItemHeight)
            .background(MyColors.bgSelected, shape)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(3.dp)
                .height(18.dp)
                .background(MyColors.accentGradient, RoundedCornerShape(2.dp))
        )
    }
}

@Composable
private fun SectionHeader(title: String, collapsed: Boolean) {
    Box(modifier = Modifier.fillMaxWidth().height(30.dp).padding(start = 12.dp, top = 12.dp)) {
        AnimatedVisibility(!collapsed, enter = fadeIn(Motion.medium()), exit = fadeOut(Motion.fast())) {
            Text(
                text = title.uppercase(),
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold,
                color = MyColors.textMuted,
                maxLines = 1,
            )
        }
        if (collapsed) {
            Box(
                modifier = Modifier.align(Alignment.Center).padding(end = 12.dp)
                    .width(16.dp).height(1.dp).background(MyColors.border)
            )
        }
    }
}

@Composable
private fun SideBarFooter(collapsed: Boolean, version: String, onToggle: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        AnimatedVisibility(!collapsed, enter = fadeIn(Motion.medium()), exit = fadeOut(Motion.fast())) {
            Text(
                text = version,
                fontSize = Dimensions.versionFontSize,
                textAlign = TextAlign.Center,
                color = MyColors.textMuted,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
        }
        Row {
            SideBarItem(
                icon = if (collapsed) TablerIcons.ChevronsRight else TablerIcons.ChevronsLeft,
                title = stringResource(if (collapsed) Res.string.side_expand else Res.string.side_collapse),
                toggle = false,
                onClick = onToggle,
                collapsed = collapsed,
            )
        }
    }
}

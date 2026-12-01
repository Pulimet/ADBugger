package ui.sections

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBackUp
import compose.icons.tablericons.AspectRatio
import compose.icons.tablericons.Check
import compose.icons.tablericons.Dimensions
import compose.icons.tablericons.Typography
import compose.icons.tablericons.ZoomIn
import org.koin.compose.koinInject
import store.AppStore
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState
import ui.widgets.ActionButton
import ui.widgets.HelpText
import ui.widgets.SectionCard
import ui.widgets.TextFieldX

private data class Preset(val title: String, val value: String)

private val fontPresets = listOf(
    Preset("Small", "0.85"),
    Preset("Default", "1.0"),
    Preset("Large", "1.15"),
    Preset("Largest", "1.3"),
    Preset("Huge", "1.5"),
    Preset("Max (Android 14+)", "2.0"),
)

private val densityPresets = listOf(
    Preset("hdpi", "240"),
    Preset("xhdpi", "320"),
    Preset("Pixel", "420"),
    Preset("xxhdpi", "480"),
    Preset("xxxhdpi", "640"),
)

private val sizePresets = listOf(
    Preset("HD phone", "720x1280"),
    Preset("Full HD phone", "1080x1920"),
    Preset("Tall phone", "1080x2400"),
    Preset("QHD phone", "1440x3120"),
    Preset("Tablet", "1600x2560"),
    Preset("Landscape tablet", "2048x1536"),
)

private val sizeRegex = Regex("^\\d{2,5}x\\d{2,5}$")

@Composable
fun ScalingPage(
    modifier: Modifier = Modifier,
    model: AppStore = koinInject(),
    header: @Composable () -> Unit = {},
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())
    ) {
        header()
        SectionCard(
            title = "Screen scaling",
            icon = TablerIcons.ZoomIn,
            description = "Test how your app looks with bigger text, another density or another screen size. " +
                    "Changes apply right away to the selected targets and stay until you reset them.",
            trailing = {
                ActionButton(
                    text = "Reset all",
                    icon = TablerIcons.ArrowBackUp,
                    onClick = {
                        model.scaleFontTo(1.0)
                        model.setDensity(0)
                        model.setSize("0")
                    },
                )
            },
        ) {}

        ScalingCard(
            title = "Font size",
            icon = TablerIcons.Typography,
            description = "Scales only text, like Settings > Display > Font size. Use it to check that text " +
                    "does not get cut off. Runs: settings put system font_scale <value>",
            presets = fontPresets,
            presetSuffix = "x",
            customLabel = "Custom scale, for example 1.2",
            isValid = { it.toDoubleOrNull()?.let { v -> v in 0.5..3.0 } == true },
            onApply = { model.scaleFontTo(it.toDouble()) },
            onReset = { model.scaleFontTo(1.0) },
        )
        ScalingCard(
            title = "Density (dpi)",
            icon = TablerIcons.Dimensions,
            description = "Scales everything: text, icons and layouts. A higher dpi makes the UI larger and shows " +
                    "less content, like Display size in Settings. Runs: wm density <value>",
            presets = densityPresets,
            presetSuffix = " dpi",
            customLabel = "Custom dpi, for example 360",
            isValid = { it.toIntOrNull()?.let { v -> v in 72..1000 } == true },
            onApply = { model.setDensity(it.toInt()) },
            onReset = { model.setDensity(0) },
        )
        ScalingCard(
            title = "Screen resolution",
            icon = TablerIcons.AspectRatio,
            description = "Pretends the screen has another resolution in pixels, width x height. Use it to check " +
                    "small phones or tablet layouts on the device you have. Runs: wm size <width>x<height>",
            presets = sizePresets,
            presetSuffix = "",
            customLabel = "Custom size, for example 1080x2340",
            isValid = { sizeRegex.matches(it) },
            onApply = { model.setSize(it) },
            onReset = { model.setSize("0") },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScalingCard(
    title: String,
    icon: ImageVector,
    description: String,
    presets: List<Preset>,
    presetSuffix: String,
    customLabel: String,
    isValid: (String) -> Boolean,
    onApply: (String) -> Unit,
    onReset: () -> Unit,
) {
    var custom by remember { mutableStateOf(TextFieldValue("")) }
    val value = custom.text.trim()
    val valid = isValid(value)

    SectionCard(
        title = title,
        icon = icon,
        description = description,
        trailing = { ActionButton(text = "Reset to default", icon = TablerIcons.ArrowBackUp, onClick = onReset) },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { PresetTile(it.title, it.value + presetSuffix) { onApply(it.value) } }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            TextFieldX(
                value = custom,
                onValueChange = { custom = it },
                label = customLabel,
                modifier = Modifier.width(300.dp),
            )
            ActionButton(
                text = "Apply",
                icon = TablerIcons.Check,
                primary = true,
                enabled = valid,
                onClick = { onApply(value) },
            )
            if (value.isNotEmpty() && !valid) HelpText("Not a valid value", color = MyColors.fail)
        }
    }
}

@Composable
private fun PresetTile(title: String, value: String, onClick: () -> Unit) {
    val hover = rememberHoverState()
    val shape = RoundedCornerShape(10.dp)
    val bg by animateColorAsState(
        if (hover.isHovered) MyColors.accent.copy(alpha = 0.14f) else MyColors.surfaceRaised,
        Motion.fast()
    )
    val border by animateColorAsState(
        if (hover.isHovered) MyColors.accent.copy(alpha = 0.5f) else MyColors.border,
        Motion.fast()
    )
    Column(
        modifier = Modifier
            .width(150.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .hover(hover, true)
            .bounceClick(onClick, true, 0.95f)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            title,
            color = if (hover.isHovered) MyColors.accent else MyColors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Text(value, color = MyColors.textMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}

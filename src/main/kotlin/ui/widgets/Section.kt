package ui.widgets

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import org.koin.compose.koinInject
import store.AppStore
import ui.navigation.sidebar.MenuItemId
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ui.theme.Dimensions
import ui.theme.Motion
import ui.theme.MyColors
import ui.theme.bounceClick
import ui.theme.hover
import ui.theme.rememberHoverState

/**
 * Bordered card with an icon, a title, an optional explanation and optional trailing actions.
 */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    description: String = "",
    badge: String = "",
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius + 2.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(MyColors.bg)
            .border(1.dp, MyColors.border, shape)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (icon != null) {
                IconBadge(icon)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = Dimensions.sectionTitleFontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = MyColors.textPrimary,
                    )
                    if (badge.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Pill(badge)
                    }
                }
                if (description.isNotEmpty()) {
                    HelpText(description, Modifier.padding(top = 2.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
        // Floating field labels sit above their box and would otherwise touch the description
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** Small rounded icon container tinted with the accent color. */
@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = MyColors.accent) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(32.dp)
            .clip(RoundedCornerShape(Dimensions.controlCornerRadius))
            .background(MyColors.accentSoft)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** Muted explanatory text. */
@Composable
fun HelpText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MyColors.textMuted,
    links: Map<String, MenuItemId> = emptyMap(),
    model: AppStore = koinInject(),
) {
    val linkStyle = TextLinkStyles(SpanStyle(color = MyColors.accent, textDecoration = TextDecoration.Underline))
    val content = remember(text, links) {
        buildAnnotatedString {
            append(text)
            // [links] maps a phrase in [text] to the page it opens
            links.forEach { (phrase, page) ->
                val start = text.indexOf(phrase)
                if (start >= 0) {
                    addLink(
                        LinkAnnotation.Clickable("page_${page.name}", linkStyle) { model.showPage(page) },
                        start,
                        start + phrase.length,
                    )
                }
            }
        }
    }
    Text(
        text = content,
        fontSize = Dimensions.helpFontSize,
        lineHeight = 16.sp,
        color = color,
        modifier = modifier,
    )
}

/** Small rounded label, for example "Android 11+". */
@Composable
fun Pill(text: String, color: Color = MyColors.accent) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(Dimensions.pillCornerRadius))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** Numbered step indicator followed by a description. */
@Composable
fun StepRow(number: Int, text: String, modifier: Modifier = Modifier, links: Map<String, MenuItemId> = emptyMap()) {
    Row(verticalAlignment = Alignment.Top, modifier = modifier.padding(vertical = 2.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(18.dp).clip(CircleShape).background(MyColors.accentSoft)
        ) {
            Text("$number", fontSize = 10.sp, color = MyColors.accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        HelpText(text, color = MyColors.textSecondary, links = links)
    }
}

/**
 * Horizontal button with an icon and a label. [primary] uses the accent fill.
 */
@Composable
fun ActionButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    danger: Boolean = false,
) {
    val hover = rememberHoverState()
    val hovered = enabled && hover.isHovered
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    val baseColor = when {
        danger -> MyColors.fail
        else -> MyColors.accent
    }
    val bg by animateColorAsState(
        when {
            primary && hovered -> baseColor.copy(alpha = 0.85f)
            primary -> baseColor
            hovered -> baseColor.copy(alpha = 0.14f)
            else -> MyColors.surfaceRaised
        },
        Motion.fast()
    )
    val fg by animateColorAsState(
        when {
            primary -> MyColors.onAccent
            hovered -> baseColor
            danger -> MyColors.fail
            else -> MyColors.textPrimary
        },
        Motion.fast()
    )
    val borderColor by animateColorAsState(
        when {
            primary -> Color.Transparent
            hovered -> baseColor.copy(alpha = 0.5f)
            else -> MyColors.border
        },
        Motion.fast()
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .hover(hover, enabled)
            .bounceClick(onClick, enabled, 0.9f)
            .padding(horizontal = 12.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Segmented control. Each option shows an icon and a label; the selected one is filled.
 */
@Composable
fun SegmentedControl(
    options: List<Pair<ImageVector, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    Row(
        modifier = modifier
            .clip(shape)
            .background(MyColors.surfaceRaised)
            .border(1.dp, MyColors.border, shape)
            .padding(3.dp)
    ) {
        options.forEachIndexed { index, (icon, label) ->
            val selected = index == selectedIndex
            val hover = rememberHoverState()
            val bg by animateColorAsState(
                when {
                    selected -> MyColors.accent
                    hover.isHovered -> MyColors.bgHover
                    else -> Color.Transparent
                },
                Motion.fast()
            )
            val fg = if (selected) MyColors.onAccent else MyColors.textSecondary
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(Dimensions.controlCornerRadius - 2.dp))
                    .background(bg)
                    .hover(hover)
                    .bounceClick({ onSelect(index) }, true, 0.95f)
                    .padding(horizontal = 12.dp)
            ) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** Compact icon button for actions inside list rows. */
@Composable
fun RowIconButton(icon: ImageVector, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    ui.widgets.buttons.BtnIcon(
        icon = icon,
        description = description,
        onClick = onClick,
        enabled = enabled,
        buttonSize = 30.dp,
        iconSize = 16.dp,
        tonal = false,
    )
}

/** A rounded list row with a leading icon, a title, an optional monospace subtitle and trailing actions. */
@Composable
fun ListRowCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String = "",
    selected: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) MyColors.bgSelected else MyColors.surfaceRaised)
            .border(1.dp, if (selected) MyColors.accent.copy(alpha = 0.5f) else MyColors.border, shape)
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MyColors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MyColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    color = MyColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing()
    }
}

/** Small uppercase group header with a leading accent icon. */
@Composable
fun SubHeader(title: String, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        if (icon != null) {
            Icon(icon, null, tint = MyColors.accent, modifier = Modifier.padding(end = 6.dp).size(18.dp))
        }
        Text(
            title.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MyColors.textMuted,
            letterSpacing = 1.sp
        )
    }
}

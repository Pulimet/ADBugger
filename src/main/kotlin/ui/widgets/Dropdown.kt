package ui.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ui.theme.Dimensions
import ui.theme.MyColors

@Composable
fun Dropdown(
    options: List<String>,
    onOptionSelected: (String) -> Unit,
    title: String = "",
    optionsDetails: List<String> = emptyList(),
    minWidth: Dp = 80.dp,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") titleBgColor: Color = MyColors.bg2,
    initialSelection: String? = null,
    showDetailsInSelection: Boolean = false,
    height: Dp = 36.dp,
) {
    if (options.isEmpty()) return

    Column(modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
        if (title.isNotEmpty()) {
            Text(
                text = title,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                color = MyColors.textMuted,
                modifier = Modifier.padding(start = 4.dp, bottom = 3.dp)
            )
        }
        DropdownContent(options, optionsDetails, onOptionSelected, minWidth, contentModifier, initialSelection, showDetailsInSelection, height)
    }
}


@Composable
private fun DropdownContent(
    options: List<String>,
    optionsDetails: List<String>,
    onOptionSelected: (String) -> Unit,
    minWidth: Dp = 80.dp,
    modifier: Modifier = Modifier,
    initialSelection: String? = null,
    showDetailsInSelection: Boolean = false,
    height: Dp = 36.dp,
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedText by remember {
        mutableStateOf(initialSelection?.takeIf { it in options } ?: options[0])
    }
    val isOptionDetailsEnabled = options.size == optionsDetails.size
    val shape = RoundedCornerShape(Dimensions.controlCornerRadius)
    val selectedIndex = options.indexOf(selectedText)
    val label = if ((showDetailsInSelection || selectedText.isEmpty()) && isOptionDetailsEnabled && selectedIndex >= 0) {
        optionsDetails[selectedIndex]
    } else {
        selectedText
    }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .widthIn(minWidth)
            .height(height)
            .clip(shape)
            .background(MyColors.bg)
            .border(BorderStroke(1.dp, if (expanded) MyColors.accent else MyColors.border), shape)
            .clickable { expanded = !expanded },
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MyColors.textPrimary,
            modifier = Modifier.padding(start = 12.dp, end = 34.dp)
        )
        Icon(
            Icons.Filled.ArrowDropDown, "dropdown",
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
            tint = MyColors.textSecondary
        )
        DropdownMenu(expanded = expanded,
            modifier = (if (showDetailsInSelection) Modifier.widthIn(max = 500.dp).heightIn(max = 400.dp) else Modifier)
                .background(MyColors.surfaceRaised),
            onDismissRequest = { expanded = false }) {
            options.forEachIndexed { index, selectionOption ->
                DropdownMenuItem(onClick = {
                    selectedText = selectionOption
                    expanded = false
                    onOptionSelected(selectionOption)
                }) {
                    DropdownMenuItemContent(
                        if (showDetailsInSelection && isOptionDetailsEnabled) optionsDetails[index] else selectionOption,
                        if (showDetailsInSelection && isOptionDetailsEnabled) selectionOption
                        else if (isOptionDetailsEnabled) optionsDetails[index] else "",
                        showDetailsInSelection,
                    )
                }
            }
        }
    }
}

@Composable
private fun DropdownMenuItemContent(option: String, optionDescription: String, readableDetails: Boolean) {
    val compactStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
    Column {
        Text(
            text = option.ifEmpty { optionDescription },
            color = MyColors.textSecondary,
            style = if (readableDetails) LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 18.sp)
            else LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 0.sp, lineHeightStyle = compactStyle),
        )
        if (option.isNotEmpty() && optionDescription.isNotEmpty()) {
            Text(
                text = optionDescription,
                color = MyColors.textMuted,
                style = if (readableDetails) LocalTextStyle.current.copy(fontSize = 10.sp, lineHeight = 14.sp)
                else LocalTextStyle.current.copy(fontSize = 10.sp, lineHeight = 0.sp, lineHeightStyle = compactStyle),
            )
        }
    }
}

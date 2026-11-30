package ui.theme

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.Colors
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Shapes
import androidx.compose.material.Typography
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun colors(): Colors = if (MyColors.isLight) {
    lightColors(
        primary = MyColors.accent,
        primaryVariant = MyColors.accent2,
        secondary = MyColors.accent,
        secondaryVariant = MyColors.accent2,
        background = MyColors.bg,
        surface = MyColors.bg2,
        error = MyColors.fail,
        onPrimary = MyColors.onAccent,
        onSecondary = MyColors.onAccent,
        onBackground = MyColors.textPrimary,
        onSurface = MyColors.textPrimary,
    )
} else {
    darkColors(
        primary = MyColors.accent,
        primaryVariant = MyColors.accent2,
        secondary = MyColors.accent,
        secondaryVariant = MyColors.accent2,
        background = MyColors.bg,
        surface = MyColors.bg2,
        error = MyColors.fail,
        onPrimary = MyColors.onAccent,
        onSecondary = MyColors.onAccent,
        onBackground = MyColors.textPrimary,
        onSurface = MyColors.textPrimary,
    )
}

private val typography = Typography(
    h6 = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp, letterSpacing = 0.sp),
    subtitle1 = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp),
    subtitle2 = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
    body1 = TextStyle(fontSize = 14.sp, letterSpacing = 0.1.sp),
    body2 = TextStyle(fontSize = 13.sp, letterSpacing = 0.1.sp),
    button = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.2.sp),
    caption = TextStyle(fontSize = 11.sp, letterSpacing = 0.2.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(Dimensions.controlCornerRadius),
    medium = RoundedCornerShape(Dimensions.controlCornerRadius),
    large = RoundedCornerShape(Dimensions.pageCornerRadius),
)

private fun scrollbarStyle() = ScrollbarStyle(
    minimalHeight = 24.dp,
    thickness = 6.dp,
    shape = RoundedCornerShape(3.dp),
    hoverDurationMillis = 250,
    unhoverColor = MyColors.textMuted.copy(alpha = 0.35f),
    hoverColor = MyColors.textSecondary.copy(alpha = 0.6f),
)

private fun selectionColors() = TextSelectionColors(
    handleColor = MyColors.accent,
    backgroundColor = MyColors.accent.copy(alpha = 0.3f),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colors = colors(), typography = typography, shapes = shapes) {
        CompositionLocalProvider(
            LocalScrollbarStyle provides scrollbarStyle(),
            LocalTextSelectionColors provides selectionColors(),
            content = content,
        )
    }
}

package ui.navigation.topbar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import compose.icons.TablerIcons
import compose.icons.tablericons.Bug
import ui.theme.Dimensions
import ui.theme.MyColors

@Composable
fun Logo() {
    val wiggle by rememberInfiniteTransition().animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse)
    )
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier.width(Dimensions.sideBarWidth).padding(start = 16.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .shadow(10.dp, shape, ambientColor = MyColors.accent, spotColor = MyColors.accent)
                .background(MyColors.accentGradient, shape)
        ) {
            Icon(
                TablerIcons.Bug,
                contentDescription = null,
                tint = MyColors.onAccent,
                modifier = Modifier.size(20.dp).rotate(wiggle)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(brush = MyColors.accentGradientH)) { append("ADB") }
                withStyle(SpanStyle(color = MyColors.textPrimary)) { append("ugger") }
            },
            fontSize = Dimensions.logoFontSize,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

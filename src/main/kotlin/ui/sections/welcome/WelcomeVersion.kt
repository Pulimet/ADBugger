package ui.sections.welcome

import ui.theme.MyColors
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import ui.theme.Dimensions

@Composable
fun WelcomeVersion(title: StringResource, description: StringResource) {
    Text(
        text = stringResource(title),
        fontSize = Dimensions.releaseNotesFontSize,
        textAlign = TextAlign.Start,
        fontWeight = FontWeight.Bold,
        color = MyColors.textSecondary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
    Text(
        text = stringResource(description),
        fontSize = Dimensions.releaseNotesFontSize,
        textAlign = TextAlign.Start,
        color = MyColors.textSecondary,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}


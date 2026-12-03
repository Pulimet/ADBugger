package ui.sections.welcome

import ui.theme.MyColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_documentation_link
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_description
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_title
import org.jetbrains.compose.resources.stringResource
import ui.theme.Dimensions

@Composable
fun WelcomeAndDescription() {
    Text(
        text = stringResource(Res.string.welcome_title),
        fontSize = Dimensions.welcomeTitleFontSize,
        textAlign = TextAlign.Center,
        color = MyColors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        text = stringResource(Res.string.welcome_description),
        fontSize = Dimensions.welcomeBodyFontSize,
        textAlign = TextAlign.Start,
        color = MyColors.textSecondary,
        modifier = Modifier.padding(16.dp),
    )
    val uriHandler = LocalUriHandler.current
    Text(
        text = stringResource(Res.string.welcome_documentation_link),
        fontSize = Dimensions.welcomeBodyFontSize,
        textAlign = TextAlign.Start,
        color = MyColors.accent,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable { uriHandler.openUri(DOCS_URL) },
    )
}

private const val DOCS_URL = "https://pulimet.github.io/ADBugger/"
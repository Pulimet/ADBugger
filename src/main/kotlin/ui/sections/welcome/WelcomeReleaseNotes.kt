package ui.sections.welcome

import ui.theme.MyColors
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.alexandroid.adbugger.adbugger.generated.resources.Res
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_release_notes
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_0
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_0_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_1
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_1_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_2
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_2_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_3
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_3_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_4
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_4_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_5
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_5_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_6
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_6_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_7
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_7_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_8
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_8_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_10
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_11
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_11_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_3_1
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_3_1_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_3_0
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_3_0_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_1
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_3
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_4
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_4_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_3_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_1_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_0
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_2_0_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_13
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_13_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_12
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_12_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_10_desc
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_9
import net.alexandroid.adbugger.adbugger.generated.resources.welcome_v1_0_9_desc
import org.jetbrains.compose.resources.stringResource
import ui.theme.Dimensions

@Composable
fun WelcomeReleaseNotes() {
    Text(
        text = stringResource(Res.string.welcome_release_notes),
        fontSize = Dimensions.welcomeTitleFontSize,
        textAlign = TextAlign.Center,
        color = MyColors.textSecondary,
        modifier = Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp)
    )
    WelcomeVersion(Res.string.welcome_v1_3_1, Res.string.welcome_v1_3_1_desc)
    WelcomeVersion(Res.string.welcome_v1_3_0, Res.string.welcome_v1_3_0_desc)
    WelcomeVersion(Res.string.welcome_v1_2_4, Res.string.welcome_v1_2_4_desc)
    WelcomeVersion(Res.string.welcome_v1_2_3, Res.string.welcome_v1_2_3_desc)
    WelcomeVersion(Res.string.welcome_v1_2_1, Res.string.welcome_v1_2_1_desc)
    WelcomeVersion(Res.string.welcome_v1_2_0, Res.string.welcome_v1_2_0_desc)
    WelcomeVersion(Res.string.welcome_v1_0_13, Res.string.welcome_v1_0_13_desc)
    WelcomeVersion(Res.string.welcome_v1_0_12, Res.string.welcome_v1_0_12_desc)
    WelcomeVersion(Res.string.welcome_v1_0_11, Res.string.welcome_v1_0_11_desc)
    WelcomeVersion(Res.string.welcome_v1_0_10, Res.string.welcome_v1_0_10_desc)
    WelcomeVersion(Res.string.welcome_v1_0_9, Res.string.welcome_v1_0_9_desc)
    WelcomeVersion(Res.string.welcome_v1_0_8, Res.string.welcome_v1_0_8_desc)
    WelcomeVersion(Res.string.welcome_v1_0_7, Res.string.welcome_v1_0_7_desc)
    WelcomeVersion(Res.string.welcome_v1_0_6, Res.string.welcome_v1_0_6_desc)
    WelcomeVersion(Res.string.welcome_v1_0_5, Res.string.welcome_v1_0_5_desc)
    WelcomeVersion(Res.string.welcome_v1_0_4, Res.string.welcome_v1_0_4_desc)
    WelcomeVersion(Res.string.welcome_v1_0_3, Res.string.welcome_v1_0_3_desc)
    WelcomeVersion(Res.string.welcome_v1_0_2, Res.string.welcome_v1_0_2_desc)
    WelcomeVersion(Res.string.welcome_v1_0_1, Res.string.welcome_v1_0_1_desc)
    WelcomeVersion(Res.string.welcome_v1_0_0, Res.string.welcome_v1_0_0_desc)
}


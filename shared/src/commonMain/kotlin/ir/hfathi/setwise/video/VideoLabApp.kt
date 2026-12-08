package ir.hfathi.setwise.video

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.Font
import setwise.shared.generated.resources.Res
import setwise.shared.generated.resources.vazirmatn

/** Development lab only. Durable application preferences remain separate planned work. */
@Composable
fun VideoLabApp(
    platformLab: (@Composable (VideoPlayerLabels, VideoPlayerColors, () -> Unit) -> Unit)? = null,
) {
    var persian by rememberSaveable { mutableStateOf(Locale.current.language == "fa") }
    var appearance by rememberSaveable { mutableStateOf(0) } // System, Light, Dark; lab state only.
    var platformOpen by rememberSaveable { mutableStateOf(false) }
    var player by remember { mutableStateOf<FakeVideoPlayer?>(null) }
    val labels = if (persian) VideoPlayerLabels.Persian else VideoPlayerLabels.English
    val dark = when (appearance) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val scheme = if (dark) darkColorScheme(
        background = Color(0xFF202A35), onBackground = Color(0xFFF4F7FA),
        surface = Color(0xFF34424C), onSurface = Color(0xFFF4F7FA),
        primary = Color(0xFF00C887), onPrimary = Color(0xFF102820),
    ) else lightColorScheme(
        background = Color(0xFFF3F7F5), onBackground = Color(0xFF172C2A),
        surface = Color.White, onSurface = Color(0xFF172C2A),
        primary = Color(0xFF007956), onPrimary = Color.White,
    )
    val colors = VideoPlayerColors(scheme.surface, scheme.onSurface, scheme.primary, scheme.onPrimary)
    val font = FontFamily(Font(Res.font.vazirmatn))
    val base = Typography()
    val typography = Typography(
        bodyLarge = base.bodyLarge.copy(fontFamily = font),
        bodyMedium = base.bodyMedium.copy(fontFamily = font),
        headlineSmall = base.headlineSmall.copy(fontFamily = font),
        labelLarge = base.labelLarge.copy(fontFamily = font),
    )
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(LocalLayoutDirection provides if (persian) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Column(Modifier.fillMaxSize().background(scheme.background).safeContentPadding()
                .verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("SetWise", color = scheme.onBackground)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerButton("${labels.language}: English / فارسی", true, colors) { persian = !persian }
                    val name = when (appearance) { 1 -> labels.light; 2 -> labels.dark; else -> labels.system }
                    PlayerButton("${labels.appearance}: $name", true, colors) { appearance = (appearance + 1) % 3 }
                }
                // Text's color follows the resolved theme even outside a Material Surface.
                CompositionLocalProvider(
                    LocalContentColor provides scheme.onBackground,
                ) {
                    val active = player
                    if (platformOpen && platformLab != null) {
                        platformLab(labels, colors) { platformOpen = false }
                    } else if (active == null) {
                        Text(labels.simulation)
                        PlayerButton(labels.open, true, colors) { player = FakeVideoPlayer() }
                        if (platformLab != null) {
                            PlayerButton(labels.platformOpen, true, colors) { platformOpen = true }
                        }
                    } else {
                        VideoPlayerFeasibilityScreen(active, labels, colors) { player = null }
                    }
                }
            }
        }
    }
}

package ir.hfathi.setwise.video

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.hfathi.setwise.resources.AppLanguage
import ir.hfathi.setwise.resources.BundledUiFont
import ir.hfathi.setwise.resources.ResourceBootstrap
import ir.hfathi.setwise.resources.UiCatalog
import ir.hfathi.setwise.resources.UiFont
import ir.hfathi.setwise.resources.UiLanguage
import ir.hfathi.setwise.resources.UiText
import ir.hfathi.setwise.resources.loadBundledCatalog
import ir.hfathi.setwise.resources.loadUiFont
import ir.hfathi.setwise.resources.rememberUiFontLoader
import ir.hfathi.setwise.resources.uiTypography
import kotlinx.coroutines.launch

/** Development lab; release hosts supply their own language preference owner. */
@Composable
fun VideoLabApp(
    initialLanguage: UiLanguage? = null,
    appLanguage: AppLanguage? = null,
    systemTag: String = LocalLocale.current.toLanguageTag(),
    loadCatalog: suspend () -> UiCatalog? = { loadBundledCatalog() },
    loadFont: (suspend (BundledUiFont) -> FontFamily)? = null,
    onLanguageChanged: (UiLanguage) -> Unit = {},
    onDarkThemeChanged: (Boolean) -> Unit = {},
    fontStatus: (@Composable (language: UiLanguage, failed: Boolean) -> Unit)? = null,
    platformLab: (@Composable (VideoPlayerLabels, VideoPlayerColors, () -> Unit) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val preferences = appLanguage ?: remember { AppLanguage(scope, initial = initialLanguage) }
    LaunchedEffect(preferences) { preferences.restore() }
    val choice = preferences.choice ?: return
    val language = choice.resolve(systemTag)
    val persian = language == UiLanguage.Persian
    var appearance by rememberSaveable { mutableStateOf(0) } // System, Light, Dark; lab state only.
    var platformOpen by rememberSaveable { mutableStateOf(false) }
    var player by remember { mutableStateOf<FakeVideoPlayer?>(null) }
    SideEffect { onLanguageChanged(language) }
    var catalog by remember { mutableStateOf<UiCatalog?>(null) }
    var catalogLoaded by remember { mutableStateOf(false) }
    var font by remember { mutableStateOf<UiFont?>(null) }
    val fontLoader = loadFont ?: rememberUiFontLoader()
    // Neither the reader nor the player is keyed by language, appearance or recomposition.
    LaunchedEffect(Unit) {
        launch { font = loadUiFont(fontLoader) }
        launch { catalog = loadCatalog(); catalogLoaded = true }
    }
    val dark = when (appearance) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    SideEffect(dark, onDarkThemeChanged) { onDarkThemeChanged(dark) }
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
    // Material's font-family constructor covers all 30 normal/emphasized text styles.
    val typography = remember(font, language) { uiTypography(font?.family ?: FontFamily.SansSerif, language) }
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(
            LocalLayoutDirection provides if (persian) LayoutDirection.Rtl else LayoutDirection.Ltr,
            // An inset ring stays visible even when Tab scrolls a button to the viewport edge.
            LocalRippleThemeConfiguration provides RippleDefaults.InsetFocusRingThemeConfiguration,
            LocalRippleConfiguration provides RippleConfiguration(
                focus = RippleConfiguration.Focus.InsetRing(
                    outerStrokeColor = colors.action,
                    innerStrokeColor = colors.onAction,
                ),
            ),
        ) {
            val viewport = Modifier.fillMaxSize().background(scheme.background).safeContentPadding()
            val loadedFont = font
            // Web needs readable text before a canvas font is available. Give the platform
            // a bounded viewport so it can reflow and scroll large text itself.
            if (loadedFont?.source == null && fontStatus != null) {
                Box(viewport.padding(24.dp)) { fontStatus(language, loadedFont != null) }
                return@CompositionLocalProvider
            }
            Column(viewport.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (loadedFont == null) {
                    CircularProgressIndicator(color = scheme.primary, modifier = Modifier.semantics {
                        contentDescription = ResourceBootstrap.loading(language)
                    })
                    return@Column
                }
                val validCatalog = catalog
                if (validCatalog == null) {
                    Text(if (catalogLoaded) ResourceBootstrap.failure(language) else ResourceBootstrap.loading(language),
                        color = scheme.onBackground)
                    return@Column
                }
                val labels = remember(validCatalog, language) { VideoPlayerLabels(validCatalog, language) }
                Text(labels.text(UiText.AppName), color = scheme.onBackground)
                if (loadedFont.source != BundledUiFont.Preferred) {
                    Text(labels.text(UiText.FontFallbackNotice), color = scheme.onBackground)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerButton(labels.languageChoice, true, colors) {
                        preferences.select(if (persian) UiLanguage.English else UiLanguage.Persian)
                    }
                    val name = when (appearance) { 1 -> labels.light; 2 -> labels.dark; else -> labels.system }
                    PlayerButton(labels.appearanceChoice(name), true, colors) { appearance = (appearance + 1) % 3 }
                }
                choice.warning?.let { warning ->
                    Text(labels.text(warning), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = scheme.onBackground)
                    if (warning == UiText.LanguageSaveFailure) {
                        PlayerButton(labels.text(UiText.RetryLanguageSave), true, colors) { preferences.select(language) }
                    }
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

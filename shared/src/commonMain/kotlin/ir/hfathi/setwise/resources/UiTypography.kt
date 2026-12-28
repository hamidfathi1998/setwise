package ir.hfathi.setwise.resources

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList

/** Explicit locale metadata also reaches headings/labels that override LocalTextStyle. */
fun uiTypography(family: FontFamily, language: UiLanguage): Typography {
    val base = Typography(fontFamily = family)
    val locales = LocaleList(Locale(language.tag))
    fun TextStyle.localized() = copy(localeList = locales)
    return base.copy(
        displayLarge = base.displayLarge.localized(),
        displayMedium = base.displayMedium.localized(),
        displaySmall = base.displaySmall.localized(),
        headlineLarge = base.headlineLarge.localized(),
        headlineMedium = base.headlineMedium.localized(),
        headlineSmall = base.headlineSmall.localized(),
        titleLarge = base.titleLarge.localized(),
        titleMedium = base.titleMedium.localized(),
        titleSmall = base.titleSmall.localized(),
        bodyLarge = base.bodyLarge.localized(),
        bodyMedium = base.bodyMedium.localized(),
        bodySmall = base.bodySmall.localized(),
        labelLarge = base.labelLarge.localized(),
        labelMedium = base.labelMedium.localized(),
        labelSmall = base.labelSmall.localized(),
        displayLargeEmphasized = base.displayLargeEmphasized.localized(),
        displayMediumEmphasized = base.displayMediumEmphasized.localized(),
        displaySmallEmphasized = base.displaySmallEmphasized.localized(),
        headlineLargeEmphasized = base.headlineLargeEmphasized.localized(),
        headlineMediumEmphasized = base.headlineMediumEmphasized.localized(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.localized(),
        titleLargeEmphasized = base.titleLargeEmphasized.localized(),
        titleMediumEmphasized = base.titleMediumEmphasized.localized(),
        titleSmallEmphasized = base.titleSmallEmphasized.localized(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.localized(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.localized(),
        bodySmallEmphasized = base.bodySmallEmphasized.localized(),
        labelLargeEmphasized = base.labelLargeEmphasized.localized(),
        labelMediumEmphasized = base.labelMediumEmphasized.localized(),
        labelSmallEmphasized = base.labelSmallEmphasized.localized(),
    )
}

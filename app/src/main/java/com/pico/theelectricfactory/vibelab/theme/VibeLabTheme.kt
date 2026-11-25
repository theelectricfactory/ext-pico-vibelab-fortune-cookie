package com.pico.theelectricfactory.vibelab.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.settings.AppLanguage
import com.pico.theelectricfactory.vibelab.settings.AppSettings

/*
 * The app's fonts, one set per interface language.
 *
 * Onest has no Chinese, so in Chinese every text switches to Noto Sans SC — a subset holding only the
 * characters the Chinese strings use, plus printable ASCII. After editing the Chinese strings,
 * regenerate the subset from the full Noto Sans SC font, or new characters draw as boxes.
 * Headings in English are Cinzel, the serif the panels were designed with; in Chinese they stay in
 * Noto Sans SC, set bolder.
 *
 * All three are variable fonts: one file each, every weight drawn from it.
 */

private val OnestFontFamily = variableFontFamily(R.font.onest)

private val NotoSansScFontFamily = variableFontFamily(R.font.noto_sans_sc)

/** Cinzel goes from 400 to 900; asking for less gives its lightest. */
private val CinzelFontFamily = variableFontFamily(R.font.cinzel)

private fun variableFontFamily(resId: Int): FontFamily =
    FontFamily(
        listOf(100, 200, 300, 400, 500, 600, 700, 800, 900).map { wght ->
            weightVariant(resId, FontWeight(wght), wght)
        }
    )

@OptIn(ExperimentalTextApi::class)
private fun weightVariant(resId: Int, weight: FontWeight, wght: Int): Font =
    Font(
        resId = resId,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(wght)),
    )

/** Body text in [language]. */
fun bodyFontFamily(language: AppLanguage): FontFamily =
    when (language) {
        AppLanguage.English -> OnestFontFamily
        AppLanguage.Chinese -> NotoSansScFontFamily
    }

/** Panel headings in [language]. */
fun headingFontFamily(language: AppLanguage): FontFamily =
    when (language) {
        AppLanguage.English -> CinzelFontFamily
        AppLanguage.Chinese -> NotoSansScFontFamily
    }

/**
 * The app's theme, in the current language's font. Panels and fortune labels are compositions of
 * their own, so text styles in `PanelStyle.kt` also name their font family outright rather than trust
 * it to arrive through the theme.
 */
@Composable
fun VibeLabTheme(content: @Composable () -> Unit) {
    val fontFamily = bodyFontFamily(AppSettings.language)
    // The native SpatialUI colour scheme, untouched: every panel colours its own text from the
    // app-owned tokens in `PanelStyle.kt` instead.
    PicoTheme(
        typography = PicoTheme.typography.withFontFamily(fontFamily),
        content = content,
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyLargeMultiline = bodyLargeMultiline.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodyMediumMultiline = bodyMediumMultiline.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        bodyTiny = bodyTiny.copy(fontFamily = fontFamily),
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
    )

package us.trmnl.companion.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import us.trmnl.companion.core.ui.R

private const val TABULAR_NUMERALS = "lnum, tnum"

/**
 * Bundled TRMNL Sans variable font (SIL OFL 1.1, `wght` 100-900, `wdth` 62.5-125).
 *
 * Uses TRMNL's exact editorial weights from `trmnl.com` (`330` display, `380` body,
 * `540` interactive labels/buttons, `600` semibold, `700` bold).
 */
@OptIn(ExperimentalTextApi::class)
val TrmnlSansFontFamily =
    FontFamily(
        Font(
            resId = R.font.trmnl_sans_variable,
            weight = FontWeight.Light,
            variationSettings = FontVariation.Settings(FontVariation.weight(330)),
        ),
        Font(
            resId = R.font.trmnl_sans_variable,
            weight = FontWeight.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(380)),
        ),
        Font(
            resId = R.font.trmnl_sans_variable,
            weight = FontWeight.Medium,
            variationSettings = FontVariation.Settings(FontVariation.weight(540)),
        ),
        Font(
            resId = R.font.trmnl_sans_variable,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(FontVariation.weight(600)),
        ),
        Font(
            resId = R.font.trmnl_sans_variable,
            weight = FontWeight.Bold,
            variationSettings = FontVariation.Settings(FontVariation.weight(700)),
        ),
    )

val baseline = Typography()

/**
 * TRMNL Companion typography following `docs/DESIGN.md`:
 * - Bundled TRMNL Sans variable font (zero network dependency)
 * - Lighter editorial display headings (`330` weight) with tight negative tracking
 * - Crisp medium-weight interactive labels and buttons (`540` weight)
 * - Lining & tabular numerals (`lnum, tnum`) across metrics and headings
 */
val AppTypography =
    Typography(
        displayLarge =
            baseline.displayLarge.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Light,
                letterSpacing = (-1.5).sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        displayMedium =
            baseline.displayMedium.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Light,
                letterSpacing = (-1.0).sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        displaySmall =
            baseline.displaySmall.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Light,
                letterSpacing = (-0.6).sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        headlineLarge =
            baseline.headlineLarge.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Light,
                letterSpacing = (-0.5).sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        headlineMedium =
            baseline.headlineMedium.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Normal,
                letterSpacing = (-0.3).sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        headlineSmall =
            baseline.headlineSmall.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        titleLarge =
            baseline.titleLarge.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        titleMedium =
            baseline.titleMedium.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        titleSmall =
            baseline.titleSmall.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        bodyLarge =
            baseline.bodyLarge.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Normal,
                lineHeight = 24.sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        bodyMedium =
            baseline.bodyMedium.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Normal,
                lineHeight = 21.sp,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        bodySmall =
            baseline.bodySmall.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Normal,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        labelLarge =
            baseline.labelLarge.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        labelMedium =
            baseline.labelMedium.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
        labelSmall =
            baseline.labelSmall.copy(
                fontFamily = TrmnlSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = TABULAR_NUMERALS,
            ),
    )

/**
 * Monospace style for 8-character pairing codes, device IDs, and diagnostic byte sizes.
 */
val TrmnlMonoTextStyle =
    TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 1.5.sp,
        fontFeatureSettings = TABULAR_NUMERALS,
    )

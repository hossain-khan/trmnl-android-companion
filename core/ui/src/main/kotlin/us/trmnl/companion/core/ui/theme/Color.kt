package us.trmnl.companion.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Brand & TRMNL Vermilion accents
val TrmnlOrange = Color(0xFFF8654B)
val TrmnlBurntVermilion = Color(0xFFE05B44)
val TrmnlDeepTerracotta = Color(0xFFB23A26)
val TrmnlSoftVermilion = Color(0xFFFF8A75)

// Light scheme - Warm Archival Paper & Charcoal Ink (from trmnl.com lander_v2 + system.css)
val PrimaryLight = TrmnlBurntVermilion
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFFDE2DC)
val OnPrimaryContainerLight = Color(0xFF4A1208)

val SecondaryLight = Color(0xFF22201E)
val OnSecondaryLight = Color(0xFFF6F1EA)
val SecondaryContainerLight = Color(0xFFEBE7DF)
val OnSecondaryContainerLight = Color(0xFF22201E)

val TertiaryLight = Color(0xFF4F5D4E)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFDCE3D2)
val OnTertiaryContainerLight = Color(0xFF1C261B)

val ErrorLight = Color(0xFFB23A26)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFF7DFDB)
val OnErrorContainerLight = Color(0xFF7A272B)

val BackgroundLight = Color(0xFFF2EFE9)
val OnBackgroundLight = Color(0xFF22201E)
val SurfaceLight = Color(0xFFF2EFE9)
val OnSurfaceLight = Color(0xFF3D3D3E)
val SurfaceVariantLight = Color(0xFFEBE7DF)
val OnSurfaceVariantLight = Color(0xFF5E5D5B)
val OutlineLight = Color(0xFF78736C)
val OutlineVariantLight = Color(0x2E48443E) // rgba(72, 68, 62, 0.18)

val SurfaceContainerLowestLight = Color(0xFFF6F4F0)
val SurfaceContainerLowLight = Color(0xFFF2EFE9)
val SurfaceContainerLight = Color(0xFFEBE7DF)
val SurfaceContainerHighLight = Color(0xFFE3E1DC)
val SurfaceContainerHighestLight = Color(0xFFD9D8D5)

// Dark scheme - Warm Obsidian & Cream Ink (from trmnl.com :root.dark scale)
val PrimaryDark = TrmnlSoftVermilion
val OnPrimaryDark = Color(0xFF3D0E06)
val PrimaryContainerDark = Color(0xFF8F2B1A)
val OnPrimaryContainerDark = Color(0xFFFFDAD3)

val SecondaryDark = Color(0xFFD9C3A0)
val OnSecondaryDark = Color(0xFF272015)
val SecondaryContainerDark = Color(0xFF322D28)
val OnSecondaryContainerDark = Color(0xFFEFEBE4)

val TertiaryDark = Color(0xFFB8C9B4)
val OnTertiaryDark = Color(0xFF212E20)
val TertiaryContainerDark = Color(0xFF232C26)
val OnTertiaryContainerDark = Color(0xFFDCE3D2)

val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF381E20)
val OnErrorContainerDark = Color(0xFFFFDAD6)

val BackgroundDark = Color(0xFF161615)
val OnBackgroundDark = Color(0xFFEFEBE4)
val SurfaceDark = Color(0xFF161615)
val OnSurfaceDark = Color(0xFFEFEBE4)
val SurfaceVariantDark = Color(0xFF282726)
val OnSurfaceVariantDark = Color(0xC2EFEBE4) // rgba(239, 235, 228, 0.76)
val OutlineDark = Color(0x9EEFEBE4) // rgba(239, 235, 228, 0.62)
val OutlineVariantDark = Color(0x29EFEBE4) // rgba(239, 235, 228, 0.16)

val SurfaceContainerLowestDark = Color(0xFF0F0F0E)
val SurfaceContainerLowDark = Color(0xFF161615)
val SurfaceContainerDark = Color(0xFF1E1D1C)
val SurfaceContainerHighDark = Color(0xFF282726)
val SurfaceContainerHighestDark = Color(0xFF322D28)

// Locked TRMNL section accent tints (paired with IconInk)
val SectionSand = Color(0xFFD9C3A0)
val SectionLavender = Color(0xFFCDC6DD)
val SectionRose = Color(0xFFD4B5A8)
val SectionSage = Color(0xFFB8B7A2)
val SectionClay = Color(0xFFCCA28F)
val SectionIconInk = Color(0xFF22201E)

/**
 * Semantic status color triplet matching TRMNL's line-and-stop message pattern.
 */
@Immutable
data class StatusColorTriplet(
    val container: Color,
    val content: Color,
    val rail: Color,
)

/**
 * TRMNL-specific extended semantic tokens beyond standard Material 3 [androidx.compose.material3.ColorScheme].
 */
@Immutable
data class TrmnlExtendedColors(
    val brandOrange: Color,
    val codePlate: Color,
    val sectionSand: Color,
    val sectionLavender: Color,
    val sectionRose: Color,
    val sectionSage: Color,
    val sectionClay: Color,
    val sectionIconInk: Color,
    val success: StatusColorTriplet,
    val info: StatusColorTriplet,
    val warning: StatusColorTriplet,
    val errorStatus: StatusColorTriplet,
)

val LightTrmnlExtendedColors =
    TrmnlExtendedColors(
        brandOrange = TrmnlOrange,
        codePlate = Color(0xFFDCE3D2),
        sectionSand = SectionSand,
        sectionLavender = SectionLavender,
        sectionRose = SectionRose,
        sectionSage = SectionSage,
        sectionClay = SectionClay,
        sectionIconInk = SectionIconInk,
        success =
            StatusColorTriplet(
                container = Color(0xFFD8EDCE),
                content = Color(0xFF215513),
                rail = Color(0xFF469633),
            ),
        info =
            StatusColorTriplet(
                container = Color(0xFFDFE6F3),
                content = Color(0xFF113CA1),
                rail = Color(0xFF3674FF),
            ),
        warning =
            StatusColorTriplet(
                container = Color(0xFFEFE5CE),
                content = Color(0xFF594415),
                rail = Color(0xFFC99A1E),
            ),
        errorStatus =
            StatusColorTriplet(
                container = Color(0xFFF7DFDB),
                content = Color(0xFF7A272B),
                rail = Color(0xFFCF5054),
            ),
    )

val DarkTrmnlExtendedColors =
    TrmnlExtendedColors(
        brandOrange = TrmnlOrange,
        codePlate = Color(0xFF232C26),
        sectionSand = SectionSand,
        sectionLavender = SectionLavender,
        sectionRose = SectionRose,
        sectionSage = SectionSage,
        sectionClay = SectionClay,
        sectionIconInk = SectionIconInk,
        success =
            StatusColorTriplet(
                container = Color(0xFF1F2E1B),
                content = Color(0xFFA7E095),
                rail = Color(0xFF469633),
            ),
        info =
            StatusColorTriplet(
                container = Color(0xFF1C263B),
                content = Color(0xFFA9C4FF),
                rail = Color(0xFF3674FF),
            ),
        warning =
            StatusColorTriplet(
                container = Color(0xFF332B19),
                content = Color(0xFFF0CF7A),
                rail = Color(0xFFC99A1E),
            ),
        errorStatus =
            StatusColorTriplet(
                container = Color(0xFF381E20),
                content = Color(0xFFFFB4AB),
                rail = Color(0xFFCF5054),
            ),
    )

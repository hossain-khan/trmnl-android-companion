package us.trmnl.companion.core.ui.preview

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview

/**
 * Multi-preview annotation for full-screen Circuit UI composables covering Light/Dark themes,
 * landscape, foldable, tablet form factors, and 1.5x accessibility font scaling.
 */
@Preview(
    name = "Phone Portrait Light",
    device = Devices.PHONE,
    showBackground = true,
)
@Preview(
    name = "Phone Portrait Dark",
    device = Devices.PHONE,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(
    name = "Phone Landscape Dark",
    widthDp = 840,
    heightDp = 390,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(
    name = "Foldable Light",
    device = Devices.FOLDABLE,
    showBackground = true,
)
@Preview(
    name = "Tablet Light",
    device = Devices.TABLET,
    showBackground = true,
)
@Preview(
    name = "Phone Large Font Light",
    device = Devices.PHONE,
    fontScale = 1.5f,
    showBackground = true,
)
@Preview(
    name = "Phone Large Font Dark",
    device = Devices.PHONE,
    fontScale = 1.5f,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
annotation class TrmnlScreenPreviews

/**
 * Multi-preview annotation for modular UI components covering Light/Dark themes and 1.5x
 * accessibility font scaling.
 */
@Preview(
    name = "Light",
    showBackground = true,
)
@Preview(
    name = "Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(
    name = "Large Font Light",
    fontScale = 1.5f,
    showBackground = true,
)
@Preview(
    name = "Large Font Dark",
    fontScale = 1.5f,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
annotation class TrmnlComponentPreviews

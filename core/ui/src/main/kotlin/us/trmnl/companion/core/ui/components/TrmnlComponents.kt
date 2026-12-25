package us.trmnl.companion.core.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hossain.highlight.ui.CodeBlockStyle
import dev.hossain.highlight.ui.HighlightThemeProvider
import dev.hossain.highlight.ui.SyntaxHighlightedCode
import dev.hossain.highlight.ui.rememberAlucardLightTheme
import dev.hossain.highlight.ui.rememberDraculaDarkTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import us.trmnl.companion.core.ui.R
import us.trmnl.companion.core.ui.theme.StatusColorTriplet
import us.trmnl.companion.core.ui.theme.TrmnlTheme

/**
 * Editorial TRMNL paper-well card (`surfaceContainerLowest` + crisp `1dp` `outlineVariant` border).
 */
@Composable
fun TrmnlPaperCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors =
        CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        )
    val border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

    if (onClick != null) {
        OutlinedCard(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = colors,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content,
            )
        }
    } else {
        OutlinedCard(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = colors,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content,
            )
        }
    }
}

/**
 * Standard Material back arrow icon button replacing text `"← Back"`.
 */
@Composable
fun TrmnlBackIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Soft circular icon plate tinted with one of TRMNL's locked section colors,
 * echoing Google Fit's calm tinted vector badges.
 */
@Composable
fun TrmnlSectionIconPlate(
    containerColor: Color,
    @DrawableRes iconRes: Int,
    contentDescription: String? = null,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = TrmnlTheme.extendedColors.sectionIconInk,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Quiet, trailing right chevron for tappable cards and rows.
 */
@Composable
fun TrmnlChevronRight(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.size(20.dp),
    )
}

/**
 * Compact semantic status pill using TRMNL's line-and-stop palette.
 */
@Composable
fun TrmnlStatusPill(
    text: String,
    colors: StatusColorTriplet,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = colors.container,
        contentColor = colors.content,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/**
 * TRMNL line-and-stop status banner (`12dp` rounded container with a `3dp` left accent rail).
 */
@Composable
fun TrmnlStatusBanner(
    title: String,
    message: String,
    colors: StatusColorTriplet,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(MaterialTheme.shapes.medium)
                .background(colors.container),
    ) {
        Box(
            modifier =
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(colors.rail),
        )
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.content,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.content,
            )
        }
    }
}

/**
 * Iconic vector spot illustration of a TRMNL OG e-paper display frame.
 * Adapts automatically to Light (Warm Paper) and Dark (Obsidian) themes.
 */
@Composable
fun TrmnlDisplayIllustration(
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
    val accentColor =
        if (isConnected) {
            TrmnlTheme.extendedColors.success.rail
        } else {
            TrmnlTheme.extendedColors.brandOrange
        }
    val ogFramePainter = painterResource(R.drawable.ic_trmnl_og_frame)

    Canvas(
        modifier = modifier.size(width = 104.dp, height = 69.dp),
    ) {
        val w = size.width
        val h = size.height

        // Chassis fill + recessed e-paper screen window aligned with ic_trmnl_og_frame (124:82)
        drawRoundRect(
            color = surface,
            topLeft = Offset(w * 0.01f, h * 0.012f),
            size = Size(w * 0.98f, h * 0.976f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        val windowLeft = w * 0.040f
        val windowTop = h * 0.058f
        val windowW = w * 0.920f
        val windowH = h * 0.816f
        drawRoundRect(
            color = surfaceVariant,
            topLeft = Offset(windowLeft, windowTop),
            size = Size(windowW, windowH),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )

        // Minimal editorial lines & status dot simulating a TRMNL plugin layout
        val padX = windowW * 0.09f
        val padY = windowH * 0.14f
        val contentLeft = windowLeft + padX
        val contentTop = windowTop + padY
        val contentW = windowW - padX * 2

        drawRoundRect(
            color = accentColor,
            topLeft = Offset(contentLeft, contentTop),
            size = Size(contentW * 0.28f, 4.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )
        drawCircle(
            color = accentColor,
            radius = 2.8.dp.toPx(),
            center = Offset(windowLeft + windowW - padX - 2.dp.toPx(), contentTop + 2.dp.toPx()),
        )
        drawRoundRect(
            color = lineColor,
            topLeft = Offset(contentLeft, contentTop + 9.dp.toPx()),
            size = Size(contentW * 0.82f, 2.8.dp.toPx()),
            cornerRadius = CornerRadius(1.4.dp.toPx(), 1.4.dp.toPx()),
        )
        drawRoundRect(
            color = lineColor.copy(alpha = 0.35f),
            topLeft = Offset(contentLeft, contentTop + 15.dp.toPx()),
            size = Size(contentW * 0.56f, 2.8.dp.toPx()),
            cornerRadius = CornerRadius(1.4.dp.toPx(), 1.4.dp.toPx()),
        )

        // Subtle 5-bar e-paper sparkline along bottom of screen window
        val bars = listOf(0.42f, 0.78f, 0.55f, 0.95f, 0.64f)
        val barAreaTop = windowTop + windowH * 0.56f
        val barAreaH = windowH * 0.30f
        val barStep = contentW / bars.size
        val barW = barStep * 0.56f
        bars.forEachIndexed { idx, frac ->
            val bh = barAreaH * frac
            drawRoundRect(
                color = if (idx == 3) accentColor else lineColor,
                topLeft = Offset(contentLeft + idx * barStep, barAreaTop + (barAreaH - bh)),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            )
        }

        // Overlay iconic TRMNL OG vector chassis, recessed bezel & bottom chin logo
        with(ogFramePainter) {
            draw(
                size = size,
                colorFilter = ColorFilter.tint(onSurface.copy(alpha = 0.88f)),
            )
        }
    }
}

private val TrmnlCodeTextStyle =
    TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    )

private val PrettyJson =
    Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

private fun formatJsonForDisplay(rawJson: String): String =
    runCatching {
        val element = PrettyJson.decodeFromString(JsonElement.serializer(), rawJson)
        PrettyJson.encodeToString(JsonElement.serializer(), element)
    }.getOrDefault(rawJson)

/**
 * Quiet, collapsible debug payload preview card so users aren't confronted with raw JSON by default.
 *
 * Renders the JSON payload with `dev.hossain:compose-highlight` only while expanded so the
 * underlying Highlight.js WebView is created lazily and destroyed on collapse or exit.
 */
@Composable
fun TrmnlCollapsiblePayloadCard(
    statusLine: String,
    payloadText: String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val extendedColors = TrmnlTheme.extendedColors
    val formattedPayload = remember(payloadText) { formatJsonForDisplay(payloadText) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { expanded = !expanded }
                    .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (expanded) "Tap to hide JSON payload" else "Tap to inspect JSON payload",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .size(20.dp)
                        .rotate(if (expanded) 180f else 0f),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                Spacer(modifier = Modifier.height(6.dp))
                HighlightThemeProvider(
                    lightHighlightTheme = rememberAlucardLightTheme(),
                    darkHighlightTheme = rememberDraculaDarkTheme(),
                ) {
                    SyntaxHighlightedCode(
                        code = formattedPayload,
                        language = "json",
                        style =
                            CodeBlockStyle.Compact.copy(
                                shape = MaterialTheme.shapes.small,
                                textStyle = TrmnlCodeTextStyle,
                                fallbackBackgroundColor = extendedColors.codePlate,
                                fallbackTextColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

package us.trmnl.companion.core.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hossain.highlight.ui.CodeBlockStyle
import dev.hossain.highlight.ui.HighlightThemeProvider
import dev.hossain.highlight.ui.SyntaxHighlightedCode
import dev.hossain.highlight.ui.rememberAlucardLightTheme
import dev.hossain.highlight.ui.rememberDraculaDarkTheme
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import us.trmnl.companion.core.ui.R
import us.trmnl.companion.core.ui.preview.TrmnlComponentPreviews
import us.trmnl.companion.core.ui.theme.StatusColorTriplet
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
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
        shape = RoundedCornerShape(14.dp),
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
 * Presentation-layer motion state for [TrmnlDisplayIllustration] during and after manual syncs.
 */
@Immutable
sealed interface DisplaySyncFeedback {
    data object Idle : DisplaySyncFeedback

    data object Syncing : DisplaySyncFeedback

    data class Sent(
        val eventId: Long,
    ) : DisplaySyncFeedback

    data class UpToDate(
        val eventId: Long,
    ) : DisplaySyncFeedback
}

/**
 * Iconic vector spot illustration of a TRMNL OG e-paper display frame.
 * Adapts automatically to Light (Warm Paper) and Dark (Obsidian) themes.
 *
 * When [syncFeedback] transitions to [DisplaySyncFeedback.Sent], sweeps a narrow 1-bit Bayer
 * dithered ink strip across the miniature screen, draws a brief confirmation check, and settles
 * within ~750ms. [DisplaySyncFeedback.UpToDate] shows only the confirmation check. All frame-rate
 * animation states are read inside [Canvas] draw scope to avoid recomposition overhead.
 */
@Composable
fun TrmnlDisplayIllustration(
    isConnected: Boolean,
    modifier: Modifier = Modifier,
    syncFeedback: DisplaySyncFeedback = DisplaySyncFeedback.Idle,
    onFeedbackSettled: (Long) -> Unit = {},
    pairingProgress: (() -> Float)? = null,
    pairingArtworkAlpha: () -> Float = { 1f },
) {
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
    val successColor = TrmnlTheme.extendedColors.success.rail
    val brandOrange = TrmnlTheme.extendedColors.brandOrange
    val accentColor = if (isConnected) successColor else brandOrange
    val ogFramePainter = painterResource(R.drawable.ic_trmnl_og_frame)

    val sweepProgress = remember { Animatable(-1f) }
    val checkAlpha = remember { Animatable(0f) }
    val syncPhaseState: State<Float>? =
        if (syncFeedback is DisplaySyncFeedback.Syncing) {
            val syncTransition = rememberInfiniteTransition(label = "miniDisplaySyncing")
            syncTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 900, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                label = "syncPixelPhase",
            )
        } else {
            null
        }

    LaunchedEffect(syncFeedback) {
        when (syncFeedback) {
            DisplaySyncFeedback.Idle, DisplaySyncFeedback.Syncing -> {
                sweepProgress.snapTo(-1f)
                checkAlpha.snapTo(0f)
            }

            is DisplaySyncFeedback.Sent -> {
                checkAlpha.snapTo(0f)
                sweepProgress.snapTo(0f)
                sweepProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing),
                )
                sweepProgress.snapTo(-1f)
                checkAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                )
                delay(480L)
                checkAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
                onFeedbackSettled(syncFeedback.eventId)
            }

            is DisplaySyncFeedback.UpToDate -> {
                sweepProgress.snapTo(-1f)
                checkAlpha.snapTo(0f)
                checkAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                )
                delay(480L)
                checkAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
                onFeedbackSettled(syncFeedback.eventId)
            }
        }
    }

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

        pairingProgress?.invoke()?.let { progress ->
            val alpha = pairingArtworkAlpha()
            if (alpha > 0f) {
                drawPairingConfirmation(
                    topLeft = Offset(windowLeft, windowTop),
                    panelSize = Size(windowW, windowH),
                    progress = progress,
                    alpha = alpha,
                    paper = surfaceVariant,
                    ink = onSurface,
                    accent = brandOrange,
                    success = successColor,
                )
            }
        }

        // Subtle traveling pixel dots inside the top margin while a manual sync is in flight
        val phase = syncPhaseState?.value
        if (phase != null) {
            val dotPx = 2.2.dp.toPx()
            val travelStart = contentLeft + contentW * 0.36f
            val travelSpan = contentW * 0.44f
            for (i in 0..2) {
                val p = (phase + i * 0.22f) % 1f
                val alpha =
                    kotlin.math
                        .sin(p * kotlin.math.PI)
                        .toFloat()
                        .coerceIn(0f, 1f)
                drawRect(
                    color = brandOrange.copy(alpha = alpha * 0.9f),
                    topLeft = Offset(travelStart + travelSpan * p, contentTop + 1.dp.toPx()),
                    size = Size(dotPx, dotPx),
                )
            }
        }

        // 1-bit Bayer-dithered ink sweep with a faded, dispersing pixel trail on the left side,
        // clipped strictly to the miniature screen window.
        val sweep = sweepProgress.value
        if (sweep >= 0f && sweep <= 1f) {
            clipRect(
                left = windowLeft,
                top = windowTop,
                right = windowLeft + windowW,
                bottom = windowTop + windowH,
            ) {
                val px = 2.dp.toPx()
                val waveWidth = windowW * 0.36f
                val waveLeft = windowLeft - waveWidth + (windowW + waveWidth) * sweep
                val cols = (waveWidth / px).toInt().coerceAtLeast(4)
                val rows = (windowH / px).toInt().coerceAtLeast(2)
                for (r in 0 until rows) {
                    val bayerRow = BAYER_4X4[r and 3]
                    for (c in 0 until cols) {
                        // u = 0 at trailing left tail -> 1 at leading right refresh edge
                        val u = (c + 0.5f) / cols.toFloat()
                        val density = u * u * 0.88f
                        val threshold = (bayerRow[c and 3] + 0.5f) / 16f
                        if (density > threshold) {
                            val pixelAlpha = (0.28f + 0.62f * u).coerceIn(0f, 0.9f)
                            drawRect(
                                color = onSurface.copy(alpha = pixelAlpha),
                                topLeft = Offset(waveLeft + c * px, windowTop + r * px),
                                size = Size(px, px),
                            )
                        }
                    }
                }
            }
        }

        // Brief confirmation check badge centered inside the miniature screen
        val check = checkAlpha.value
        if (check > 0.01f) {
            val cx = windowLeft + windowW * 0.5f
            val cy = windowTop + windowH * 0.5f
            val badgeRadius = 11.dp.toPx()
            drawCircle(
                color = surface.copy(alpha = 0.94f * check),
                radius = badgeRadius,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = successColor.copy(alpha = 0.9f * check),
                radius = badgeRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx()),
            )
            val checkPath =
                Path().apply {
                    moveTo(cx - 4.5.dp.toPx(), cy + 0.2.dp.toPx())
                    lineTo(cx - 1.2.dp.toPx(), cy + 3.6.dp.toPx())
                    lineTo(cx + 4.8.dp.toPx(), cy - 3.4.dp.toPx())
                }
            drawPath(
                path = checkPath,
                color = successColor.copy(alpha = check),
                style =
                    Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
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

/** Prints a short pairing confirmation on the same miniature display used for sync. */
private fun DrawScope.drawPairingConfirmation(
    topLeft: Offset,
    panelSize: Size,
    progress: Float,
    alpha: Float,
    paper: Color,
    ink: Color,
    accent: Color,
    success: Color,
) {
    drawRoundRect(paper.copy(alpha = alpha), topLeft, panelSize, CornerRadius(2.dp.toPx()))
    val w = panelSize.width
    val h = panelSize.height
    val centerY = topLeft.y + h * 0.5f
    val phoneSize = Size(w * 0.16f, h * 0.52f)
    val phoneOrigin = Offset(topLeft.x + w * 0.12f, centerY - phoneSize.height * 0.5f)
    drawRoundRect(
        color = ink.copy(alpha = 0.8f * alpha),
        topLeft = phoneOrigin,
        size = phoneSize,
        cornerRadius = CornerRadius(2.5.dp.toPx()),
        style = Stroke(1.4.dp.toPx()),
    )
    drawLine(
        color = ink.copy(alpha = 0.55f * alpha),
        start = Offset(phoneOrigin.x + phoneSize.width * 0.35f, phoneOrigin.y + phoneSize.height * 0.81f),
        end = Offset(phoneOrigin.x + phoneSize.width * 0.65f, phoneOrigin.y + phoneSize.height * 0.81f),
        strokeWidth = 1.dp.toPx(),
        cap = StrokeCap.Round,
    )

    val trail = (progress / 0.40f).coerceIn(0f, 1f)
    for (index in 0..4) {
        val dotAlpha = (trail * 5f - index).coerceIn(0f, 1f) * alpha
        drawCircle(
            color = accent.copy(alpha = dotAlpha),
            radius = 1.1.dp.toPx(),
            center = Offset(topLeft.x + w * (0.35f + index * 0.065f), centerY),
        )
    }

    val check = ((progress - 0.40f) / 0.16f).coerceIn(0f, 1f)
    val checkCenter = Offset(topLeft.x + w * 0.78f, centerY)
    val radius = h * 0.22f
    drawCircle(
        color = success.copy(alpha = 0.16f * check * alpha),
        radius = radius,
        center = checkCenter,
    )
    if (check > 0f) {
        val start = checkCenter + Offset(-radius * 0.42f, 0f)
        val corner = checkCenter + Offset(-radius * 0.12f, radius * 0.28f)
        val end = checkCenter + Offset(radius * 0.44f, -radius * 0.34f)
        val path =
            Path().apply {
                moveTo(start.x, start.y)
                val firstSegment = lerp(start, corner, (check / 0.35f).coerceAtMost(1f))
                lineTo(firstSegment.x, firstSegment.y)
                if (check > 0.35f) {
                    val secondSegment = lerp(corner, end, (check - 0.35f) / 0.65f)
                    lineTo(secondSegment.x, secondSegment.y)
                }
            }
        drawPath(path, success.copy(alpha = alpha), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Standard 4x4 Bayer ordered dithering matrix used for tapered 1-bit e-paper ink trails. */
private val BAYER_4X4 =
    arrayOf(
        intArrayOf(0, 8, 2, 10),
        intArrayOf(12, 4, 14, 6),
        intArrayOf(3, 11, 1, 9),
        intArrayOf(15, 7, 13, 5),
    )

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
 * Single label/value row shown in the local "What gets shared" preview ledger.
 */
@Immutable
data class PayloadLedgerEntry(
    val label: String,
    val value: String,
)

/**
 * Local "What gets shared" verification summary, byte budget meter, metric ledger,
 * and collapsible syntax-highlighted JSON preview.
 *
 * Renders the JSON payload with `dev.hossain:compose-highlight` only while expanded so the
 * underlying Highlight.js WebView is created lazily and destroyed on collapse or exit.
 */
@Composable
fun TrmnlCollapsiblePayloadCard(
    byteSize: Int,
    maxBytes: Int,
    payloadText: String,
    ledgerEntries: List<PayloadLedgerEntry> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var expanded by remember(payloadText) { mutableStateOf(false) }
    var copied by remember(payloadText) { mutableStateOf(false) }
    var meterRevealed by remember(payloadText) { mutableStateOf(false) }
    val context = LocalContext.current
    val extendedColors = TrmnlTheme.extendedColors
    val formattedPayload = remember(payloadText) { formatJsonForDisplay(payloadText) }

    LaunchedEffect(payloadText) {
        meterRevealed = true
    }

    val meterFraction =
        remember(byteSize, maxBytes) {
            if (maxBytes <= 0) 0f else (byteSize.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
        }
    val animatedMeter by animateFloatAsState(
        targetValue = if (meterRevealed) meterFraction else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "payloadByteMeter",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "payloadChevronRotation",
    )

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_800L)
            copied = false
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Local verification mark + exact serialized byte count
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = extendedColors.success.rail,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Verified on this phone",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "%,d B / %,d B".format(byteSize, maxBytes),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Calm horizontal byte budget meter (neutral tone, never implying fuller is better)
        val meterDescription = "Payload size %,d bytes of %,d byte limit".format(byteSize, maxBytes)
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        val fillColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f)
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = meterDescription },
        ) {
            drawRoundRect(
                color = trackColor,
                size = size,
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
            val fillWidth = (size.width * animatedMeter).coerceAtLeast(if (byteSize > 0) size.height else 0f)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = fillColor,
                    size = Size(fillWidth.coerceAtMost(size.width), size.height),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                )
            }
        }

        // Local metric ledger showing available totals (omitting absent fields)
        if (ledgerEntries.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ledgerEntries.forEachIndexed { index, entry ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = entry.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = entry.value,
                                style =
                                    MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Collapsible "View exact JSON" disclosure row
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { expanded = !expanded }
                    .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (expanded) "Hide exact JSON" else "View exact JSON",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = if (expanded) "Collapse exact JSON" else "Expand exact JSON",
                tint = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(tween(180)),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(tween(150)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Exact serialized JSON",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("TRMNL Companion JSON", payloadText))
                            copied = true
                        },
                    ) {
                        if (copied) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = extendedColors.success.rail,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Copied",
                                color = extendedColors.success.content,
                            )
                        } else {
                            Text("Copy JSON")
                        }
                    }
                }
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

@OptIn(ExperimentalLayoutApi::class)
@TrmnlComponentPreviews
@Composable
private fun TrmnlCoreComponentsPreview() {
    TRMNLCompanionAppTheme {
        val extendedColors = TrmnlTheme.extendedColors
        Column(
            modifier =
                Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrmnlPaperCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrmnlSectionIconPlate(
                            containerColor = extendedColors.sectionRose,
                            iconRes = R.drawable.ic_heart_outline,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Health Connect",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            TrmnlStatusPill(
                                text = "Ready",
                                colors = extendedColors.success,
                            )
                        }
                    }
                    TrmnlChevronRight()
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TrmnlStatusPill(text = "Ready", colors = extendedColors.success)
                TrmnlStatusPill(text = "Syncing", colors = extendedColors.info)
                TrmnlStatusPill(text = "Foreground only", colors = extendedColors.warning)
                TrmnlStatusPill(text = "Error", colors = extendedColors.errorStatus)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrmnlDisplayIllustration(isConnected = false)
                TrmnlDisplayIllustration(isConnected = true)
            }
        }
    }
}

@TrmnlComponentPreviews
@Composable
private fun TrmnlStatusBannersPreview() {
    TRMNLCompanionAppTheme {
        val extendedColors = TrmnlTheme.extendedColors
        Column(
            modifier =
                Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TrmnlStatusBanner(
                title = "Synced with TRMNL plugin",
                message = "Latest daily summary delivered over HTTPS.",
                colors = extendedColors.success,
            )
            TrmnlStatusBanner(
                title = "Foreground Sync Only",
                message = "Allow Background Read for automatic scheduled refreshes.",
                colors = extendedColors.warning,
            )
            TrmnlStatusBanner(
                title = "Device Unpaired",
                message = "Reconnect your TRMNL display to resume syncing.",
                colors = extendedColors.errorStatus,
            )
        }
    }
}

@TrmnlComponentPreviews
@Composable
private fun TrmnlCollapsiblePayloadCardPreview() {
    TRMNLCompanionAppTheme {
        Box(
            modifier =
                Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp),
        ) {
            TrmnlPaperCard {
                TrmnlCollapsiblePayloadCard(
                    byteSize = 210,
                    maxBytes = 4096,
                    payloadText = """{"schemaVersion":1,"date":"2026-12-26","steps":{"today":8420}}""",
                    ledgerEntries =
                        listOf(
                            PayloadLedgerEntry(label = "Steps", value = "8,420"),
                            PayloadLedgerEntry(label = "Active calories", value = "412 kcal"),
                            PayloadLedgerEntry(label = "Resting heart rate", value = "58 bpm"),
                            PayloadLedgerEntry(
                                label = "Categories",
                                value = "Video 54m, Social 50m, Other 37m, Productivity 19m, Photo 8m",
                            ),
                        ),
                )
            }
        }
    }
}

package us.trmnl.companion.feature.dashboard

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import kotlin.math.abs
import kotlin.math.pow
import us.trmnl.companion.core.ui.R as UiR

/**
 * Page 1 artwork: Android phone sending a subtle pulsing data arc to a TRMNL e-paper display.
 * Uses deferred layout/draw reads of [pageOffsetProvider] for smooth swipe parallax.
 */
@Composable
internal fun PhoneToDisplayArtwork(
    pageOffsetProvider: () -> Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bridgePulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
        label = "pulseProgress",
    )

    PhoneToDisplayDrawing(
        pageOffsetProvider = pageOffsetProvider,
        progress = { pulseProgress },
        modifier = modifier,
        compact = compact,
    )
}

@Composable
internal fun PairingConfirmationArtwork(
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    PhoneToDisplayDrawing(
        pageOffsetProvider = { 0f },
        progress = progress,
        modifier = modifier,
        compact = true,
        confirmsPairing = true,
    )
}

@Composable
private fun PhoneToDisplayDrawing(
    pageOffsetProvider: () -> Float,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    confirmsPairing: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val successDot = TrmnlTheme.extendedColors.success.rail
    val ogFramePainter = painterResource(UiR.drawable.ic_trmnl_og_frame)

    Box(
        modifier =
            modifier.size(
                width = if (compact) 256.dp else 300.dp,
                height =
                    when {
                        confirmsPairing -> 128.dp
                        compact -> 184.dp
                        else -> 220.dp
                    },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val offset = pageOffsetProvider()
                        val clamped = offset.coerceIn(-1f, 1f)
                        scaleX = 1f - abs(clamped) * 0.06f
                        scaleY = 1f - abs(clamped) * 0.06f
                        alpha = 1f - abs(clamped) * 0.35f
                    },
        ) {
            val w = size.width
            val h = size.height
            val offset = pageOffsetProvider().coerceIn(-1f, 1f)

            val t = progress()

            // Soft backdrop glow
            drawCircle(
                color = primary.copy(alpha = 0.08f),
                radius = h * 0.46f,
                center = Offset(w * 0.52f - offset * 24f, h * 0.50f),
            )

            // Left: Modern Android phone outline with center punch-hole camera & gesture pill
            val phoneW = w * 0.175f
            val phoneH = phoneW * 2.05f
            val phoneLeft = w * 0.10f - offset * 34f
            val phoneTop = (h - phoneH) * 0.54f
            val phoneRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx())

            drawRoundRect(
                color = surface,
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = phoneRadius,
            )
            drawRoundRect(
                color = onSurface.copy(alpha = 0.80f),
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = phoneRadius,
                style = Stroke(width = 1.8.dp.toPx()),
            )
            // Center punch-hole camera cutout (Pixel / Galaxy style)
            drawCircle(
                color = onSurface.copy(alpha = 0.65f),
                radius = 2.1.dp.toPx(),
                center = Offset(phoneLeft + phoneW * 0.5f, phoneTop + 6.5.dp.toPx()),
            )
            // Phone mini cards
            val innerPad = phoneW * 0.16f
            val innerW = phoneW - innerPad * 2
            drawRoundRect(
                color = primary.copy(alpha = 0.24f),
                topLeft = Offset(phoneLeft + innerPad, phoneTop + phoneH * 0.21f),
                size = Size(innerW, phoneH * 0.17f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            drawRoundRect(
                color = outlineVariant,
                topLeft = Offset(phoneLeft + innerPad, phoneTop + phoneH * 0.44f),
                size = Size(innerW, phoneH * 0.17f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            drawRoundRect(
                color = outlineVariant.copy(alpha = 0.7f),
                topLeft = Offset(phoneLeft + innerPad, phoneTop + phoneH * 0.67f),
                size = Size(innerW * 0.72f, phoneH * 0.10f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
            // Subtle bottom navigation gesture pill
            val pillW = phoneW * 0.36f
            drawRoundRect(
                color = onSurface.copy(alpha = 0.38f),
                topLeft = Offset(phoneLeft + (phoneW - pillW) * 0.5f, phoneTop + phoneH - 6.dp.toPx()),
                size = Size(pillW, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )

            // Right: Iconic TRMNL OG e-paper display frame (moves slower for parallax separation)
            val dispW = w * 0.56f
            val dispH = dispW * (82f / 124f)
            val dispLeft = w * 0.41f - offset * 14f
            val dispTop = (h - dispH) * 0.48f

            // Chassis fill + recessed e-paper screen fill
            drawRoundRect(
                color = surface,
                topLeft = Offset(dispLeft + dispW * 0.01f, dispTop + dispH * 0.012f),
                size = Size(dispW * 0.98f, dispH * 0.976f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            val windowLeft = dispLeft + dispW * 0.040f
            val windowTop = dispTop + dispH * 0.058f
            val windowW = dispW * 0.920f
            val windowH = dispH * 0.816f
            drawRoundRect(
                color = surfaceVariant,
                topLeft = Offset(windowLeft, windowTop),
                size = Size(windowW, windowH),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            )

            if (confirmsPairing) {
                val center = Offset(windowLeft + windowW * 0.5f, windowTop + windowH * 0.5f)
                val checkProgress = ((t - 0.62f) / 0.38f).coerceIn(0f, 1f)
                if (checkProgress > 0f) {
                    val radius = windowH * 0.31f
                    drawCircle(successDot.copy(alpha = 0.16f * checkProgress), radius, center)
                    val checkPath =
                        Path().apply {
                            moveTo(center.x - radius * 0.46f, center.y)
                            lineTo(center.x - radius * 0.12f, center.y + radius * 0.33f)
                            lineTo(center.x + radius * 0.50f, center.y - radius * 0.38f)
                        }
                    val measure = PathMeasure().apply { setPath(checkPath, forceClosed = false) }
                    val visibleCheck = Path()
                    measure.getSegment(0f, measure.length * checkProgress, visibleCheck)
                    drawPath(visibleCheck, successDot, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                }
            } else {
                // E-paper miniature wellness lines + 7-day sparkline inside the OG screen window
                val screenPadX = windowW * 0.075f
                val screenPadY = windowH * 0.10f
                val screenLeft = windowLeft + screenPadX
                val screenTop = windowTop + screenPadY
                val screenW = windowW - screenPadX * 2

                drawCircle(
                    color = successDot,
                    radius = 3.dp.toPx(),
                    center = Offset(windowLeft + windowW - screenPadX - 2.dp.toPx(), screenTop + 2.5.dp.toPx()),
                )
                drawRoundRect(
                    color = onSurface.copy(alpha = 0.78f),
                    topLeft = Offset(screenLeft, screenTop),
                    size = Size(screenW * 0.42f, 4.5.dp.toPx()),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                )
                drawRoundRect(
                    color = outline.copy(alpha = 0.50f),
                    topLeft = Offset(screenLeft, screenTop + 10.dp.toPx()),
                    size = Size(screenW * 0.70f, 3.5.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
                val barHeights = listOf(0.45f, 0.72f, 0.55f, 0.92f, 0.64f, 0.82f, 0.68f)
                val barAreaTop = screenTop + windowH * 0.28f
                val barAreaH = windowH * 0.50f
                val barStep = screenW / barHeights.size
                val barW = barStep * 0.58f
                barHeights.forEachIndexed { idx, frac ->
                    val bh = barAreaH * frac
                    drawRoundRect(
                        color = if (idx == 3) primary else onSurface.copy(alpha = 0.55f),
                        topLeft = Offset(screenLeft + idx * barStep, barAreaTop + (barAreaH - bh)),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }

            // Overlay iconic TRMNL OG vector chassis, recessed bezel & bottom chin logo
            translate(left = dispLeft, top = dispTop) {
                with(ogFramePainter) {
                    draw(
                        size = Size(dispW, dispH),
                        colorFilter = ColorFilter.tint(onSurface.copy(alpha = 0.90f)),
                    )
                }
            }

            // Curved dashed sync arc from phone to TRMNL display
            val start = Offset(phoneLeft + phoneW + 4.dp.toPx(), phoneTop + phoneH * 0.36f)
            val end = Offset(dispLeft - 4.dp.toPx(), dispTop + dispH * 0.42f)
            val control = Offset((start.x + end.x) * 0.5f, minOf(start.y, end.y) - 34.dp.toPx())

            val arcPath =
                Path().apply {
                    moveTo(start.x, start.y)
                    quadraticTo(control.x, control.y, end.x, end.y)
                }
            if (confirmsPairing) {
                val reveal = (t / 0.62f).coerceIn(0f, 1f)
                val measure = PathMeasure().apply { setPath(arcPath, forceClosed = false) }
                val visibleArc = Path()
                measure.getSegment(0f, measure.length * reveal, visibleArc)
                drawPath(
                    path = visibleArc,
                    color = primary,
                    style =
                        Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 5.dp.toPx()), 0f),
                        ),
                )
            } else {
                drawPath(
                    path = arcPath,
                    color = primary.copy(alpha = 0.45f),
                    style =
                        Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f),
                        ),
                )

                // Animated pulse dot along quadratic Bezier curve
                val oneMinusT = 1f - t
                val px = oneMinusT.pow(2) * start.x + 2 * oneMinusT * t * control.x + t.pow(2) * end.x
                val py = oneMinusT.pow(2) * start.y + 2 * oneMinusT * t * control.y + t.pow(2) * end.y
                drawCircle(
                    color = primary.copy(alpha = 0.24f),
                    radius = 9.dp.toPx(),
                    center = Offset(px, py),
                )
                drawCircle(
                    color = primary,
                    radius = 4.5.dp.toPx(),
                    center = Offset(px, py),
                )
            }
        }
    }
}

/**
 * Page 2 artwork: Opt-in Health Connect and Screen Time sources condensing into a compact summary.
 */
@Composable
internal fun SummariesArtwork(
    pageOffsetProvider: () -> Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val extendedColors = TrmnlTheme.extendedColors

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .widthIn(max = 340.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .graphicsLayer {
                        val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                        translationX = -offset * 48f
                        alpha = 1f - abs(offset) * 0.35f
                    },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ArtworkMetricChip(
                iconRes = UiR.drawable.ic_heart_outline,
                plateColor = extendedColors.sectionRose,
                label = "Health Connect",
                value = "8,420 steps",
                compact = compact,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
            )
            ArtworkMetricChip(
                iconRes = UiR.drawable.ic_clock,
                plateColor = extendedColors.sectionLavender,
                label = "Screen Time",
                value = "2h 22m",
                compact = compact,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
            )
        }

        Surface(
            modifier =
                Modifier.graphicsLayer {
                    val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                    translationX = -offset * 22f
                    scaleX = 1f - abs(offset) * 0.05f
                    scaleY = 1f - abs(offset) * 0.05f
                },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier =
                    Modifier.padding(
                        horizontal = if (compact) 12.dp else 16.dp,
                        vertical = if (compact) 7.dp else 10.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TrmnlStatusPill(
                    text = "< 4 KB",
                    colors = extendedColors.info,
                )
                Text(
                    text = "Compact daily JSON",
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ArtworkMetricChip(
    @DrawableRes iconRes: Int,
    plateColor: Color,
    label: String,
    value: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        ) {
            TrmnlSectionIconPlate(
                containerColor = plateColor,
                iconRes = iconRes,
                size = if (compact) 30.dp else 36.dp,
                iconSize = if (compact) 15.dp else 18.dp,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style =
                    (if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium).copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Page 3 artwork: Luminous concentric privacy shield with three trust pills.
 */
@Composable
internal fun PrivacyShieldArtwork(
    pageOffsetProvider: () -> Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val ringColor = MaterialTheme.colorScheme.primary
    val infiniteTransition = rememberInfiniteTransition(label = "shieldBreath")
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "ringScale",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(if (compact) 104.dp else 136.dp)
                    .graphicsLayer {
                        val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                        translationX = -offset * 24f
                        scaleX = 1f - abs(offset) * 0.08f
                        scaleY = 1f - abs(offset) * 0.08f
                    },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.46f * ringScale
                drawCircle(color = ringColor.copy(alpha = 0.08f), radius = r)
                drawCircle(
                    color = ringColor.copy(alpha = 0.18f),
                    radius = r * 0.76f,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(if (compact) 58.dp else 72.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(UiR.drawable.ic_verified_user_24dp),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(if (compact) 28.dp else 34.dp),
                    )
                }
            }
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                        translationX = -offset * 52f
                    },
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterHorizontally),
        ) {
            TrmnlStatusPill(text = "Zero ads", colors = extendedColors.success)
            TrmnlStatusPill(text = "No app names", colors = extendedColors.info)
            TrmnlStatusPill(text = "30d window", colors = extendedColors.warning)
        }
    }
}

/**
 * Page 4 artwork: Single-use QR pairing card connecting to a ready TRMNL display.
 */
@Composable
internal fun PairReadyArtwork(
    pageOffsetProvider: () -> Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val primary = MaterialTheme.colorScheme.primary

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .widthIn(max = 340.dp)
                .height(IntrinsicSize.Min)
                .graphicsLayer {
                    val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                    translationX = -offset * 28f
                    scaleX = 1f - abs(offset) * 0.06f
                    scaleY = 1f - abs(offset) * 0.06f
                },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, primary.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier =
                    Modifier.padding(
                        vertical = if (compact) 14.dp else 20.dp,
                        horizontal = if (compact) 10.dp else 14.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterVertically),
            ) {
                Icon(
                    painter = painterResource(UiR.drawable.ic_qr_code),
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(if (compact) 32.dp else 40.dp),
                )
                Text(
                    text = "Scan QR",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Text(
                    text = "Single-use code",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }

        Surface(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier =
                    Modifier.padding(
                        vertical = if (compact) 14.dp else 20.dp,
                        horizontal = if (compact) 10.dp else 14.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterVertically),
            ) {
                Icon(
                    painter = painterResource(UiR.drawable.ic_trmnl_glyph),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(if (compact) 30.dp else 38.dp),
                )
                TrmnlStatusPill(
                    text = "Connected",
                    colors = extendedColors.success,
                )
                Text(
                    text = "TRMNL Plugin",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

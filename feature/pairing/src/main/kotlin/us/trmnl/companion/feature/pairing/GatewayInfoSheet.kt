package us.trmnl.companion.feature.pairing

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.core.ui.theme.TrmnlMonoTextStyle
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.core.ui.R as UiR

private const val GATEWAY_REPO_URL = "https://github.com/hossain-khan/trmnl-companion-worker"

/**
 * Material 3 modal bottom sheet explaining what the Gateway Server URL is, how daily summaries
 * flow from Android to the TRMNL display, and how to self-host the open-source gateway.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GatewayInfoBottomSheet(
    isCustomUrl: Boolean,
    endpointUrl: String = CompanionDefaults.DEFAULT_BASE_URL,
    onResetToDefault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    LaunchedEffect(sheetState) {
        sheetState.expand()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        GatewayInfoSheetContent(
            isCustomUrl = isCustomUrl,
            endpointUrl = endpointUrl,
            onResetToDefault = onResetToDefault,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun GatewayInfoSheetContent(
    isCustomUrl: Boolean,
    endpointUrl: String = CompanionDefaults.DEFAULT_BASE_URL,
    onResetToDefault: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val uriHandler = LocalUriHandler.current

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrmnlSectionIconPlate(
                containerColor = extendedColors.sectionSand,
                iconRes = UiR.drawable.ic_cloud_sync,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "About Gateway Server",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "How summaries reach your TRMNL display",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        GatewayFlowDiagram(endpointUrl = endpointUrl)

        InfoSection(
            title = "What it does",
            body =
                "Receives your opt-in, aggregated daily totals over HTTPS (never raw app names " +
                    "or personal text) and serves them to the TRMNL Companion plugin for your e-paper screen.",
        )

        InfoSection(
            title = "Self-hosting (open source)",
            body =
                "Keep the default URL (${CompanionDefaults.DEFAULT_BASE_URL}) for normal use. " +
                    "The gateway server is open source under Apache 2.0, so you can audit it or " +
                    "host your own Cloudflare Worker instance and enter its URL here.",
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OutlinedButton(
                onClick = { uriHandler.openUri(GATEWAY_REPO_URL) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("View Gateway Source on GitHub")
            }

            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Got It")
            }

            if (isCustomUrl) {
                TextButton(
                    onClick = {
                        onResetToDefault()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Reset to Default URL")
                }
            }
        }
    }
}

/**
 * Three-node schematic showing how summaries travel from Android over HTTPS to the gateway and
 * appear on the TRMNL display on its next refresh.
 *
 * Runs one calm normalized pass (`0f -> 1f`) per sheet presentation, cancelling automatically on
 * dismissal. Stacks nodes vertically at large font scales (`>= 1.5x`).
 */
@Composable
private fun GatewayFlowDiagram(
    endpointUrl: String,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val accentColor = MaterialTheme.colorScheme.primary
    val displayUrl = endpointUrl.trim().ifBlank { CompanionDefaults.DEFAULT_BASE_URL }
    val stackedLayout = LocalDensity.current.fontScale >= 1.5f

    val flowProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(180L)
        flowProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1_650, easing = LinearEasing),
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val diagramDescription =
                "How summaries reach your TRMNL display: Android sends daily totals over HTTPS " +
                    "to $displayUrl, then your TRMNL display updates on its next refresh."

            if (stackedLayout) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics { contentDescription = diagramDescription },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FlowNode(
                        iconRes = UiR.drawable.ic_smartphone,
                        label = "Android",
                        caption = "Daily totals",
                        highlighted = false,
                        pulseStrength = { phasePulse(flowProgress.value, start = 0.00f, end = 0.24f) },
                    )
                    VerticalFlowConnector(
                        lineColor = lineColor,
                        dotColor = accentColor,
                        packetProgress = { phaseFraction(flowProgress.value, start = 0.16f, end = 0.48f) },
                    )
                    FlowNode(
                        iconRes = UiR.drawable.ic_cloud_sync,
                        label = "Gateway",
                        caption = "HTTPS",
                        highlighted = true,
                        pulseStrength = { phasePulse(flowProgress.value, start = 0.44f, end = 0.68f) },
                    )
                    VerticalFlowConnector(
                        lineColor = lineColor,
                        dotColor = accentColor,
                        packetProgress = { phaseFraction(flowProgress.value, start = 0.62f, end = 0.86f) },
                    )
                    FlowNode(
                        iconRes = UiR.drawable.ic_display_frame,
                        label = "TRMNL",
                        caption = "Next refresh",
                        highlighted = false,
                        pulseStrength = { phasePulse(flowProgress.value, start = 0.82f, end = 1.00f) },
                        sweepProgress = { phaseFraction(flowProgress.value, start = 0.84f, end = 0.99f) },
                    )
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics { contentDescription = diagramDescription },
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FlowNode(
                        iconRes = UiR.drawable.ic_smartphone,
                        label = "Android",
                        caption = "Daily totals",
                        highlighted = false,
                        pulseStrength = { phasePulse(flowProgress.value, start = 0.00f, end = 0.24f) },
                        modifier = Modifier.weight(1f),
                    )
                    FlowConnector(
                        lineColor = lineColor,
                        dotColor = accentColor,
                        packetProgress = { phaseFraction(flowProgress.value, start = 0.16f, end = 0.48f) },
                        modifier = Modifier.weight(0.45f),
                    )
                    FlowNode(
                        iconRes = UiR.drawable.ic_cloud_sync,
                        label = "Gateway",
                        caption = "HTTPS",
                        highlighted = true,
                        pulseStrength = { phasePulse(flowProgress.value, start = 0.44f, end = 0.68f) },
                        modifier = Modifier.weight(1f),
                    )
                    FlowConnector(
                        lineColor = lineColor,
                        dotColor = accentColor,
                        packetProgress = { phaseFraction(flowProgress.value, start = 0.62f, end = 0.86f) },
                        modifier = Modifier.weight(0.45f),
                    )
                    FlowNode(
                        iconRes = UiR.drawable.ic_display_frame,
                        label = "TRMNL",
                        caption = "Next refresh",
                        highlighted = false,
                        pulseStrength = { phasePulse(flowProgress.value, start = 0.82f, end = 1.00f) },
                        sweepProgress = { phaseFraction(flowProgress.value, start = 0.84f, end = 0.99f) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                SelectionContainer {
                    Text(
                        text = displayUrl,
                        style =
                            TrmnlMonoTextStyle.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 0.sp,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** Smooth 0 -> 1 -> 0 bell pulse while [progress] is within [start]..[end]. */
private fun phasePulse(
    progress: Float,
    start: Float,
    end: Float,
): Float {
    if (progress <= start || progress >= end || end <= start) return 0f
    val t = (progress - start) / (end - start)
    return kotlin.math
        .sin(t * kotlin.math.PI)
        .toFloat()
        .coerceIn(0f, 1f)
}

/** Normalized `0f..1f` fraction while [progress] is inside [start]..[end], or `-1f` outside. */
private fun phaseFraction(
    progress: Float,
    start: Float,
    end: Float,
): Float {
    if (progress <= start || progress >= end || end <= start) return -1f
    return ((progress - start) / (end - start)).coerceIn(0f, 1f)
}

@Composable
private fun FlowNode(
    @DrawableRes iconRes: Int,
    label: String,
    caption: String,
    highlighted: Boolean,
    pulseStrength: () -> Float = { 0f },
    sweepProgress: () -> Float = { -1f },
    modifier: Modifier = Modifier,
) {
    val baseContainer =
        if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        }
    val activeContainer = MaterialTheme.colorScheme.primaryContainer
    val baseBorder =
        if (highlighted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    val activeBorder = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val iconTint =
        if (highlighted) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pulse = pulseStrength()
                val corner = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                val fill = lerp(baseContainer, activeContainer, if (highlighted) pulse * 0.35f else pulse)
                val border = lerp(baseBorder, activeBorder, pulse)
                drawRoundRect(color = fill, cornerRadius = corner)

                val sweep = sweepProgress()
                if (sweep in 0f..1f) {
                    val stripWidth = size.width * 0.28f
                    val stripStart =
                        if (layoutDirection == LayoutDirection.Rtl) {
                            size.width - (size.width + stripWidth) * sweep
                        } else {
                            -stripWidth + (size.width + stripWidth) * sweep
                        }
                    drawRect(
                        color = onSurface.copy(alpha = 0.22f * kotlin.math.sin(sweep * kotlin.math.PI).toFloat()),
                        topLeft = Offset(stripStart, 0f),
                        size = Size(stripWidth, size.height),
                    )
                }

                val strokePx = (1.dp + 0.8.dp * pulse).toPx()
                drawRoundRect(
                    color = border,
                    cornerRadius = corner,
                    style = Stroke(width = strokePx),
                )
            }
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FlowConnector(
    lineColor: Color,
    dotColor: Color,
    packetProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier =
            modifier
                .padding(top = 16.dp)
                .height(12.dp),
    ) {
        val midY = size.height / 2f
        val stroke = 2.dp.toPx()
        val dash = 4.dp.toPx()
        val gap = 3.dp.toPx()
        val arrowSize = 3.5.dp.toPx()
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val startX = if (isRtl) size.width else 0f
        val endX = if (isRtl) 0f else size.width
        val lineEndX = if (isRtl) 4.dp.toPx() else size.width - 4.dp.toPx()

        drawLine(
            color = lineColor,
            start = Offset(startX, midY),
            end = Offset(lineEndX, midY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f),
        )
        // Small directional arrowhead at the logical end
        val arrowBackX = if (isRtl) endX + arrowSize else endX - arrowSize
        drawLine(
            color = dotColor,
            start = Offset(arrowBackX, midY - arrowSize),
            end = Offset(endX, midY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = dotColor,
            start = Offset(arrowBackX, midY + arrowSize),
            end = Offset(endX, midY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        // Single traveling packet moving logically start -> end
        val packet = packetProgress()
        if (packet in 0f..1f) {
            val packetX = startX + (endX - startX) * packet
            val packetAlpha =
                kotlin.math
                    .sin(packet * kotlin.math.PI)
                    .toFloat()
                    .coerceIn(0f, 1f)
            drawCircle(
                color = dotColor.copy(alpha = 0.25f * packetAlpha),
                radius = 5.5.dp.toPx(),
                center = Offset(packetX, midY),
            )
            drawCircle(
                color = dotColor.copy(alpha = 0.95f * packetAlpha),
                radius = 3.dp.toPx(),
                center = Offset(packetX, midY),
            )
        }
    }
}

@Composable
private fun VerticalFlowConnector(
    lineColor: Color,
    dotColor: Color,
    packetProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier =
            modifier
                .width(12.dp)
                .height(22.dp),
    ) {
        val midX = size.width / 2f
        val stroke = 2.dp.toPx()
        val dash = 3.dp.toPx()
        val gap = 2.5.dp.toPx()
        val arrowSize = 3.2.dp.toPx()

        drawLine(
            color = lineColor,
            start = Offset(midX, 0f),
            end = Offset(midX, size.height - 3.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f),
        )
        drawLine(
            color = dotColor,
            start = Offset(midX - arrowSize, size.height - arrowSize),
            end = Offset(midX, size.height),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = dotColor,
            start = Offset(midX + arrowSize, size.height - arrowSize),
            end = Offset(midX, size.height),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        val packet = packetProgress()
        if (packet in 0f..1f) {
            val packetY = size.height * packet
            val packetAlpha =
                kotlin.math
                    .sin(packet * kotlin.math.PI)
                    .toFloat()
                    .coerceIn(0f, 1f)
            drawCircle(
                color = dotColor.copy(alpha = 0.95f * packetAlpha),
                radius = 3.dp.toPx(),
                center = Offset(midX, packetY),
            )
        }
    }
}

@Composable
private fun InfoSection(
    title: String,
    body: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(name = "Gateway Info Sheet - Light", showBackground = true)
@Preview(
    name = "Gateway Info Sheet - Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun GatewayInfoSheetPreview() {
    TRMNLCompanionAppTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            GatewayInfoSheetContent(
                isCustomUrl = true,
                onResetToDefault = {},
                onDismiss = {},
            )
        }
    }
}

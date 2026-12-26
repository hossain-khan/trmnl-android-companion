package us.trmnl.companion.feature.pairing

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            onResetToDefault = onResetToDefault,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun GatewayInfoSheetContent(
    isCustomUrl: Boolean,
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

        GatewayFlowDiagram()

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

@Composable
private fun GatewayFlowDiagram(modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val accentColor = MaterialTheme.colorScheme.primary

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FlowNode(
                    iconRes = UiR.drawable.ic_smartphone,
                    label = "Android",
                    caption = "Daily totals",
                    highlighted = false,
                    modifier = Modifier.weight(1f),
                )
                FlowConnector(
                    lineColor = lineColor,
                    dotColor = accentColor,
                    modifier = Modifier.weight(0.45f),
                )
                FlowNode(
                    iconRes = UiR.drawable.ic_cloud_sync,
                    label = "Gateway",
                    caption = "HTTPS",
                    highlighted = true,
                    modifier = Modifier.weight(1f),
                )
                FlowConnector(
                    lineColor = lineColor,
                    dotColor = accentColor,
                    modifier = Modifier.weight(0.45f),
                )
                FlowNode(
                    iconRes = UiR.drawable.ic_display_frame,
                    label = "TRMNL",
                    caption = "E-paper",
                    highlighted = false,
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = CompanionDefaults.DEFAULT_BASE_URL,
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

@Composable
private fun FlowNode(
    @DrawableRes iconRes: Int,
    label: String,
    caption: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val containerColor =
        if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        }
    val borderColor =
        if (highlighted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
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
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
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
    lineColor: androidx.compose.ui.graphics.Color,
    dotColor: androidx.compose.ui.graphics.Color,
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
        drawLine(
            color = lineColor,
            start = Offset(0f, midY),
            end = Offset(size.width - 4.dp.toPx(), midY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f),
        )
        // Small directional arrowhead at the right end
        val tipX = size.width
        val arrowSize = 3.5.dp.toPx()
        drawLine(
            color = dotColor,
            start = Offset(tipX - arrowSize, midY - arrowSize),
            end = Offset(tipX, midY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = dotColor,
            start = Offset(tipX - arrowSize, midY + arrowSize),
            end = Offset(tipX, midY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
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

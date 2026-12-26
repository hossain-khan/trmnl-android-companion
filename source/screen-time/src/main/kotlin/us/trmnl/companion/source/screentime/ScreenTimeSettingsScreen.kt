package us.trmnl.companion.source.screentime

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.slack.circuit.codegen.annotations.CircuitInject
import com.slack.circuit.runtime.CircuitUiEvent
import com.slack.circuit.runtime.CircuitUiState
import com.slack.circuit.runtime.Navigator
import com.slack.circuit.runtime.presenter.Presenter
import com.slack.circuit.runtime.screen.Screen
import com.slack.circuit.serialization.CircuitSerializable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.ui.components.PayloadLedgerEntry
import us.trmnl.companion.core.ui.components.TrmnlBackIconButton
import us.trmnl.companion.core.ui.components.TrmnlCollapsiblePayloadCard
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusBanner
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import java.time.Instant
import us.trmnl.companion.core.ui.R as UiR

/**
 * Circuit settings screen for Usage Access disclosures, permission status, and local JSON
 * snapshot verification.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object ScreenTimeSettingsScreen : Screen {
    @Immutable
    data class SnapshotPreview(
        val byteSize: Int,
        val maxBytes: Int,
        val payloadText: String,
        val ledgerEntries: List<PayloadLedgerEntry> = emptyList(),
    )

    @Immutable
    data class State(
        val hasUsageAccess: Boolean,
        val snapshotPreview: SnapshotPreview?,
        val snapshotError: String?,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object RefreshPermission : Event

        data object TestSnapshot : Event

        data object NavigateBack : Event
    }
}

@AssistedInject
class ScreenTimeSettingsPresenter(
    @Assisted private val navigator: Navigator,
    private val reader: UsageEventReader,
    private val collector: ScreenTimeCollector,
    private val syncPreferences: SyncPreferencesRepository,
) : Presenter<ScreenTimeSettingsScreen.State> {
    @Composable
    override fun present(): ScreenTimeSettingsScreen.State {
        var hasUsageAccess by remember { mutableStateOf(reader.hasUsageAccessPermission()) }
        var snapshotPreview by remember { mutableStateOf<ScreenTimeSettingsScreen.SnapshotPreview?>(null) }
        var snapshotError by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        return ScreenTimeSettingsScreen.State(
            hasUsageAccess = hasUsageAccess,
            snapshotPreview = snapshotPreview,
            snapshotError = snapshotError,
        ) { event ->
            when (event) {
                ScreenTimeSettingsScreen.Event.RefreshPermission -> {
                    val nowGranted = reader.hasUsageAccessPermission()
                    if (!hasUsageAccess && nowGranted) {
                        scope.launch {
                            syncPreferences.setSourceEnabled(SyncSourceId.SCREEN_TIME, true)
                        }
                    }
                    if (!nowGranted) {
                        snapshotPreview = null
                        snapshotError = null
                    }
                    hasUsageAccess = nowGranted
                }

                ScreenTimeSettingsScreen.Event.TestSnapshot -> {
                    val maxBytes = SyncSourceId.SCREEN_TIME.maxPayloadBytes
                    when (val result = collector.collect(Instant.now())) {
                        is CollectResult.Success -> {
                            if (result.byteSize > maxBytes) {
                                snapshotPreview = null
                                snapshotError =
                                    "Snapshot is %,d B, over the %,d B limit.".format(result.byteSize, maxBytes)
                            } else {
                                snapshotError = null
                                snapshotPreview =
                                    ScreenTimeSettingsScreen.SnapshotPreview(
                                        byteSize = result.byteSize,
                                        maxBytes = maxBytes,
                                        payloadText = result.jsonPayload,
                                        ledgerEntries =
                                            ScreenTimePayloadSerializer
                                                .formatLedgerEntries(result.jsonPayload)
                                                .map { (label, value) -> PayloadLedgerEntry(label, value) },
                                    )
                            }
                        }

                        CollectResult.PermissionDenied -> {
                            snapshotPreview = null
                            snapshotError = "Enable Usage Access in Android Settings first."
                        }

                        is CollectResult.Skipped -> {
                            snapshotPreview = null
                            snapshotError = result.reason
                        }

                        is CollectResult.Error -> {
                            snapshotPreview = null
                            snapshotError = "Error: ${result.message}"
                        }
                    }
                }

                ScreenTimeSettingsScreen.Event.NavigateBack -> {
                    navigator.pop()
                }
            }
        }
    }

    @CircuitInject(ScreenTimeSettingsScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): ScreenTimeSettingsPresenter
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(ScreenTimeSettingsScreen::class, AppScope::class)
@Composable
fun ScreenTimeSettingsContent(
    state: ScreenTimeSettingsScreen.State,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extendedColors = TrmnlTheme.extendedColors

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    state.eventSink(ScreenTimeSettingsScreen.Event.RefreshPermission)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Screen Time") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TrmnlBackIconButton(
                        onClick = { state.eventSink(ScreenTimeSettingsScreen.Event.NavigateBack) },
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrmnlPaperCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrmnlSectionIconPlate(
                        containerColor = extendedColors.sectionLavender,
                        iconRes = UiR.drawable.ic_clock,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Usage Access Disclosure",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Aggregated locally (< 2 KB) · Zero notification text",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TrmnlStatusPill(
                        text = if (state.hasUsageAccess) "Granted" else "Needed",
                        colors = if (state.hasUsageAccess) extendedColors.success else extendedColors.warning,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text =
                        "TRMNL Companion uses Android Usage Access strictly to compute your daily screen time total, " +
                            "unlock count, 7-day trend, and high-level category breakdown for your paired TRMNL e-paper display. " +
                            "Individual app names, notification contents, and window titles are never uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        val packageIntent =
                            Intent(
                                Settings.ACTION_USAGE_ACCESS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                        val fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        runCatching { context.startActivity(packageIntent) }
                            .onFailure { context.startActivity(fallbackIntent) }
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.hasUsageAccess) "Manage Usage Access" else "Open Usage Access Settings")
                }
            }

            TrmnlPaperCard {
                Text(
                    text = "Included Summary Fields",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val fields =
                    listOf(
                        Triple(UiR.drawable.ic_clock, "Daily Screen Time", "Minutes active today"),
                        Triple(UiR.drawable.ic_unlock, "Unlock Count", "Keyguard dismiss events"),
                        Triple(UiR.drawable.ic_calendar, "7-Day Trend", "Rolling daily totals"),
                        Triple(UiR.drawable.ic_category, "Category Breakdown", "Social, Video, Productivity, Other"),
                    )
                fields.forEachIndexed { index, (iconRes, title, subtitle) ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 10.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrmnlSectionIconPlate(
                            containerColor = extendedColors.sectionLavender.copy(alpha = 0.55f),
                            iconRes = iconRes,
                            size = 34.dp,
                            iconSize = 17.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (state.hasUsageAccess) {
                TrmnlPaperCard {
                    Text(
                        text = "What gets shared",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Preview stays on this phone - nothing is uploaded or saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { state.eventSink(ScreenTimeSettingsScreen.Event.TestSnapshot) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Preview on this phone")
                    }
                    var lastNonNullError by remember { mutableStateOf(state.snapshotError) }
                    if (state.snapshotError != null) {
                        lastNonNullError = state.snapshotError
                    }
                    AnimatedVisibility(
                        visible = state.snapshotError != null,
                        enter =
                            expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                            ) + fadeIn(tween(durationMillis = 180)),
                        exit =
                            shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            ) + fadeOut(tween(durationMillis = 140)),
                        label = "screenTimeSnapshotError",
                    ) {
                        val error = state.snapshotError ?: lastNonNullError
                        if (error != null) {
                            Column {
                                Spacer(modifier = Modifier.height(10.dp))
                                TrmnlStatusBanner(
                                    title = "Could not collect snapshot",
                                    message = error,
                                    colors = extendedColors.warning,
                                )
                            }
                        }
                    }

                    var lastNonNullPreview by remember { mutableStateOf(state.snapshotPreview) }
                    if (state.snapshotPreview != null) {
                        lastNonNullPreview = state.snapshotPreview
                    }
                    AnimatedVisibility(
                        visible = state.snapshotPreview != null,
                        enter =
                            expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            ) + fadeIn(tween(durationMillis = 200)),
                        exit =
                            shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                            ) + fadeOut(tween(durationMillis = 140)),
                        label = "screenTimeSnapshotPreview",
                    ) {
                        val preview = state.snapshotPreview ?: lastNonNullPreview
                        if (preview != null) {
                            Column {
                                Spacer(modifier = Modifier.height(12.dp))
                                TrmnlCollapsiblePayloadCard(
                                    byteSize = preview.byteSize,
                                    maxBytes = preview.maxBytes,
                                    payloadText = preview.payloadText,
                                    ledgerEntries = preview.ledgerEntries,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

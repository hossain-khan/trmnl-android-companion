package us.trmnl.companion.source.healthconnect

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.DrawableRes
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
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
 * Circuit settings screen for Health Connect permission disclosures, background sync opt-in,
 * and local JSON snapshot verification.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object HealthConnectSettingsScreen : Screen {
    @Immutable
    data class MetricPermissionRow(
        val label: String,
        @DrawableRes val iconRes: Int,
        val granted: Boolean,
    )

    @Immutable
    data class SnapshotPreview(
        val byteSize: Int,
        val maxBytes: Int,
        val payloadText: String,
        val ledgerEntries: List<PayloadLedgerEntry> = emptyList(),
    )

    @Immutable
    data class State(
        val availability: HealthAvailability,
        val hasAnyForegroundPermission: Boolean,
        val supportsBackgroundRead: Boolean,
        val hasBackgroundPermission: Boolean,
        val metrics: List<MetricPermissionRow>,
        val snapshotPreview: SnapshotPreview?,
        val snapshotError: String?,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object RefreshPermissions : Event

        data object TestSnapshot : Event

        data object NavigateBack : Event
    }
}

@AssistedInject
class HealthConnectSettingsPresenter(
    @Assisted private val navigator: Navigator,
    private val reader: HealthDataReader,
    private val collector: HealthConnectCollector,
    private val syncPreferences: SyncPreferencesRepository,
) : Presenter<HealthConnectSettingsScreen.State> {
    @Composable
    override fun present(): HealthConnectSettingsScreen.State {
        val availability = remember { reader.getAvailability() }
        var refreshTrigger by remember { mutableIntStateOf(0) }
        var previousForegroundPermissions by remember { mutableStateOf<Set<String>?>(null) }
        var snapshot by remember {
            mutableStateOf(HealthPermissionsSnapshot(emptySet(), supportsBackgroundRead = false))
        }
        var snapshotPreview by remember { mutableStateOf<HealthConnectSettingsScreen.SnapshotPreview?>(null) }
        var snapshotError by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(refreshTrigger) {
            val latest = reader.getPermissionsSnapshot()
            val latestForeground =
                latest.grantedPermissions.filterTo(mutableSetOf()) {
                    it in HealthConnectPermissions.FOREGROUND_PERMISSIONS
                }
            val prevForeground = previousForegroundPermissions
            if (prevForeground != null && prevForeground.isEmpty() && latestForeground.isNotEmpty()) {
                syncPreferences.setSourceEnabled(SyncSourceId.HEALTH_CONNECT, true)
            }
            if (latestForeground.isEmpty() || (prevForeground != null && (prevForeground - latestForeground).isNotEmpty())) {
                snapshotPreview = null
                snapshotError = null
            }
            previousForegroundPermissions = latestForeground
            snapshot = latest
        }

        val granted = snapshot.grantedPermissions
        val hasAnyForeground = granted.any { it in HealthConnectPermissions.FOREGROUND_PERMISSIONS }
        val hasBackground = HealthConnectPermissions.READ_BACKGROUND in granted

        val metricRows =
            remember(granted) {
                listOf(
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Steps & 7-Day Trend",
                        iconRes = UiR.drawable.ic_steps,
                        granted = HealthConnectPermissions.READ_STEPS in granted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Sleep & Real Stages",
                        iconRes = UiR.drawable.ic_moon,
                        granted = HealthConnectPermissions.READ_SLEEP in granted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Heart Rate (Resting & Peak)",
                        iconRes = UiR.drawable.ic_heart_outline,
                        granted = HealthConnectPermissions.READ_HEART_RATE in granted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Active Calories",
                        iconRes = UiR.drawable.ic_flame,
                        granted = HealthConnectPermissions.READ_ACTIVE_CALORIES in granted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Workouts",
                        iconRes = UiR.drawable.ic_workout,
                        granted = HealthConnectPermissions.READ_EXERCISE in granted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "HRV (RMSSD)",
                        iconRes = UiR.drawable.ic_trend,
                        granted = HealthConnectPermissions.READ_HRV in granted,
                    ),
                )
            }

        return HealthConnectSettingsScreen.State(
            availability = availability,
            hasAnyForegroundPermission = hasAnyForeground,
            supportsBackgroundRead = snapshot.supportsBackgroundRead,
            hasBackgroundPermission = hasBackground,
            metrics = metricRows,
            snapshotPreview = snapshotPreview,
            snapshotError = snapshotError,
        ) { event ->
            when (event) {
                HealthConnectSettingsScreen.Event.RefreshPermissions -> {
                    refreshTrigger++
                }

                HealthConnectSettingsScreen.Event.TestSnapshot -> {
                    scope.launch {
                        val maxBytes = SyncSourceId.HEALTH_CONNECT.maxPayloadBytes
                        when (val result = collector.collect(Instant.now())) {
                            is CollectResult.Success -> {
                                if (result.byteSize > maxBytes) {
                                    snapshotPreview = null
                                    snapshotError =
                                        "Snapshot is %,d B, over the %,d B limit.".format(result.byteSize, maxBytes)
                                } else {
                                    snapshotError = null
                                    snapshotPreview =
                                        HealthConnectSettingsScreen.SnapshotPreview(
                                            byteSize = result.byteSize,
                                            maxBytes = maxBytes,
                                            payloadText = result.jsonPayload,
                                            ledgerEntries =
                                                HealthPayloadSerializer
                                                    .formatLedgerEntries(result.jsonPayload)
                                                    .map { (label, value) -> PayloadLedgerEntry(label, value) },
                                        )
                                }
                            }

                            CollectResult.PermissionDenied -> {
                                snapshotPreview = null
                                snapshotError = "Grant at least one Health Connect permission first."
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
                }

                HealthConnectSettingsScreen.Event.NavigateBack -> {
                    navigator.pop()
                }
            }
        }
    }

    @CircuitInject(HealthConnectSettingsScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): HealthConnectSettingsPresenter
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(HealthConnectSettingsScreen::class, AppScope::class)
@Composable
fun HealthConnectSettingsContent(
    state: HealthConnectSettingsScreen.State,
    modifier: Modifier = Modifier,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = PermissionController.createRequestPermissionResultContract(),
        ) {
            state.eventSink(HealthConnectSettingsScreen.Event.RefreshPermissions)
        }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Health Connect") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TrmnlBackIconButton(
                        onClick = { state.eventSink(HealthConnectSettingsScreen.Event.NavigateBack) },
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
            if (state.availability != HealthAvailability.Available) {
                TrmnlStatusBanner(
                    title = "Health Connect Unavailable",
                    message =
                        when (state.availability) {
                            HealthAvailability.ProviderUpdateRequired -> {
                                "Install or update Health Connect from Google Play to enable health telemetry."
                            }

                            else -> {
                                "Health Connect is not supported on this device."
                            }
                        },
                    colors = extendedColors.errorStatus,
                )
            } else if (state.hasAnyForegroundPermission && state.supportsBackgroundRead && !state.hasBackgroundPermission) {
                TrmnlStatusBanner(
                    title = "Foreground Sync Only",
                    message =
                        "Grant optional background read access so your TRMNL display can refresh automatically in the background.",
                    colors = extendedColors.warning,
                )
            }

            TrmnlPaperCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrmnlSectionIconPlate(
                        containerColor = extendedColors.sectionRose,
                        iconRes = UiR.drawable.ic_heart_outline,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Read-Only Health Disclosure",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Aggregated locally (< 4 KB) · Zero ads or tracking",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text =
                        "TRMNL Companion reads only the categories you select below to build a compact daily summary " +
                            "for your paired TRMNL e-paper display. Raw health records stay on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { permissionLauncher.launch(HealthConnectPermissions.FOREGROUND_PERMISSIONS) },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = state.availability == HealthAvailability.Available,
                ) {
                    Text(
                        if (state.hasAnyForegroundPermission) {
                            "Update Health Permissions"
                        } else {
                            "Grant Health Permissions"
                        },
                    )
                }

                if (state.hasAnyForegroundPermission && state.supportsBackgroundRead && !state.hasBackgroundPermission) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { permissionLauncher.launch(setOf(HealthConnectPermissions.READ_BACKGROUND)) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enable Background Sync")
                    }
                }
            }

            TrmnlPaperCard {
                Text(
                    text = "Metric Permissions",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))
                state.metrics.forEachIndexed { index, metric ->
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
                            containerColor = extendedColors.sectionRose.copy(alpha = 0.55f),
                            iconRes = metric.iconRes,
                            size = 34.dp,
                            iconSize = 17.dp,
                        )
                        Text(
                            text = metric.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TrmnlStatusPill(
                            text = if (metric.granted) "Granted" else "Not granted",
                            colors = if (metric.granted) extendedColors.success else extendedColors.warning,
                        )
                    }
                }
            }

            if (state.hasAnyForegroundPermission) {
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
                        onClick = { state.eventSink(HealthConnectSettingsScreen.Event.TestSnapshot) },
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
                        label = "healthSnapshotError",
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
                        label = "healthSnapshotPreview",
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

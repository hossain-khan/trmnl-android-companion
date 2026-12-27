package us.trmnl.companion.source.healthconnect

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.StatusColorTriplet
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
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
        val newlyGranted: Boolean,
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
        val permissionsResolved: Boolean,
        val permissionFeedbackTitle: String?,
        val syncEnabled: Boolean?,
        val hasAnyForegroundPermission: Boolean,
        val supportsBackgroundRead: Boolean,
        val hasBackgroundPermission: Boolean,
        val metrics: List<MetricPermissionRow>,
        val isGeneratingPreview: Boolean = false,
        val snapshotPreview: SnapshotPreview?,
        val snapshotError: String?,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object RefreshPermissions : Event

        data object PermissionRequestStarted : Event

        data object PermissionRequestFinished : Event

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
        var snapshot by remember { mutableStateOf<HealthPermissionsSnapshot?>(null) }
        var requestBaseline by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
        var requestFinished by rememberSaveable { mutableStateOf(false) }
        var newlyGranted by remember { mutableStateOf(emptySet<String>()) }
        var previewJob by remember { mutableStateOf<Job?>(null) }
        var isGeneratingPreview by remember { mutableStateOf(false) }
        val metadata by remember(syncPreferences) {
            syncPreferences.observeAllMetadata()
        }.collectAsState(initial = null)
        var snapshotPreview by remember { mutableStateOf<HealthConnectSettingsScreen.SnapshotPreview?>(null) }
        var snapshotError by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(refreshTrigger) {
            val requestInProgress = requestBaseline != null && !requestFinished
            val completedBaseline = requestBaseline?.toSet()?.takeIf { requestFinished }
            val latest = reader.getPermissionsSnapshot()
            val change =
                resolveHealthPermissionChange(
                    previous = snapshot?.grantedPermissions,
                    current = latest.grantedPermissions,
                    requestBaseline = completedBaseline,
                )
            if (change.invalidatePreview) {
                previewJob?.cancel()
                previewJob = null
                isGeneratingPreview = false
                snapshotPreview = null
                snapshotError = null
            }
            if (completedBaseline != null) {
                newlyGranted = change.newlyGranted
                requestBaseline = null
                requestFinished = false
            } else {
                newlyGranted = newlyGranted intersect latest.grantedPermissions
            }
            snapshot = latest
            if (change.enableSource && !requestInProgress) {
                scope.launch { syncPreferences.setSourceEnabled(SyncSourceId.HEALTH_CONNECT, true) }
            }
        }

        val granted = snapshot?.grantedPermissions.orEmpty()
        val hasAnyForeground = granted.any { it in HealthConnectPermissions.FOREGROUND_PERMISSIONS }
        val hasBackground = HealthConnectPermissions.READ_BACKGROUND in granted

        val metricRows =
            remember(granted, newlyGranted) {
                listOf(
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Steps & 7-Day Trend",
                        iconRes = UiR.drawable.ic_steps,
                        granted = HealthConnectPermissions.READ_STEPS in granted,
                        newlyGranted = HealthConnectPermissions.READ_STEPS in newlyGranted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Sleep & Real Stages",
                        iconRes = UiR.drawable.ic_moon,
                        granted = HealthConnectPermissions.READ_SLEEP in granted,
                        newlyGranted = HealthConnectPermissions.READ_SLEEP in newlyGranted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Heart Rate (Resting & Peak)",
                        iconRes = UiR.drawable.ic_heart_outline,
                        granted = HealthConnectPermissions.READ_HEART_RATE in granted,
                        newlyGranted = HealthConnectPermissions.READ_HEART_RATE in newlyGranted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Active Calories",
                        iconRes = UiR.drawable.ic_flame,
                        granted = HealthConnectPermissions.READ_ACTIVE_CALORIES in granted,
                        newlyGranted = HealthConnectPermissions.READ_ACTIVE_CALORIES in newlyGranted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "Workouts",
                        iconRes = UiR.drawable.ic_workout,
                        granted = HealthConnectPermissions.READ_EXERCISE in granted,
                        newlyGranted = HealthConnectPermissions.READ_EXERCISE in newlyGranted,
                    ),
                    HealthConnectSettingsScreen.MetricPermissionRow(
                        label = "HRV (RMSSD)",
                        iconRes = UiR.drawable.ic_trend,
                        granted = HealthConnectPermissions.READ_HRV in granted,
                        newlyGranted = HealthConnectPermissions.READ_HRV in newlyGranted,
                    ),
                )
            }

        return HealthConnectSettingsScreen.State(
            availability = availability,
            permissionsResolved = snapshot != null,
            permissionFeedbackTitle = healthPermissionFeedbackTitle(newlyGranted),
            syncEnabled = metadata?.let { it[SyncSourceId.HEALTH_CONNECT]?.enabled == true },
            hasAnyForegroundPermission = hasAnyForeground,
            supportsBackgroundRead = snapshot?.supportsBackgroundRead == true,
            hasBackgroundPermission = hasBackground,
            metrics = metricRows,
            isGeneratingPreview = isGeneratingPreview,
            snapshotPreview = snapshotPreview,
            snapshotError = snapshotError,
        ) { event ->
            when (event) {
                HealthConnectSettingsScreen.Event.RefreshPermissions -> {
                    refreshTrigger++
                }

                HealthConnectSettingsScreen.Event.PermissionRequestStarted -> {
                    if (snapshot == null) return@State
                    requestBaseline = ArrayList(granted)
                    requestFinished = false
                    newlyGranted = emptySet()
                }

                HealthConnectSettingsScreen.Event.PermissionRequestFinished -> {
                    requestFinished = requestBaseline != null
                    refreshTrigger++
                }

                HealthConnectSettingsScreen.Event.TestSnapshot -> {
                    if (!hasAnyForeground || isGeneratingPreview) return@State
                    previewJob?.cancel()
                    isGeneratingPreview = true
                    previewJob =
                        scope.launch {
                            try {
                                val maxBytes = SyncSourceId.HEALTH_CONNECT.maxPayloadBytes
                                val result = collector.collect(Instant.now())
                                ensureActive()
                                when (result) {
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
                            } finally {
                                isGeneratingPreview = false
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
            state.eventSink(HealthConnectSettingsScreen.Event.PermissionRequestFinished)
        }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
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
                        "You can sync when the app is open. Background read access is optional.",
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
                        "TRMNL Companion reads only the categories you allow in Health Connect to build a compact daily summary " +
                            "for your paired TRMNL e-paper display. Raw health records stay on your device. " +
                            "Granting your first category also turns on Health Connect sync in this app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                val requestHealthPermissions = {
                    state.eventSink(HealthConnectSettingsScreen.Event.PermissionRequestStarted)
                    permissionLauncher.launch(HealthConnectPermissions.FOREGROUND_PERMISSIONS)
                }
                if (state.hasAnyForegroundPermission) {
                    OutlinedButton(
                        onClick = requestHealthPermissions,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Manage Health Permissions")
                    }
                } else {
                    Button(
                        onClick = requestHealthPermissions,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = state.permissionsResolved && state.availability == HealthAvailability.Available,
                    ) {
                        Text("Grant Health Permissions")
                    }
                }

                if (state.hasAnyForegroundPermission && state.supportsBackgroundRead && !state.hasBackgroundPermission) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            state.eventSink(HealthConnectSettingsScreen.Event.PermissionRequestStarted)
                            permissionLauncher.launch(setOf(HealthConnectPermissions.READ_BACKGROUND))
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Allow Background Read")
                    }
                }
            }

            AnimatedVisibility(
                visible = state.permissionFeedbackTitle != null,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = ExitTransition.None,
                label = "healthPermissionFeedback",
            ) {
                state.permissionFeedbackTitle?.let { title ->
                    TrmnlStatusBanner(
                        title = title,
                        message =
                            when (state.syncEnabled) {
                                true -> "Health Connect sync is on in the app. You can preview your summary below."
                                else -> "You can preview your summary below."
                            },
                        colors = extendedColors.success,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }

            AnimatedVisibility(
                visible = state.hasAnyForegroundPermission,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = ExitTransition.None,
                label = "healthPreviewAccess",
            ) {
                key(state.metrics.map { it.granted }) {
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
                            enabled = !state.isGeneratingPreview,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (state.isGeneratingPreview) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generating preview...")
                            } else {
                                Text("Preview on this phone")
                            }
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

            TrmnlPaperCard {
                val optionalColors =
                    StatusColorTriplet(
                        container = MaterialTheme.colorScheme.surfaceContainer,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                        rail = MaterialTheme.colorScheme.outlineVariant,
                    )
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
                        val permissionAlpha = remember { Animatable(1f) }
                        LaunchedEffect(metric.newlyGranted) {
                            if (metric.newlyGranted) {
                                permissionAlpha.snapTo(0.45f)
                                permissionAlpha.animateTo(1f, tween(durationMillis = 240))
                            } else {
                                permissionAlpha.snapTo(1f)
                            }
                        }
                        TrmnlStatusPill(
                            text =
                                when {
                                    !state.permissionsResolved -> "Checking…"
                                    metric.granted -> "Granted"
                                    else -> "Optional"
                                },
                            colors = if (metric.granted) extendedColors.success else optionalColors,
                            modifier = Modifier.graphicsLayer { alpha = permissionAlpha.value },
                        )
                    }
                }
            }
        }
    }
}

@TrmnlScreenPreviews
@Composable
private fun HealthConnectSettingsPreview() {
    TRMNLCompanionAppTheme {
        HealthConnectSettingsContent(
            state =
                HealthConnectSettingsScreen.State(
                    availability = HealthAvailability.Available,
                    permissionsResolved = true,
                    permissionFeedbackTitle = null,
                    syncEnabled = true,
                    hasAnyForegroundPermission = true,
                    supportsBackgroundRead = true,
                    hasBackgroundPermission = false,
                    metrics =
                        listOf(
                            HealthConnectSettingsScreen.MetricPermissionRow(
                                label = "Steps & 7-Day Trend",
                                iconRes = UiR.drawable.ic_steps,
                                granted = true,
                                newlyGranted = false,
                            ),
                            HealthConnectSettingsScreen.MetricPermissionRow(
                                label = "Sleep & Real Stages",
                                iconRes = UiR.drawable.ic_moon,
                                granted = true,
                                newlyGranted = false,
                            ),
                            HealthConnectSettingsScreen.MetricPermissionRow(
                                label = "Heart Rate (Resting & Peak)",
                                iconRes = UiR.drawable.ic_heart_outline,
                                granted = true,
                                newlyGranted = false,
                            ),
                            HealthConnectSettingsScreen.MetricPermissionRow(
                                label = "Active Calories",
                                iconRes = UiR.drawable.ic_flame,
                                granted = true,
                                newlyGranted = false,
                            ),
                        ),
                    snapshotPreview =
                        HealthConnectSettingsScreen.SnapshotPreview(
                            byteSize = 210,
                            maxBytes = 4096,
                            payloadText = """{"schemaVersion":1,"date":"2026-12-26","steps":{"today":8420}}""",
                            ledgerEntries =
                                listOf(
                                    PayloadLedgerEntry(label = "Steps", value = "8,420"),
                                    PayloadLedgerEntry(label = "Active calories", value = "412 kcal"),
                                ),
                        ),
                    snapshotError = null,
                    eventSink = {},
                ),
        )
    }
}

package us.trmnl.companion.feature.dashboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingState
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.BatteryRestrictionChecker
import us.trmnl.companion.core.sync.StaleSyncNotifier
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.core.sync.SyncSource
import us.trmnl.companion.core.ui.components.TrmnlChevronRight
import us.trmnl.companion.core.ui.components.TrmnlDisplayIllustration
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusBanner
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.feature.pairing.PairingScreen
import us.trmnl.companion.feature.privacy.PrivacyPolicyScreen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import us.trmnl.companion.core.ui.R as UiR

/**
 * Main Circuit screen displaying pairing status, manual sync controls, and all registered [SyncSource] toggles.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object DashboardScreen : Screen {
    @Immutable
    data class SourceItem(
        val id: SyncSourceId,
        val displayName: String,
        val description: String,
        val status: SourceStatus,
        val enabled: Boolean,
        val lastSyncLabel: String?,
        val lastError: String?,
        val settingsScreen: Screen,
    )

    @Immutable
    data class SyncHistoryItem(
        val timestampLabel: String,
        val sourceLabel: String,
        val outcome: SyncLogOutcome,
        val detailLabel: String,
        val isManual: Boolean,
    )

    @Immutable
    data class State(
        val pairingState: PairingState,
        val unpairedReason: String?,
        val isSyncing: Boolean,
        val syncMessage: String?,
        val syncIntervalMinutes: Long,
        val isBackgroundRestricted: Boolean,
        val staleSyncAlertsEnabled: Boolean,
        val sources: List<SourceItem>,
        val recentHistory: List<SyncHistoryItem>,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object OpenPairing : Event

        data object OpenPrivacy : Event

        data object TriggerSyncNow : Event

        data object DismissSyncMessage : Event

        data object RefreshStatuses : Event

        data object ClearHistory : Event

        data class SelectSyncInterval(
            val minutes: Long,
        ) : Event

        data class ToggleStaleSyncAlerts(
            val enabled: Boolean,
        ) : Event

        data class ToggleSourceEnabled(
            val sourceId: SyncSourceId,
            val enabled: Boolean,
        ) : Event

        data class OpenSourceSettings(
            val screen: Screen,
        ) : Event
    }
}

@AssistedInject
class DashboardPresenter(
    @Assisted private val navigator: Navigator,
    private val credentialStore: CredentialStore,
    private val syncPreferences: SyncPreferencesRepository,
    private val syncScheduler: SyncScheduler,
    private val batteryRestrictionChecker: BatteryRestrictionChecker,
    private val staleSyncNotifier: StaleSyncNotifier,
    private val syncSources: Set<SyncSource>,
) : Presenter<DashboardScreen.State> {
    @Composable
    override fun present(): DashboardScreen.State {
        val credentials by credentialStore.credentials.collectAsState(initial = null)
        val unpairedReason by syncPreferences.unpairedReason.collectAsState(initial = null)
        val metadataMap by syncPreferences.observeAllMetadata().collectAsState(initial = emptyMap())
        val syncIntervalMinutes by syncPreferences.syncIntervalMinutes.collectAsState(
            initial = SyncScheduler.DEFAULT_INTERVAL_MINUTES,
        )
        val staleSyncAlertsEnabled by syncPreferences.staleSyncAlertsEnabled.collectAsState(initial = false)
        val rawHistory by syncPreferences.syncHistory.collectAsState(initial = emptyList())
        val lastManualSummary by syncPreferences.lastManualSyncSummary.collectAsState(initial = null)
        val isSyncing by syncScheduler.observeManualSyncRunning().collectAsState(initial = false)
        var refreshTrigger by remember { mutableIntStateOf(0) }
        var isBackgroundRestricted by remember {
            mutableStateOf(batteryRestrictionChecker.isBackgroundRestricted())
        }
        val scope = rememberCoroutineScope()

        LaunchedEffect(refreshTrigger) {
            isBackgroundRestricted = batteryRestrictionChecker.isBackgroundRestricted()
        }

        val pairingState =
            remember(credentials, unpairedReason) {
                val creds = credentials
                if (creds == null) {
                    PairingState.Unpaired(reason = unpairedReason)
                } else {
                    PairingState.Paired(
                        deviceId = creds.deviceId,
                        baseUrl = creds.baseUrl,
                        pairedAtEpochMs = creds.pairedAtEpochMs,
                    )
                }
            }

        val sortedSources = remember(syncSources) { syncSources.sortedBy { it.id.ordinal } }
        val statuses by produceState(
            initialValue = emptyMap<SyncSourceId, SourceStatus>(),
            sortedSources,
            refreshTrigger,
        ) {
            value = sortedSources.associate { source -> source.id to source.checkStatus() }
        }

        val sourceItems =
            remember(sortedSources, statuses, metadataMap) {
                sortedSources.map { source ->
                    val meta = metadataMap[source.id]
                    DashboardScreen.SourceItem(
                        id = source.id,
                        displayName = source.displayName,
                        description = source.description,
                        status = statuses[source.id] ?: SourceStatus.PermissionRequired,
                        enabled = meta?.enabled ?: false,
                        lastSyncLabel = meta?.lastSyncEpochMs?.let(::formatSyncTime),
                        lastError = meta?.lastError,
                        settingsScreen = source.settingsScreen,
                    )
                }
            }

        val historyItems =
            remember(rawHistory) {
                rawHistory.map { entry -> entry.toHistoryItem() }
            }

        return DashboardScreen.State(
            pairingState = pairingState,
            unpairedReason = unpairedReason,
            isSyncing = isSyncing,
            syncMessage = lastManualSummary,
            syncIntervalMinutes = syncIntervalMinutes,
            isBackgroundRestricted = isBackgroundRestricted,
            staleSyncAlertsEnabled = staleSyncAlertsEnabled,
            sources = sourceItems,
            recentHistory = historyItems,
        ) { event ->
            when (event) {
                DashboardScreen.Event.OpenPairing -> {
                    navigator.goTo(PairingScreen())
                }

                DashboardScreen.Event.OpenPrivacy -> {
                    navigator.goTo(PrivacyPolicyScreen)
                }

                DashboardScreen.Event.TriggerSyncNow -> {
                    scope.launch { syncPreferences.setLastManualSyncSummary(null) }
                    syncScheduler.triggerImmediateSync()
                }

                DashboardScreen.Event.DismissSyncMessage -> {
                    scope.launch { syncPreferences.setLastManualSyncSummary(null) }
                }

                DashboardScreen.Event.RefreshStatuses -> {
                    refreshTrigger++
                }

                DashboardScreen.Event.ClearHistory -> {
                    scope.launch { syncPreferences.clearSyncHistory() }
                }

                is DashboardScreen.Event.SelectSyncInterval -> {
                    scope.launch {
                        syncPreferences.setSyncIntervalMinutes(event.minutes)
                        if (pairingState is PairingState.Paired) {
                            syncScheduler.schedulePeriodicSync(intervalMinutes = event.minutes, replace = true)
                        }
                    }
                }

                is DashboardScreen.Event.ToggleStaleSyncAlerts -> {
                    scope.launch {
                        syncPreferences.setStaleSyncAlertsEnabled(event.enabled)
                        if (!event.enabled) {
                            staleSyncNotifier.clearNotification()
                        }
                    }
                }

                is DashboardScreen.Event.ToggleSourceEnabled -> {
                    scope.launch {
                        syncPreferences.setSourceEnabled(event.sourceId, event.enabled)
                    }
                }

                is DashboardScreen.Event.OpenSourceSettings -> {
                    navigator.goTo(event.screen)
                }
            }
        }
    }

    @CircuitInject(DashboardScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): DashboardPresenter
    }

    companion object {
        private val timeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm")

        private fun formatSyncTime(epochMs: Long): String =
            Instant
                .ofEpochMilli(epochMs)
                .atZone(ZoneId.systemDefault())
                .format(timeFormatter)

        private fun SyncLogEntry.toHistoryItem(): DashboardScreen.SyncHistoryItem {
            val sourceLabel =
                when (sourceId) {
                    SyncSourceId.HEALTH_CONNECT -> "Health Connect"
                    SyncSourceId.SCREEN_TIME -> "Screen Time"
                }
            val detailParts =
                buildList {
                    if (byteSize != null) add("$byteSize B")
                    if (!message.isNullOrBlank() && outcome != SyncLogOutcome.UNCHANGED) add(message)
                    if (isManual) add("Manual")
                }
            return DashboardScreen.SyncHistoryItem(
                timestampLabel = formatSyncTime(timestampEpochMs),
                sourceLabel = sourceLabel,
                outcome = outcome,
                detailLabel = detailParts.joinToString(" · "),
                isManual = isManual,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(DashboardScreen::class, AppScope::class)
@Composable
fun DashboardContent(
    state: DashboardScreen.State,
    modifier: Modifier = Modifier,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.syncMessage) {
        val message = state.syncMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        state.eventSink(DashboardScreen.Event.DismissSyncMessage)
    }

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    state.eventSink(DashboardScreen.Event.RefreshStatuses)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("TRMNL Companion") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                actions = {
                    IconButton(onClick = { state.eventSink(DashboardScreen.Event.OpenPrivacy) }) {
                        Icon(
                            painter = painterResource(UiR.drawable.ic_verified_user_24dp),
                            contentDescription = "Privacy & Disclosures",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(innerPadding),
            contentPadding =
                PaddingValues(
                    start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                    top = innerPadding.calculateTopPadding() + 12.dp,
                    end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                    bottom = innerPadding.calculateBottomPadding() + 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.unpairedReason?.let { reason ->
                item(key = "revoked_banner") {
                    TrmnlStatusBanner(
                        title = "Device Unpaired",
                        message = reason,
                        colors = extendedColors.errorStatus,
                    )
                }
            }

            item(key = "pairing_card") {
                PairingStatusCard(
                    pairingState = state.pairingState,
                    isSyncing = state.isSyncing,
                    syncIntervalMinutes = state.syncIntervalMinutes,
                    onOpenPairing = { state.eventSink(DashboardScreen.Event.OpenPairing) },
                    onSyncNow = { state.eventSink(DashboardScreen.Event.TriggerSyncNow) },
                    onSelectInterval = { minutes ->
                        state.eventSink(DashboardScreen.Event.SelectSyncInterval(minutes))
                    },
                )
            }

            item(key = "sources_header") {
                Text(
                    text = "Data Sources",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp),
                )
            }

            items(items = state.sources, key = { it.id.name }) { source ->
                SourceCard(
                    source = source,
                    onClick = { state.eventSink(DashboardScreen.Event.OpenSourceSettings(source.settingsScreen)) },
                    onToggleEnabled = { enabled ->
                        state.eventSink(DashboardScreen.Event.ToggleSourceEnabled(source.id, enabled))
                    },
                )
            }

            if (state.pairingState is PairingState.Paired &&
                state.isBackgroundRestricted &&
                state.sources.any { it.enabled }
            ) {
                item(key = "battery_warning") {
                    BatteryRestrictionCard()
                }
            }

            if (state.pairingState is PairingState.Paired) {
                item(key = "sync_health_card") {
                    SyncHealthCard(
                        staleSyncAlertsEnabled = state.staleSyncAlertsEnabled,
                        onToggleAlerts = { enabled ->
                            state.eventSink(DashboardScreen.Event.ToggleStaleSyncAlerts(enabled))
                        },
                    )
                }
            }

            if (state.recentHistory.isNotEmpty()) {
                item(key = "recent_activity_card") {
                    RecentActivityCard(
                        items = state.recentHistory,
                        onClear = { state.eventSink(DashboardScreen.Event.ClearHistory) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PairingStatusCard(
    pairingState: PairingState,
    isSyncing: Boolean,
    syncIntervalMinutes: Long,
    onOpenPairing: () -> Unit,
    onSyncNow: () -> Unit,
    onSelectInterval: (Long) -> Unit,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val isPaired = pairingState is PairingState.Paired

    TrmnlPaperCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TrmnlStatusPill(
                    text = if (isPaired) "Connected" else "Not Paired",
                    colors = if (isPaired) extendedColors.success else extendedColors.info,
                )
                Text(
                    text =
                        when (pairingState) {
                            is PairingState.Unpaired -> "Pair your TRMNL display"
                            is PairingState.Paired -> "TRMNL Display"
                        },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text =
                        when (pairingState) {
                            is PairingState.Unpaired -> CompanionDefaults.DEFAULT_BASE_URL
                            is PairingState.Paired -> pairingState.baseUrl
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            TrmnlDisplayIllustration(isConnected = isPaired)
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (pairingState) {
            is PairingState.Unpaired -> {
                Text(
                    text = "Scan a single-use QR code from your TRMNL plugin settings to start syncing opt-in summaries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onOpenPairing,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        painter = painterResource(UiR.drawable.ic_qr_code),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pair Display")
                }
            }

            is PairingState.Paired -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Syncing…")
                        } else {
                            Icon(
                                painter = painterResource(UiR.drawable.ic_sync),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sync Now")
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenPairing,
                        shape = CircleShape,
                    ) {
                        Text("Manage")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Syncs ${formatCadenceLabel(syncIntervalMinutes)}",
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SyncPreferencesRepository.SUPPORTED_INTERVALS_MINUTES.forEach { minutes ->
                        val selected = syncIntervalMinutes == minutes
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectInterval(minutes) },
                            label = {
                                Text(
                                    text = formatIntervalChip(minutes),
                                    style =
                                        MaterialTheme.typography.labelMedium.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                )
                            },
                            shape = CircleShape,
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryRestrictionCard() {
    val context = LocalContext.current
    val extendedColors = TrmnlTheme.extendedColors

    TrmnlPaperCard {
        TrmnlStatusBanner(
            title = "Background sync restricted",
            message =
                "Battery optimization may delay automatic updates to your TRMNL display. " +
                    "Allow unrestricted background use for more reliable syncing.",
            colors = extendedColors.warning,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                val appDetailsIntent =
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                runCatching { context.startActivity(batteryIntent) }
                    .onFailure { context.startActivity(appDetailsIntent) }
            },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Battery Settings")
        }
    }
}

@Composable
private fun SyncHealthCard(
    staleSyncAlertsEnabled: Boolean,
    onToggleAlerts: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) {
                onToggleAlerts(true)
            }
        }

    TrmnlPaperCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Stale sync alerts",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "One quiet notification if a source fails 3 times or stalls over 24h.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = staleSyncAlertsEnabled,
                onCheckedChange = { wantEnabled ->
                    if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted =
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            onToggleAlerts(true)
                        } else {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else {
                        onToggleAlerts(wantEnabled)
                    }
                },
            )
        }
    }
}

@Composable
private fun RecentActivityCard(
    items: List<DashboardScreen.SyncHistoryItem>,
    onClear: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val extendedColors = TrmnlTheme.extendedColors

    TrmnlPaperCard {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Recent Activity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${items.size} recent on-device events",
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (expanded) "Hide" else "Show",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                items.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                    val (pillText, pillColors) =
                        when (item.outcome) {
                            SyncLogOutcome.SENT -> "Sent" to extendedColors.success
                            SyncLogOutcome.UNCHANGED -> "Up to date" to extendedColors.info
                            SyncLogOutcome.SKIPPED -> "Skipped" to extendedColors.warning
                            SyncLogOutcome.FAILED -> "Failed" to extendedColors.errorStatus
                        }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.sourceLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val subtitle =
                                if (item.detailLabel.isBlank()) {
                                    item.timestampLabel
                                } else {
                                    "${item.timestampLabel} · ${item.detailLabel}"
                                }
                            Text(
                                text = subtitle,
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TrmnlStatusPill(text = pillText, colors = pillColors)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onClear) {
                        Text("Clear History")
                    }
                }
            }
        }
    }
}

private fun formatIntervalChip(minutes: Long): String =
    when {
        minutes < 60L -> "${minutes}m"
        minutes % 60L == 0L -> "${minutes / 60L}h"
        else -> "${minutes}m"
    }

private fun formatCadenceLabel(minutes: Long): String =
    when (minutes) {
        30L -> "every 30 min"
        60L -> "hourly"
        else -> "every ${minutes / 60L} hours"
    }

@Composable
private fun SourceCard(
    source: DashboardScreen.SourceItem,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val (plateColor, iconRes) =
        when (source.id) {
            SyncSourceId.HEALTH_CONNECT -> extendedColors.sectionRose to UiR.drawable.ic_heart_outline
            SyncSourceId.SCREEN_TIME -> extendedColors.sectionLavender to UiR.drawable.ic_clock
        }
    val (statusText, statusColors) =
        when (val s = source.status) {
            SourceStatus.Ready -> "Ready" to extendedColors.success
            SourceStatus.PermissionRequired -> "Permission needed" to extendedColors.warning
            SourceStatus.BackgroundPermissionMissing -> "Foreground only" to extendedColors.warning
            is SourceStatus.Unavailable -> "Unavailable: ${s.reason}" to extendedColors.errorStatus
        }

    TrmnlPaperCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrmnlSectionIconPlate(
                containerColor = plateColor,
                iconRes = iconRes,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = source.displayName,
                    style = MaterialTheme.typography.titleMedium,
                )
                TrmnlStatusPill(
                    text = statusText,
                    colors = statusColors,
                )
            }
            Switch(
                checked = source.enabled,
                onCheckedChange = onToggleEnabled,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = source.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val footerText =
                    when {
                        source.lastError != null -> "Last error: ${source.lastError}"
                        source.lastSyncLabel != null -> "Last synced ${source.lastSyncLabel}"
                        else -> null
                    }
                if (footerText != null) {
                    Text(
                        text = footerText,
                        style = MaterialTheme.typography.labelSmall,
                        color =
                            if (source.lastError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            TrmnlChevronRight()
        }
    }
}

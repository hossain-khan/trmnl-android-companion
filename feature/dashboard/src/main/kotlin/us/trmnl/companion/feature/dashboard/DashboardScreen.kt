package us.trmnl.companion.feature.dashboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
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
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.ManualSyncResultKind
import us.trmnl.companion.core.model.PairingState
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.BatteryRestrictionChecker
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.core.sync.SyncSource
import us.trmnl.companion.core.ui.components.DisplaySyncFeedback
import us.trmnl.companion.core.ui.components.TrmnlChevronRight
import us.trmnl.companion.core.ui.components.TrmnlDisplayIllustration
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusBanner
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.feature.pairing.PairingScreen
import us.trmnl.companion.feature.privacy.PrivacyPolicyScreen
import us.trmnl.companion.core.ui.R as UiR

/**
 * Main Circuit screen displaying pairing status, manual sync controls, and all registered [SyncSource] toggles.
 * Detailed configuration and diagnostics live in [SyncSettingsScreen].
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
    data class State(
        val pairingState: PairingState,
        val unpairedReason: String?,
        val isSyncing: Boolean,
        val displaySyncFeedback: DisplaySyncFeedback,
        val syncMessage: String?,
        val syncIntervalMinutes: Long,
        val isBackgroundRestricted: Boolean,
        val sources: List<SourceItem>,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object OpenPairing : Event

        data object OpenSyncSettings : Event

        data object OpenPrivacy : Event

        data object TriggerSyncNow : Event

        data object DismissSyncMessage : Event

        data class AcknowledgeSyncFeedback(
            val eventId: Long,
        ) : Event

        data object RefreshStatuses : Event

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
        val lastManualSummary by syncPreferences.lastManualSyncSummary.collectAsState(initial = null)
        val lastManualResult by syncPreferences.lastManualSyncResult.collectAsState(initial = null)
        val isSyncing by syncScheduler.observeManualSyncRunning().collectAsState(initial = false)
        var refreshTrigger by remember { mutableIntStateOf(0) }
        var toggleFeedbackMessage by remember { mutableStateOf<String?>(null) }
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

        // Only surface manual feedback matching the active pairing so a late result after
        // disconnecting or re-pairing cannot trigger a stale animation.
        val matchingManualResult =
            remember(credentials, lastManualResult) {
                val activeDeviceId = credentials?.deviceId
                lastManualResult?.takeIf { activeDeviceId != null && it.deviceId == activeDeviceId }
            }

        val displaySyncFeedback =
            remember(isSyncing, matchingManualResult) {
                when {
                    isSyncing -> {
                        DisplaySyncFeedback.Syncing
                    }

                    matchingManualResult?.kind == ManualSyncResultKind.SENT -> {
                        DisplaySyncFeedback.Sent(matchingManualResult.eventId)
                    }

                    matchingManualResult?.kind == ManualSyncResultKind.UP_TO_DATE -> {
                        DisplaySyncFeedback
                            .UpToDate(matchingManualResult.eventId)
                    }

                    else -> {
                        DisplaySyncFeedback.Idle
                    }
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

        return DashboardScreen.State(
            pairingState = pairingState,
            unpairedReason = unpairedReason,
            isSyncing = isSyncing,
            displaySyncFeedback = displaySyncFeedback,
            syncMessage = toggleFeedbackMessage ?: matchingManualResult?.message ?: lastManualSummary,
            syncIntervalMinutes = syncIntervalMinutes,
            isBackgroundRestricted = isBackgroundRestricted,
            sources = sourceItems,
        ) { event ->
            when (event) {
                DashboardScreen.Event.OpenPairing -> {
                    navigator.goTo(PairingScreen())
                }

                DashboardScreen.Event.OpenSyncSettings -> {
                    navigator.goTo(SyncSettingsScreen)
                }

                DashboardScreen.Event.OpenPrivacy -> {
                    navigator.goTo(PrivacyPolicyScreen)
                }

                DashboardScreen.Event.TriggerSyncNow -> {
                    toggleFeedbackMessage = null
                    scope.launch {
                        syncPreferences.setLastManualSyncSummary(null)
                        syncPreferences.setLastManualSyncResult(null)
                    }
                    syncScheduler.triggerImmediateSync()
                }

                DashboardScreen.Event.DismissSyncMessage -> {
                    toggleFeedbackMessage = null
                    scope.launch {
                        syncPreferences.setLastManualSyncSummary(null)
                        val currentKind = lastManualResult?.kind
                        if (
                            currentKind != null &&
                            currentKind != ManualSyncResultKind.SENT &&
                            currentKind != ManualSyncResultKind.UP_TO_DATE
                        ) {
                            syncPreferences.setLastManualSyncResult(null)
                        }
                    }
                }

                is DashboardScreen.Event.AcknowledgeSyncFeedback -> {
                    if (lastManualResult?.eventId == event.eventId) {
                        scope.launch { syncPreferences.setLastManualSyncResult(null) }
                    }
                }

                DashboardScreen.Event.RefreshStatuses -> {
                    refreshTrigger++
                }

                is DashboardScreen.Event.ToggleSourceEnabled -> {
                    val sourceItem = sourceItems.firstOrNull { it.id == event.sourceId }
                    val needsPermission =
                        sourceItem != null &&
                            (
                                sourceItem.status == SourceStatus.PermissionRequired ||
                                    sourceItem.status is SourceStatus.Unavailable
                            )
                    if (event.enabled && needsPermission) {
                        navigator.goTo(sourceItem.settingsScreen)
                    } else {
                        scope.launch {
                            syncPreferences.setSourceEnabled(event.sourceId, event.enabled)
                        }
                        if (sourceItem != null) {
                            toggleFeedbackMessage =
                                if (event.enabled) {
                                    when {
                                        pairingState !is PairingState.Paired -> {
                                            "${sourceItem.displayName} sync enabled - pair a display to start syncing."
                                        }

                                        sourceItem.status == SourceStatus.BackgroundPermissionMissing -> {
                                            "${sourceItem.displayName} sync enabled - syncs when app is open."
                                        }

                                        else -> {
                                            "${sourceItem.displayName} sync enabled - will sync automatically."
                                        }
                                    }
                                } else {
                                    "${sourceItem.displayName} sync turned off."
                                }
                        }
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
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    var acknowledgedEventId by rememberSaveable { mutableLongStateOf(-1L) }
    var activeDisplayFeedback by remember { mutableStateOf<DisplaySyncFeedback>(DisplaySyncFeedback.Idle) }

    // Acknowledge fresh one-shot outcomes immediately so rotating or navigating away mid-animation
    // cannot replay the sweep or duplicate haptic feedback, while allowing the local animation
    // to finish cleanly on the current screen.
    LaunchedEffect(state.displaySyncFeedback) {
        when (val feedback = state.displaySyncFeedback) {
            DisplaySyncFeedback.Syncing -> {
                activeDisplayFeedback = DisplaySyncFeedback.Syncing
            }

            is DisplaySyncFeedback.Sent -> {
                if (feedback.eventId != acknowledgedEventId) {
                    acknowledgedEventId = feedback.eventId
                    activeDisplayFeedback = feedback
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    state.eventSink(DashboardScreen.Event.AcknowledgeSyncFeedback(feedback.eventId))
                }
            }

            is DisplaySyncFeedback.UpToDate -> {
                if (feedback.eventId != acknowledgedEventId) {
                    acknowledgedEventId = feedback.eventId
                    activeDisplayFeedback = feedback
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    state.eventSink(DashboardScreen.Event.AcknowledgeSyncFeedback(feedback.eventId))
                }
            }

            DisplaySyncFeedback.Idle -> {
                if (activeDisplayFeedback is DisplaySyncFeedback.Syncing) {
                    activeDisplayFeedback = DisplaySyncFeedback.Idle
                }
            }
        }
    }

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
                    IconButton(onClick = { state.eventSink(DashboardScreen.Event.OpenSyncSettings) }) {
                        Icon(
                            painter = painterResource(UiR.drawable.ic_settings),
                            contentDescription = "Sync Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                    displaySyncFeedback = activeDisplayFeedback,
                    syncIntervalMinutes = state.syncIntervalMinutes,
                    isBackgroundRestricted = state.isBackgroundRestricted,
                    onOpenPairing = { state.eventSink(DashboardScreen.Event.OpenPairing) },
                    onOpenSyncSettings = { state.eventSink(DashboardScreen.Event.OpenSyncSettings) },
                    onSyncNow = { state.eventSink(DashboardScreen.Event.TriggerSyncNow) },
                    onFeedbackSettled = { eventId ->
                        val current = activeDisplayFeedback
                        if (
                            (current is DisplaySyncFeedback.Sent && current.eventId == eventId) ||
                            (current is DisplaySyncFeedback.UpToDate && current.eventId == eventId)
                        ) {
                            activeDisplayFeedback = DisplaySyncFeedback.Idle
                        }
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
        }
    }
}

@Composable
private fun PairingStatusCard(
    pairingState: PairingState,
    isSyncing: Boolean,
    displaySyncFeedback: DisplaySyncFeedback,
    syncIntervalMinutes: Long,
    isBackgroundRestricted: Boolean,
    onOpenPairing: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onFeedbackSettled: (Long) -> Unit,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val isPaired = pairingState is PairingState.Paired
    val syncRotationState: State<Float>? =
        if (isSyncing) {
            val spinTransition = rememberInfiniteTransition(label = "syncButtonSpin")
            spinTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 950, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                label = "syncIconRotation",
            )
        } else {
            null
        }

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
            TrmnlDisplayIllustration(
                isConnected = isPaired,
                syncFeedback = displaySyncFeedback,
                onFeedbackSettled = onFeedbackSettled,
            )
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
                        Icon(
                            painter = painterResource(UiR.drawable.ic_sync),
                            contentDescription = null,
                            modifier =
                                Modifier
                                    .size(18.dp)
                                    .graphicsLayer {
                                        rotationZ = syncRotationState?.value ?: 0f
                                    },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isSyncing) "Syncing…" else "Sync Now")
                    }
                    OutlinedButton(
                        onClick = onOpenPairing,
                        shape = CircleShape,
                    ) {
                        Text("Manage")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSyncSettings)
                            .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val statusLine =
                        if (isBackgroundRestricted) {
                            "Syncs ${formatCadenceLabel(syncIntervalMinutes)} · Battery restricted"
                        } else {
                            "Syncs ${formatCadenceLabel(syncIntervalMinutes)}"
                        }
                    Text(
                        text = statusLine,
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                        color =
                            if (isBackgroundRestricted) {
                                extendedColors.warning.content
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                    TrmnlChevronRight()
                }
            }
        }
    }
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

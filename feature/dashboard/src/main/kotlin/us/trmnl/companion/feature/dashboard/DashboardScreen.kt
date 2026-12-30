package us.trmnl.companion.feature.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.ManualSyncResultKind
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.PairingState
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SourceSyncMetadata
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
import us.trmnl.companion.core.ui.components.TrmnlStatusBanner
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.StatusColorTriplet
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.core.ui.theme.TrmnlExtendedColors
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.feature.pairing.PairingConfirmation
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
        val status: SourceStatus?,
        val enabled: Boolean,
        val lastSyncLabel: String?,
        val lastError: String?,
        val settingsScreen: Screen,
    )

    enum class PrimaryAction(
        val label: String,
        val enabled: Boolean = true,
    ) {
        CHECKING("Checking…", enabled = false),
        PAIR_DISPLAY("Pair Display"),
        SYNCING("Syncing…", enabled = false),
        CHOOSE_DATA_SOURCES("Choose Data Sources"),
        FINISH_SETUP("Finish Setup"),
        RETRY_PENDING("Retry Scheduled", enabled = false),
        RETRY_SYNC("Retry Sync"),
        SEND_FIRST_SUMMARY("Send First Summary"),
        SYNC_NOW("Sync Now"),
    }

    @Immutable
    data class State(
        val pairingState: PairingState,
        val pairingConfirmation: PairingConfirmation.Receipt?,
        val unpairedReason: String?,
        val primaryAction: PrimaryAction,
        val displaySyncFeedback: DisplaySyncFeedback,
        val syncMessage: String?,
        val syncMessageEventId: Long?,
        val syncIntervalMinutes: Long,
        val isBackgroundRestricted: Boolean,
        val isMetadataResolved: Boolean = true,
        val sources: List<SourceItem>,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object OpenPairing : Event

        data object OpenSyncSettings : Event

        data object OpenPrivacy : Event

        data object RunPrimaryAction : Event

        data class DismissSyncMessage(
            val eventId: Long?,
        ) : Event

        data class AcknowledgeSyncFeedback(
            val eventId: Long,
        ) : Event

        data class AcknowledgePairing(
            val receipt: PairingConfirmation.Receipt,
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
    private val pairingConfirmation: PairingConfirmation,
) : Presenter<DashboardScreen.State> {
    @Composable
    override fun present(): DashboardScreen.State {
        val credentialSnapshot by remember(credentialStore) {
            credentialStore.credentials.map { credentials -> PairingSnapshot(credentials) }
        }.collectAsState(initial = null)
        val credentials = credentialSnapshot?.credentials
        val pendingPairing by pairingConfirmation.pending.collectAsState()
        val unpairedReason by syncPreferences.unpairedReason.collectAsState(initial = null)
        val metadataMap by remember(syncPreferences) {
            syncPreferences.observeAllMetadata()
        }.collectAsState(initial = null)
        val syncIntervalMinutes by syncPreferences.syncIntervalMinutes.collectAsState(
            initial = SyncScheduler.DEFAULT_INTERVAL_MINUTES,
        )
        val lastManualResult by syncPreferences.lastManualSyncResult.collectAsState(initial = null)
        val manualSyncRunning by remember(syncScheduler) {
            syncScheduler.observeManualSyncRunning()
        }.collectAsState(initial = null)
        val retryPending by remember(syncScheduler) {
            syncScheduler.observeDelayedRetryActive()
        }.collectAsState(initial = null)
        var isSubmittingSync by remember { mutableStateOf(false) }
        val isSyncing = manualSyncRunning == true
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

                    matchingManualResult?.animationAcknowledged == true -> {
                        DisplaySyncFeedback.Idle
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
                    val meta = metadataMap?.get(source.id)
                    DashboardScreen.SourceItem(
                        id = source.id,
                        displayName = source.displayName,
                        description = source.description,
                        status = statuses[source.id],
                        enabled = meta?.enabled ?: false,
                        lastSyncLabel = meta?.lastSyncEpochMs?.let(::formatSyncTime),
                        lastError = meta?.lastError,
                        settingsScreen = source.settingsScreen,
                    )
                }
            }

        val primaryAction =
            dashboardPrimaryAction(
                pairingResolved = credentialSnapshot != null,
                isPaired = pairingState is PairingState.Paired,
                manualSyncRunning = manualSyncRunning?.let { it || isSubmittingSync },
                retryPending = retryPending,
                metadata = metadataMap,
                sources = sourceItems,
            )

        return DashboardScreen.State(
            pairingState = pairingState,
            pairingConfirmation =
                pendingPairing?.takeIf {
                    it.deviceId == credentials?.deviceId && it.pairedAtEpochMs == credentials.pairedAtEpochMs
                },
            unpairedReason = unpairedReason,
            primaryAction = primaryAction,
            displaySyncFeedback = displaySyncFeedback,
            syncMessage = toggleFeedbackMessage ?: matchingManualResult?.message,
            syncMessageEventId = matchingManualResult?.eventId.takeIf { toggleFeedbackMessage == null },
            syncIntervalMinutes = syncIntervalMinutes,
            isBackgroundRestricted = isBackgroundRestricted,
            isMetadataResolved = metadataMap != null,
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

                DashboardScreen.Event.RunPrimaryAction -> {
                    when (primaryAction) {
                        DashboardScreen.PrimaryAction.PAIR_DISPLAY -> {
                            navigator.goTo(PairingScreen())
                        }

                        DashboardScreen.PrimaryAction.FINISH_SETUP -> {
                            val blockedSources = sourceItems.filter { it.enabled }
                            val source =
                                blockedSources.firstOrNull { it.status == SourceStatus.PermissionRequired }
                                    ?: blockedSources.firstOrNull()
                            source?.let { navigator.goTo(it.settingsScreen) }
                        }

                        DashboardScreen.PrimaryAction.RETRY_SYNC,
                        DashboardScreen.PrimaryAction.SEND_FIRST_SUMMARY,
                        DashboardScreen.PrimaryAction.SYNC_NOW,
                        -> {
                            if (!isSubmittingSync) {
                                isSubmittingSync = true
                                toggleFeedbackMessage = null
                                scope.launch {
                                    try {
                                        syncPreferences.setLastManualSyncResult(null)
                                        syncScheduler.triggerImmediateSync()
                                    } finally {
                                        isSubmittingSync = false
                                    }
                                }
                            }
                        }

                        else -> {
                            return@State
                        }
                    }
                }

                is DashboardScreen.Event.DismissSyncMessage -> {
                    if (event.eventId == null) {
                        toggleFeedbackMessage = null
                    } else {
                        scope.launch { syncPreferences.clearLastManualSyncResultIfMatching(event.eventId) }
                    }
                }

                is DashboardScreen.Event.AcknowledgeSyncFeedback -> {
                    scope.launch { syncPreferences.acknowledgeManualSyncAnimation(event.eventId) }
                }

                is DashboardScreen.Event.AcknowledgePairing -> {
                    pairingConfirmation.consume(event.receipt)
                }

                DashboardScreen.Event.RefreshStatuses -> {
                    refreshTrigger++
                }

                is DashboardScreen.Event.ToggleSourceEnabled -> {
                    val sourceItem = sourceItems.firstOrNull { it.id == event.sourceId }
                    if (sourceItem == null || (event.enabled && sourceItem.status == null)) return@State
                    val needsPermission =
                        sourceItem.status == SourceStatus.PermissionRequired ||
                            sourceItem.status is SourceStatus.Unavailable
                    if (event.enabled && needsPermission) {
                        navigator.goTo(sourceItem.settingsScreen)
                    } else {
                        scope.launch {
                            syncPreferences.setSourceEnabled(event.sourceId, event.enabled)
                        }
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

private data class PairingSnapshot(
    val credentials: PairingCredentials?,
)

internal fun dashboardPrimaryAction(
    pairingResolved: Boolean,
    isPaired: Boolean,
    manualSyncRunning: Boolean?,
    retryPending: Boolean?,
    metadata: Map<SyncSourceId, SourceSyncMetadata>?,
    sources: List<DashboardScreen.SourceItem>,
): DashboardScreen.PrimaryAction {
    val enabledSources = sources.filter { it.enabled }
    val eligibleSources =
        enabledSources.filter {
            it.status == SourceStatus.Ready || it.status == SourceStatus.BackgroundPermissionMissing
        }
    return when {
        !pairingResolved -> DashboardScreen.PrimaryAction.CHECKING
        !isPaired -> DashboardScreen.PrimaryAction.PAIR_DISPLAY
        manualSyncRunning == true -> DashboardScreen.PrimaryAction.SYNCING
        metadata == null || manualSyncRunning == null -> DashboardScreen.PrimaryAction.CHECKING
        enabledSources.isEmpty() -> DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES
        eligibleSources.isEmpty() && enabledSources.any { it.status == null } -> DashboardScreen.PrimaryAction.CHECKING
        eligibleSources.isEmpty() -> DashboardScreen.PrimaryAction.FINISH_SETUP
        retryPending == null -> DashboardScreen.PrimaryAction.CHECKING
        retryPending -> DashboardScreen.PrimaryAction.RETRY_PENDING
        eligibleSources.any { it.lastError != null } -> DashboardScreen.PrimaryAction.RETRY_SYNC
        metadata.values.none { it.lastSyncEpochMs != null } -> DashboardScreen.PrimaryAction.SEND_FIRST_SUMMARY
        else -> DashboardScreen.PrimaryAction.SYNC_NOW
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
    val listState = rememberLazyListState()
    val sourceHeadingFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var sourceSpotlightTrigger by remember { mutableIntStateOf(0) }
    var showSourceSpotlightHint by remember { mutableStateOf(false) }
    var acknowledgedEventId by rememberSaveable { mutableLongStateOf(-1L) }
    var activeDisplayFeedback by remember { mutableStateOf<DisplaySyncFeedback>(DisplaySyncFeedback.Idle) }

    LaunchedEffect(state.primaryAction) {
        if (state.primaryAction != DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES) {
            showSourceSpotlightHint = false
        }
    }

    LaunchedEffect(sourceSpotlightTrigger) {
        if (sourceSpotlightTrigger > 0) {
            delay(5_000L)
            showSourceSpotlightHint = false
        }
    }

    // Track confirmed false -> true enable transitions above LazyColumn so scroll re-entry,
    // initial hydration, denied toggles, and timestamp updates never replay the icon motion.
    val previousSourceEnabled = remember { mutableMapOf<SyncSourceId, Boolean>() }
    var enablePulseCounts by remember { mutableStateOf<Map<SyncSourceId, Int>>(emptyMap()) }
    LaunchedEffect(state.isMetadataResolved, state.sources) {
        if (!state.isMetadataResolved) return@LaunchedEffect
        var nextCounts = enablePulseCounts
        state.sources.forEach { source ->
            val previous = previousSourceEnabled[source.id]
            if (previous == false && source.enabled) {
                nextCounts = nextCounts + (source.id to ((nextCounts[source.id] ?: 0) + 1))
            }
            previousSourceEnabled[source.id] = source.enabled
        }
        if (nextCounts !== enablePulseCounts) {
            enablePulseCounts = nextCounts
        }
    }

    val pairedAt = (state.pairingState as? PairingState.Paired)?.pairedAtEpochMs
    var confirmedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    val pairingProgress = remember { Animatable(1f) }
    var pairingConfirmationDismissed by rememberSaveable { mutableStateOf(false) }
    val pairingConfirmationAlpha =
        animateFloatAsState(
            targetValue = if (pairingConfirmationDismissed) 0f else 1f,
            animationSpec = tween(durationMillis = 150),
            label = "pairingConfirmationAlpha",
        )

    LaunchedEffect(state.pairingConfirmation) {
        val receipt = state.pairingConfirmation ?: return@LaunchedEffect
        if (confirmedAt != receipt.pairedAtEpochMs) {
            pairingProgress.snapTo(0f)
            pairingConfirmationDismissed = state.displaySyncFeedback !is DisplaySyncFeedback.Idle
            confirmedAt = receipt.pairedAtEpochMs
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        state.eventSink(DashboardScreen.Event.AcknowledgePairing(receipt))
    }

    LaunchedEffect(confirmedAt) {
        if (confirmedAt != null && pairingProgress.value < 1f) {
            pairingProgress.animateTo(1f, tween(durationMillis = 900, easing = LinearEasing))
        }
    }

    // Acknowledge fresh one-shot outcomes immediately so rotating or navigating away mid-animation
    // cannot replay the sweep or duplicate haptic feedback, while allowing the local animation
    // to finish cleanly on the current screen.
    LaunchedEffect(state.displaySyncFeedback) {
        if (state.displaySyncFeedback !is DisplaySyncFeedback.Idle) {
            pairingConfirmationDismissed = true
        }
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

    LaunchedEffect(state.syncMessage, state.syncMessageEventId) {
        val message = state.syncMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        state.eventSink(DashboardScreen.Event.DismissSyncMessage(state.syncMessageEventId))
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
            state = listState,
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
                    newlyPaired = pairedAt != null && pairedAt == confirmedAt,
                    pairingConfirmationDismissed = pairingConfirmationDismissed,
                    pairingProgress = { pairingProgress.value },
                    pairingConfirmationAlpha = { pairingConfirmationAlpha.value },
                    primaryAction = state.primaryAction,
                    displaySyncFeedback = activeDisplayFeedback,
                    syncIntervalMinutes = state.syncIntervalMinutes,
                    isBackgroundRestricted = state.isBackgroundRestricted,
                    sources = state.sources,
                    onOpenPairing = { state.eventSink(DashboardScreen.Event.OpenPairing) },
                    onOpenSyncSettings = { state.eventSink(DashboardScreen.Event.OpenSyncSettings) },
                    onPrimaryAction = {
                        when (state.primaryAction) {
                            DashboardScreen.PrimaryAction.SEND_FIRST_SUMMARY,
                            DashboardScreen.PrimaryAction.SYNC_NOW,
                            DashboardScreen.PrimaryAction.RETRY_SYNC,
                            -> pairingConfirmationDismissed = true

                            else -> Unit
                        }
                        if (state.primaryAction == DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES) {
                            sourceSpotlightTrigger++
                            showSourceSpotlightHint = true
                            scope.launch {
                                val headerIndex = if (state.unpairedReason == null) 1 else 2
                                listState.animateScrollToItem(headerIndex)
                                try {
                                    sourceHeadingFocusRequester.requestFocus()
                                } catch (_: IllegalStateException) {
                                    // The lazy list can detach the heading before focus is requested.
                                }
                            }
                        } else {
                            state.eventSink(DashboardScreen.Event.RunPrimaryAction)
                        }
                    },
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
                Column(
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Data Sources",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier =
                            Modifier
                                .focusRequester(sourceHeadingFocusRequester)
                                .focusable()
                                .semantics { heading() },
                    )
                    AnimatedVisibility(
                        visible = showSourceSpotlightHint && state.primaryAction == DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES,
                        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(tween(180)),
                        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(tween(180)),
                        label = "sourceSpotlightHint",
                    ) {
                        Text(
                            text = "Tap Health Connect or Screen Time below to grant access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }

            itemsIndexed(items = state.sources, key = { _, it -> it.id.name }) { index, source ->
                SourceCard(
                    source = source,
                    enablePulseCount = enablePulseCounts[source.id] ?: 0,
                    spotlightTrigger = sourceSpotlightTrigger,
                    spotlightDelayMs = index * 90L,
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
    newlyPaired: Boolean,
    pairingConfirmationDismissed: Boolean,
    pairingProgress: () -> Float,
    pairingConfirmationAlpha: () -> Float,
    primaryAction: DashboardScreen.PrimaryAction,
    displaySyncFeedback: DisplaySyncFeedback,
    syncIntervalMinutes: Long,
    isBackgroundRestricted: Boolean,
    sources: List<DashboardScreen.SourceItem>,
    onOpenPairing: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    onPrimaryAction: () -> Unit,
    onFeedbackSettled: (Long) -> Unit,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val isPaired = pairingState is PairingState.Paired
    val isCheckingPairing = !isPaired && primaryAction == DashboardScreen.PrimaryAction.CHECKING
    val syncRotationState: State<Float>? =
        if (primaryAction == DashboardScreen.PrimaryAction.SYNCING) {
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
        PairingStatusHeader(
            pairingState = pairingState,
            isCheckingPairing = isCheckingPairing,
            newlyPaired = newlyPaired,
            pairingConfirmationDismissed = pairingConfirmationDismissed,
            pairingProgress = pairingProgress,
            pairingConfirmationAlpha = pairingConfirmationAlpha,
            displaySyncFeedback = displaySyncFeedback,
            onFeedbackSettled = onFeedbackSettled,
        )

        Spacer(modifier = Modifier.height(16.dp))

        when (pairingState) {
            is PairingState.Unpaired -> {
                if (!isCheckingPairing) {
                    Text(
                        text = "Scan a single-use QR code from your TRMNL plugin settings to start syncing opt-in summaries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                Button(
                    onClick = onPrimaryAction,
                    enabled = primaryAction.enabled,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (!isCheckingPairing) {
                        Icon(
                            painter = painterResource(UiR.drawable.ic_qr_code),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(primaryAction.label)
                }
            }

            is PairingState.Paired -> {
                val guidance =
                    when (primaryAction) {
                        DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES -> "Enable a data source to start syncing."
                        DashboardScreen.PrimaryAction.FINISH_SETUP -> "Check access for an enabled data source to continue."
                        DashboardScreen.PrimaryAction.RETRY_PENDING -> "Sync will retry automatically."
                        else -> null
                    }
                guidance?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onPrimaryAction,
                        enabled = primaryAction.enabled,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (guidance == null && primaryAction != DashboardScreen.PrimaryAction.CHECKING) {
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
                        }
                        Text(primaryAction.label)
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
                        when {
                            guidance != null || primaryAction == DashboardScreen.PrimaryAction.CHECKING -> "Sync settings"
                            isBackgroundRestricted -> "Syncs ${formatCadenceLabel(syncIntervalMinutes)} · Battery restricted"
                            else -> "Syncs ${formatCadenceLabel(syncIntervalMinutes)}"
                        }
                    val syncHealthDot =
                        resolveSyncHealthDot(
                            primaryAction = primaryAction,
                            isBackgroundRestricted = isBackgroundRestricted,
                            sources = sources,
                        )
                    val dotColor =
                        when (syncHealthDot) {
                            SyncHealthDot.NONE -> null
                            SyncHealthDot.HEALTHY -> extendedColors.success.rail
                            SyncHealthDot.WARNING -> extendedColors.warning.rail
                            SyncHealthDot.ERROR -> extendedColors.errorStatus.rail
                        }
                    val dotDescription =
                        when (syncHealthDot) {
                            SyncHealthDot.NONE -> null
                            SyncHealthDot.HEALTHY -> "Sync healthy"
                            SyncHealthDot.WARNING -> "Sync needs attention"
                            SyncHealthDot.ERROR -> "Sync error"
                        }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (dotColor != null) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                        .then(
                                            if (dotDescription != null) {
                                                Modifier.semantics { contentDescription = dotDescription }
                                            } else {
                                                Modifier
                                            },
                                        ),
                            )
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
                    }
                    TrmnlChevronRight()
                }
            }
        }
    }
}

@Composable
private fun PairingStatusHeader(
    pairingState: PairingState,
    isCheckingPairing: Boolean,
    newlyPaired: Boolean,
    pairingConfirmationDismissed: Boolean,
    pairingProgress: () -> Float,
    pairingConfirmationAlpha: () -> Float,
    displaySyncFeedback: DisplaySyncFeedback,
    onFeedbackSettled: (Long) -> Unit,
) {
    val isPaired = pairingState is PairingState.Paired
    val extendedColors = TrmnlTheme.extendedColors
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
                text =
                    when {
                        isPaired -> "Connected"
                        isCheckingPairing -> "Checking…"
                        else -> "Not Paired"
                    },
                colors = if (isPaired) extendedColors.success else extendedColors.info,
            )
            val displayTitle = if (isPaired || isCheckingPairing) "TRMNL Display" else "Pair your TRMNL display"
            if (newlyPaired) {
                PairingConfirmationTitle(
                    displayTitle = displayTitle,
                    dismissed = pairingConfirmationDismissed,
                    confirmationAlpha = pairingConfirmationAlpha,
                )
            } else {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text =
                    formatGatewayHost(
                        when (pairingState) {
                            is PairingState.Unpaired -> CompanionDefaults.DEFAULT_BASE_URL
                            is PairingState.Paired -> pairingState.baseUrl
                        },
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        TrmnlDisplayIllustration(
            isConnected = isPaired,
            syncFeedback = displaySyncFeedback,
            onFeedbackSettled = onFeedbackSettled,
            pairingProgress = pairingProgress.takeIf { newlyPaired },
            pairingArtworkAlpha = pairingConfirmationAlpha,
        )
    }
}

private val SCHEME_PREFIX_REGEX = Regex("^https?://", RegexOption.IGNORE_CASE)

internal fun formatGatewayHost(rawUrl: String): String =
    rawUrl
        .trim()
        .replaceFirst(SCHEME_PREFIX_REGEX, "")
        .trimEnd('/')

internal enum class SyncHealthDot {
    NONE,
    HEALTHY,
    WARNING,
    ERROR,
}

internal fun resolveSyncHealthDot(
    primaryAction: DashboardScreen.PrimaryAction,
    isBackgroundRestricted: Boolean,
    sources: List<DashboardScreen.SourceItem>,
): SyncHealthDot {
    if (
        primaryAction == DashboardScreen.PrimaryAction.CHECKING ||
        primaryAction == DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES
    ) {
        return SyncHealthDot.NONE
    }
    val enabledSources = sources.filter { it.enabled }
    val hasError =
        primaryAction == DashboardScreen.PrimaryAction.RETRY_PENDING ||
            primaryAction == DashboardScreen.PrimaryAction.RETRY_SYNC ||
            enabledSources.any { it.lastError != null }
    if (hasError) {
        return SyncHealthDot.ERROR
    }
    val hasWarning =
        isBackgroundRestricted ||
            primaryAction == DashboardScreen.PrimaryAction.FINISH_SETUP ||
            enabledSources.any {
                it.status == SourceStatus.PermissionRequired ||
                    it.status == SourceStatus.BackgroundPermissionMissing ||
                    it.status is SourceStatus.Unavailable
            }
    if (hasWarning) {
        return SyncHealthDot.WARNING
    }
    val hasSyncedReady = enabledSources.any { it.status == SourceStatus.Ready && it.lastSyncLabel != null }
    return if (hasSyncedReady) SyncHealthDot.HEALTHY else SyncHealthDot.NONE
}

@Composable
private fun PairingConfirmationTitle(
    displayTitle: String,
    dismissed: Boolean,
    confirmationAlpha: () -> Float,
) {
    val confirmationTitle = "You're connected!"
    val titleStyle = MaterialTheme.typography.titleLarge
    val titleColor = MaterialTheme.colorScheme.onBackground

    // Both titles reserve space throughout the crossfade, even if either wraps.
    Box(
        modifier =
            Modifier.clearAndSetSemantics {
                text = AnnotatedString(if (dismissed) displayTitle else confirmationTitle)
                if (!dismissed) liveRegion = LiveRegionMode.Polite
            },
    ) {
        Text(
            text = displayTitle,
            style = titleStyle,
            color = titleColor,
            modifier = Modifier.graphicsLayer { alpha = 1f - confirmationAlpha() },
        )
        Text(
            text = confirmationTitle,
            style = titleStyle,
            color = titleColor,
            modifier = Modifier.graphicsLayer { alpha = confirmationAlpha() },
        )
    }
}

@Composable
private fun SourceCard(
    source: DashboardScreen.SourceItem,
    enablePulseCount: Int,
    spotlightTrigger: Int,
    spotlightDelayMs: Long,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val haptic = LocalHapticFeedback.current
    val spotlightColor = MaterialTheme.colorScheme.primary
    val cardShape = MaterialTheme.shapes.medium
    val spotlightAlpha = remember { Animatable(0f) }
    val spotlightScale = remember { Animatable(1f) }
    val plateColor =
        when (source.id) {
            SyncSourceId.HEALTH_CONNECT -> extendedColors.sectionRose
            SyncSourceId.SCREEN_TIME -> extendedColors.sectionLavender
        }

    LaunchedEffect(spotlightTrigger) {
        if (spotlightTrigger <= 0) return@LaunchedEffect
        delay(spotlightDelayMs)
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        val scaleJob =
            launch {
                spotlightScale.animateTo(1.018f, tween(durationMillis = 140, easing = FastOutSlowInEasing))
                spotlightScale.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                )
            }
        spotlightAlpha.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
        delay(420L)
        spotlightAlpha.animateTo(0f, tween(durationMillis = 500, easing = FastOutSlowInEasing))
        scaleJob.join()
    }

    TrmnlPaperCard(
        modifier =
            Modifier
                .graphicsLayer {
                    scaleX = spotlightScale.value
                    scaleY = spotlightScale.value
                }.drawWithContent {
                    drawContent()
                    val alpha = spotlightAlpha.value
                    if (alpha > 0.01f) {
                        drawOutline(
                            outline = cardShape.createOutline(size, layoutDirection, this),
                            color = spotlightColor.copy(alpha = alpha),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }.semantics {
                    onClick(label = "Open ${source.displayName} settings", action = null)
                },
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceIconPlate(
                sourceId = source.id,
                containerColor = plateColor,
                enablePulseCount = enablePulseCount,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = source.displayName,
                    style = MaterialTheme.typography.titleMedium,
                )
                AnimatedSourceStatusPill(
                    status = source.status,
                    extendedColors = extendedColors,
                )
            }
            Switch(
                checked = source.enabled,
                enabled = source.status != null || source.enabled,
                onCheckedChange = onToggleEnabled,
                modifier =
                    Modifier.semantics {
                        contentDescription = "${source.displayName} sync"
                    },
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

                var lastNonNullError by remember { mutableStateOf(source.lastError) }
                if (source.lastError != null) {
                    lastNonNullError = source.lastError
                }
                AnimatedVisibility(
                    visible = source.lastError != null,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(tween(180)),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(tween(150)),
                    label = "sourceErrorVisibility",
                ) {
                    val errorText = source.lastError ?: lastNonNullError
                    if (errorText != null) {
                        Text(
                            text = "Last error: $errorText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                AnimatedContent(
                    targetState = source.lastSyncLabel,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "sourceLastSync",
                ) { label ->
                    if (label != null) {
                        Text(
                            text = "Last synced $label",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            TrmnlChevronRight()
        }
    }
}

private fun sourceStatusVisual(
    status: SourceStatus?,
    extendedColors: TrmnlExtendedColors,
): Pair<String, StatusColorTriplet> =
    when (status) {
        null -> "Checking…" to extendedColors.info
        SourceStatus.Ready -> "Ready" to extendedColors.success
        SourceStatus.PermissionRequired -> "Permission needed" to extendedColors.warning
        SourceStatus.BackgroundPermissionMissing -> "Foreground only" to extendedColors.warning
        is SourceStatus.Unavailable -> "Unavailable: ${status.reason}" to extendedColors.errorStatus
    }

@Composable
private fun AnimatedSourceStatusPill(
    status: SourceStatus?,
    extendedColors: TrmnlExtendedColors,
) {
    val transition = updateTransition(targetState = status, label = "sourceStatusPill")
    val containerColor by transition.animateColor(
        transitionSpec = {
            if (initialState == null) snap() else tween(durationMillis = 220)
        },
        label = "sourceStatusPillContainer",
    ) { targetStatus ->
        sourceStatusVisual(targetStatus, extendedColors).second.container
    }
    val contentColor by transition.animateColor(
        transitionSpec = {
            if (initialState == null) snap() else tween(durationMillis = 220)
        },
        label = "sourceStatusPillContent",
    ) { targetStatus ->
        sourceStatusVisual(targetStatus, extendedColors).second.content
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        transition.AnimatedContent(
            transitionSpec = {
                if (initialState == null) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(180)) togetherWith fadeOut(tween(140)))
                        .using(SizeTransform(clip = false))
                }
            },
        ) { targetStatus ->
            val (label, _) = sourceStatusVisual(targetStatus, extendedColors)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Source icon badge with a subtle one-shot motion on confirmed enable:
 * - Health Connect: heart outline fills and settles once.
 * - Screen Time: clock minute hand ticks forward once and settles.
 */
@Composable
private fun SourceIconPlate(
    sourceId: SyncSourceId,
    containerColor: Color,
    enablePulseCount: Int,
) {
    val inkColor = TrmnlTheme.extendedColors.sectionIconInk
    var lastHandledPulse by remember { mutableIntStateOf(enablePulseCount) }
    val heartFillAlpha = remember { Animatable(0f) }
    val heartScale = remember { Animatable(1f) }
    val clockTickDegrees = remember { Animatable(0f) }

    LaunchedEffect(enablePulseCount) {
        if (enablePulseCount > lastHandledPulse) {
            lastHandledPulse = enablePulseCount
            when (sourceId) {
                SyncSourceId.HEALTH_CONNECT -> {
                    heartFillAlpha.snapTo(0f)
                    heartScale.snapTo(1f)
                    launch {
                        heartScale.animateTo(1.14f, tween(160, easing = FastOutSlowInEasing))
                        heartScale.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                    }
                    heartFillAlpha.animateTo(0.85f, tween(160, easing = FastOutSlowInEasing))
                    delay(80L)
                    heartFillAlpha.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                }

                SyncSourceId.SCREEN_TIME -> {
                    clockTickDegrees.snapTo(0f)
                    clockTickDegrees.animateTo(30f, tween(150, easing = FastOutSlowInEasing))
                    delay(70L)
                    clockTickDegrees.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
                }
            }
        }
    }

    Box(
        modifier =
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        when (sourceId) {
            SyncSourceId.HEALTH_CONNECT -> {
                Box(
                    modifier =
                        Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                val s = heartScale.value
                                scaleX = s
                                scaleY = s
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(UiR.drawable.ic_heart_filled),
                        contentDescription = null,
                        tint = inkColor,
                        modifier =
                            Modifier
                                .size(20.dp)
                                .graphicsLayer { alpha = heartFillAlpha.value },
                    )
                    Icon(
                        painter = painterResource(UiR.drawable.ic_heart_outline),
                        contentDescription = null,
                        tint = inkColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            SyncSourceId.SCREEN_TIME -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val strokePx = 1.7.dp.toPx()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = (size.minDimension - strokePx) / 2f
                    drawCircle(
                        color = inkColor,
                        radius = radius,
                        center = center,
                        style = Stroke(width = strokePx),
                    )
                    // Static short hand (~4 o'clock) matching ic_clock
                    drawLine(
                        color = inkColor,
                        start = center,
                        end = Offset(center.x + radius * 0.48f, center.y + radius * 0.28f),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                    // Animated minute hand ticks clockwise once on confirmed enable
                    rotate(degrees = clockTickDegrees.value, pivot = center) {
                        drawLine(
                            color = inkColor,
                            start = center,
                            end = Offset(center.x, center.y - radius * 0.56f),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

@TrmnlScreenPreviews
@Composable
private fun DashboardSyncedPreview() {
    TRMNLCompanionAppTheme {
        DashboardContent(
            state =
                DashboardScreen.State(
                    pairingState =
                        PairingState.Paired(
                            deviceId = "c43e9fdb-a8c3-4024-acf6-550dac46e9b6",
                            baseUrl = "https://companion.trmnl.us/",
                            pairedAtEpochMs = 1_735_220_000_000L,
                        ),
                    pairingConfirmation = null,
                    unpairedReason = null,
                    primaryAction = DashboardScreen.PrimaryAction.SYNC_NOW,
                    displaySyncFeedback = DisplaySyncFeedback.Idle,
                    syncMessage = null,
                    syncMessageEventId = null,
                    syncIntervalMinutes = 180L,
                    isBackgroundRestricted = false,
                    isMetadataResolved = true,
                    sources =
                        listOf(
                            DashboardScreen.SourceItem(
                                id = SyncSourceId.HEALTH_CONNECT,
                                displayName = "Health Connect",
                                description = "Steps, sleep stages, heart rate, active energy, workouts & HRV.",
                                status = SourceStatus.Ready,
                                enabled = true,
                                lastSyncLabel = "Dec 26, 14:31",
                                lastError = null,
                                settingsScreen = DashboardScreen,
                            ),
                            DashboardScreen.SourceItem(
                                id = SyncSourceId.SCREEN_TIME,
                                displayName = "Screen Time",
                                description = "Daily total, unlock count, category breakdown & 7-day trend.",
                                status = SourceStatus.Ready,
                                enabled = true,
                                lastSyncLabel = "Dec 26, 14:31",
                                lastError = null,
                                settingsScreen = DashboardScreen,
                            ),
                        ),
                    eventSink = {},
                ),
        )
    }
}

@TrmnlScreenPreviews
@Composable
private fun DashboardUnpairedPreview() {
    TRMNLCompanionAppTheme {
        DashboardContent(
            state =
                DashboardScreen.State(
                    pairingState = PairingState.Unpaired(),
                    pairingConfirmation = null,
                    unpairedReason = null,
                    primaryAction = DashboardScreen.PrimaryAction.PAIR_DISPLAY,
                    displaySyncFeedback = DisplaySyncFeedback.Idle,
                    syncMessage = null,
                    syncMessageEventId = null,
                    syncIntervalMinutes = 60L,
                    isBackgroundRestricted = false,
                    isMetadataResolved = true,
                    sources =
                        listOf(
                            DashboardScreen.SourceItem(
                                id = SyncSourceId.HEALTH_CONNECT,
                                displayName = "Health Connect",
                                description = "Steps, sleep stages, heart rate, active energy, workouts & HRV.",
                                status = SourceStatus.PermissionRequired,
                                enabled = false,
                                lastSyncLabel = null,
                                lastError = null,
                                settingsScreen = DashboardScreen,
                            ),
                            DashboardScreen.SourceItem(
                                id = SyncSourceId.SCREEN_TIME,
                                displayName = "Screen Time",
                                description = "Daily total, unlock count, category breakdown & 7-day trend.",
                                status = SourceStatus.PermissionRequired,
                                enabled = false,
                                lastSyncLabel = null,
                                lastError = null,
                                settingsScreen = DashboardScreen,
                            ),
                        ),
                    eventSink = {},
                ),
        )
    }
}

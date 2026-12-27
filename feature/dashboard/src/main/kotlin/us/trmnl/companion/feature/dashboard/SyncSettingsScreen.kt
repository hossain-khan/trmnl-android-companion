package us.trmnl.companion.feature.dashboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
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
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.BatteryRestrictionChecker
import us.trmnl.companion.core.sync.StaleSyncNotifier
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.core.ui.components.TrmnlBackIconButton
import us.trmnl.companion.core.ui.components.TrmnlChevronRight
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlStatusBanner
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.preview.TrmnlComponentPreviews
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.feature.pairing.SyncSettingsRouteProvider
import us.trmnl.companion.feature.privacy.AboutAppScreen
import us.trmnl.companion.core.ui.R as UiR

/**
 * Dedicated Circuit screen for background sync cadence, battery restriction status,
 * opt-in stale-sync alerts, and on-device recent sync activity.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object SyncSettingsScreen : Screen {
    const val INLINE_RECENT_HISTORY_LIMIT = 10

    @Immutable
    data class State(
        val syncIntervalMinutes: Long,
        val isBackgroundRestricted: Boolean,
        val staleSyncAlertsEnabled: Boolean,
        val recentHistory: List<SyncHistoryItem>,
        val totalHistoryCount: Int,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object NavigateBack : Event

        data object RefreshBackgroundStatus : Event

        data object ClearHistory : Event

        data object OpenAppIntro : Event

        data object OpenAboutApp : Event

        data object OpenSyncHistory : Event

        data class SelectSyncInterval(
            val minutes: Long,
        ) : Event

        data class ToggleStaleSyncAlerts(
            val enabled: Boolean,
        ) : Event
    }
}

@AssistedInject
class SyncSettingsPresenter(
    @Assisted private val navigator: Navigator,
    private val credentialStore: CredentialStore,
    private val syncPreferences: SyncPreferencesRepository,
    private val syncScheduler: SyncScheduler,
    private val batteryRestrictionChecker: BatteryRestrictionChecker,
    private val staleSyncNotifier: StaleSyncNotifier,
) : Presenter<SyncSettingsScreen.State> {
    @Composable
    override fun present(): SyncSettingsScreen.State {
        val credentials by credentialStore.credentials.collectAsState(initial = null)
        val syncIntervalMinutes by syncPreferences.syncIntervalMinutes.collectAsState(
            initial = SyncScheduler.DEFAULT_INTERVAL_MINUTES,
        )
        val staleSyncAlertsEnabled by syncPreferences.staleSyncAlertsEnabled.collectAsState(initial = false)
        val rawHistory by syncPreferences.syncHistory.collectAsState(initial = emptyList())
        var refreshTrigger by remember { mutableIntStateOf(0) }
        var isBackgroundRestricted by remember {
            mutableStateOf(batteryRestrictionChecker.isBackgroundRestricted())
        }
        var intervalUpdateJob by remember { mutableStateOf<Job?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(refreshTrigger) {
            isBackgroundRestricted = batteryRestrictionChecker.isBackgroundRestricted()
        }

        val historyItems =
            remember(rawHistory) {
                rawHistory
                    .take(SyncSettingsScreen.INLINE_RECENT_HISTORY_LIMIT)
                    .toSyncHistoryItems()
            }

        return SyncSettingsScreen.State(
            syncIntervalMinutes = syncIntervalMinutes,
            isBackgroundRestricted = isBackgroundRestricted,
            staleSyncAlertsEnabled = staleSyncAlertsEnabled,
            recentHistory = historyItems,
            totalHistoryCount = rawHistory.size,
        ) { event ->
            when (event) {
                SyncSettingsScreen.Event.NavigateBack -> {
                    navigator.pop()
                }

                SyncSettingsScreen.Event.RefreshBackgroundStatus -> {
                    refreshTrigger++
                }

                SyncSettingsScreen.Event.ClearHistory -> {
                    scope.launch { syncPreferences.clearSyncHistory() }
                }

                SyncSettingsScreen.Event.OpenAppIntro -> {
                    navigator.goTo(OnboardingScreen(isReplay = true))
                }

                SyncSettingsScreen.Event.OpenAboutApp -> {
                    navigator.goTo(AboutAppScreen)
                }

                SyncSettingsScreen.Event.OpenSyncHistory -> {
                    navigator.goTo(SyncHistoryScreen)
                }

                is SyncSettingsScreen.Event.SelectSyncInterval -> {
                    if (event.minutes == syncIntervalMinutes && intervalUpdateJob?.isActive != true) {
                        return@State
                    }
                    intervalUpdateJob?.cancel()
                    intervalUpdateJob =
                        scope.launch {
                            syncPreferences.setSyncIntervalMinutes(event.minutes)
                            if (credentials != null) {
                                syncScheduler.schedulePeriodicSync(intervalMinutes = event.minutes, replace = true)
                            }
                        }
                }

                is SyncSettingsScreen.Event.ToggleStaleSyncAlerts -> {
                    scope.launch {
                        syncPreferences.setStaleSyncAlertsEnabled(event.enabled)
                        if (!event.enabled) {
                            staleSyncNotifier.clearNotification()
                        }
                    }
                }
            }
        }
    }

    @CircuitInject(SyncSettingsScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): SyncSettingsPresenter
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(SyncSettingsScreen::class, AppScope::class)
@Composable
fun SyncSettingsContent(
    state: SyncSettingsScreen.State,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val calendar = rememberHistoryCalendar(context)
    val lifecycleOwner = LocalLifecycleOwner.current
    val extendedColors = TrmnlTheme.extendedColors
    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) {
                state.eventSink(SyncSettingsScreen.Event.ToggleStaleSyncAlerts(true))
            }
        }

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    state.eventSink(SyncSettingsScreen.Event.RefreshBackgroundStatus)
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
                title = { Text("Sync Settings") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TrmnlBackIconButton(
                        onClick = { state.eventSink(SyncSettingsScreen.Event.NavigateBack) },
                    )
                },
                actions = {
                    IconButton(
                        onClick = { state.eventSink(SyncSettingsScreen.Event.OpenAboutApp) },
                    ) {
                        Icon(
                            painter = painterResource(UiR.drawable.ic_info),
                            contentDescription = "About TRMNL Companion",
                        )
                    }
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CadenceClockIcon(syncIntervalMinutes = state.syncIntervalMinutes)
                    Text(
                        text = "Sync Frequency",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                AnimatedContent(
                    targetState = state.syncIntervalMinutes,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "syncCadenceDescription",
                ) { targetMinutes ->
                    Text(
                        text = "Syncs about ${formatCadenceLabel(targetMinutes)} in the background.",
                        style =
                            MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SyncPreferencesRepository.SUPPORTED_INTERVALS_MINUTES.forEach { minutes ->
                        val selected = state.syncIntervalMinutes == minutes
                        val chipContainerColor by animateColorAsState(
                            targetValue =
                                if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                            label = "intervalChipContainer_$minutes",
                        )
                        val chipLabelColor by animateColorAsState(
                            targetValue =
                                if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                            label = "intervalChipLabel_$minutes",
                        )
                        FilterChip(
                            selected = selected,
                            onClick = {
                                state.eventSink(SyncSettingsScreen.Event.SelectSyncInterval(minutes))
                            },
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
                                    containerColor = chipContainerColor,
                                    labelColor = chipLabelColor,
                                    selectedContainerColor = chipContainerColor,
                                    selectedLabelColor = chipLabelColor,
                                ),
                        )
                    }
                }
            }

            TrmnlPaperCard {
                AnimatedContent(
                    targetState = state.isBackgroundRestricted,
                    transitionSpec = {
                        (fadeIn(tween(200)) togetherWith fadeOut(tween(150)))
                            .using(SizeTransform(clip = false))
                    },
                    label = "backgroundAccessState",
                ) { restricted ->
                    if (restricted) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            TrmnlStatusBanner(
                                title = "Background sync restricted",
                                message =
                                    "Battery usage is set to Restricted, which can pause automatic updates. " +
                                        "Allow background usage for reliable syncing.",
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
                    } else {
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
                                    text = "Background Access",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Android can run scheduled syncs normally.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TrmnlStatusPill(
                                text = "Allowed",
                                colors = extendedColors.success,
                            )
                        }
                    }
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
                            text = "Stale Sync Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "One quiet notification if a source fails 3 times or stalls over 24h.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.staleSyncAlertsEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted =
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    state.eventSink(SyncSettingsScreen.Event.ToggleStaleSyncAlerts(true))
                                } else {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                state.eventSink(SyncSettingsScreen.Event.ToggleStaleSyncAlerts(wantEnabled))
                            }
                        },
                    )
                }
                AnimatedVisibility(
                    visible = state.staleSyncAlertsEnabled,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(tween(180)),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(tween(140)),
                    label = "staleSyncAlertGuidance",
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Alerts stay quiet and trigger at most once per day - never on every sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            TrmnlPaperCard(
                onClick = { state.eventSink(SyncSettingsScreen.Event.OpenAppIntro) },
            ) {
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
                            text = "View App Intro",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Replay the quick overview of TRMNL Companion & privacy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TrmnlChevronRight()
                }
            }

            TrmnlPaperCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            text =
                                when {
                                    state.totalHistoryCount == 0 -> {
                                        "Stored on-device only (last ${SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES} events)"
                                    }

                                    state.totalHistoryCount > state.recentHistory.size -> {
                                        "Showing latest ${state.recentHistory.size} of ${state.totalHistoryCount} events"
                                    }

                                    else -> {
                                        "${state.totalHistoryCount} recent on-device events"
                                    }
                                },
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.totalHistoryCount > 0) {
                        TextButton(
                            onClick = { state.eventSink(SyncSettingsScreen.Event.ClearHistory) },
                        ) {
                            Text("Clear")
                        }
                    }
                }

                AnimatedContent(
                    targetState = state.recentHistory,
                    contentKey = { items -> items.isEmpty() },
                    transitionSpec = {
                        (fadeIn(tween(200)) togetherWith fadeOut(tween(150)))
                            .using(SizeTransform(clip = false))
                    },
                    label = "recentActivityContent",
                ) { items ->
                    if (items.isEmpty()) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No sync events recorded yet. Run Sync Now from the home screen to test.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            items.forEachIndexed { index, item ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                                SyncHistoryRow(
                                    item = item,
                                    timestampLabel = formatSyncTime(item.timestampEpochMs, calendar.is24Hour, calendar.zone),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = { state.eventSink(SyncSettingsScreen.Event.OpenSyncHistory) },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text =
                            if (state.totalHistoryCount > state.recentHistory.size) {
                                "View All Activity (${state.totalHistoryCount})"
                            } else {
                                "View All Activity & Filters"
                            },
                    )
                }
            }
        }
    }
}

/**
 * Compact 12-hour cadence dial whose hand and shaded arc smoothly rotate to reflect the selected
 * sync interval (`30m = 15°`, `1h = 30°`, `3h = 90°`, `6h = 180°`, `12h = 360°`).
 */
@Composable
private fun CadenceClockIcon(syncIntervalMinutes: Long) {
    val ringColor = MaterialTheme.colorScheme.onSurfaceVariant
    val accentColor = MaterialTheme.colorScheme.primary
    val targetSweepDegrees = (syncIntervalMinutes.coerceIn(30L, 720L) * 0.5f)
    val sweepDegrees by animateFloatAsState(
        targetValue = targetSweepDegrees,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "cadenceDialSweep",
    )

    Canvas(modifier = Modifier.size(20.dp)) {
        val strokePx = 1.6.dp.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (size.minDimension - strokePx) / 2f
        val innerRadius = (radius - strokePx).coerceAtLeast(1f)

        // Proportional shaded wedge from 12 o'clock representing the selected duration on a 12h dial
        drawArc(
            color = accentColor.copy(alpha = 0.24f),
            startAngle = -90f,
            sweepAngle = sweepDegrees,
            useCenter = true,
            topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
            size = Size(innerRadius * 2f, innerRadius * 2f),
        )

        // Outer dial ring
        drawCircle(
            color = ringColor,
            radius = radius,
            center = center,
            style = Stroke(width = strokePx),
        )

        // Subtle 12 o'clock reference hand
        drawLine(
            color = ringColor.copy(alpha = 0.45f),
            start = center,
            end = Offset(center.x, center.y - radius * 0.54f),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Active hand pointing to the selected duration on the 12-hour dial
        rotate(degrees = sweepDegrees, pivot = center) {
            drawLine(
                color = accentColor,
                start = center,
                end = Offset(center.x, center.y - radius * 0.62f),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }
}

@ContributesBinding(AppScope::class)
internal class DashboardSyncSettingsRouteProvider : SyncSettingsRouteProvider {
    override fun create(): Screen = SyncSettingsScreen
}

internal fun formatIntervalChip(minutes: Long): String =
    when {
        minutes < 60L -> "${minutes}m"
        minutes % 60L == 0L -> "${minutes / 60L}h"
        else -> "${minutes}m"
    }

internal fun formatCadenceLabel(minutes: Long): String =
    when (minutes) {
        30L -> "every 30 min"
        60L -> "hourly"
        else -> "every ${minutes / 60L} hours"
    }

@TrmnlScreenPreviews
@Composable
private fun SyncSettingsPreview() {
    TRMNLCompanionAppTheme {
        SyncSettingsContent(
            state =
                SyncSettingsScreen.State(
                    syncIntervalMinutes = 180L,
                    isBackgroundRestricted = false,
                    staleSyncAlertsEnabled = true,
                    recentHistory =
                        listOf(
                            SyncHistoryItem(
                                key = 1L,
                                timestampEpochMs = 1_735_230_000_000L,
                                sourceId = SyncSourceId.SCREEN_TIME,
                                outcome = SyncLogOutcome.SENT,
                                byteSize = 455,
                                isManual = false,
                                explanation = null,
                            ),
                            SyncHistoryItem(
                                key = 2L,
                                timestampEpochMs = 1_735_229_400_000L,
                                sourceId = SyncSourceId.HEALTH_CONNECT,
                                outcome = SyncLogOutcome.UNCHANGED,
                                byteSize = 210,
                                isManual = true,
                                explanation = null,
                            ),
                        ),
                    totalHistoryCount = 18,
                    eventSink = {},
                ),
        )
    }
}

@TrmnlComponentPreviews
@Composable
private fun CadenceClockDialsPreview() {
    TRMNLCompanionAppTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(30L, 60L, 180L, 360L, 720L).forEach { minutes ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CadenceClockIcon(syncIntervalMinutes = minutes)
                    Text(
                        text = formatIntervalChip(minutes),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

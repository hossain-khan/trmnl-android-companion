package us.trmnl.companion.feature.dashboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.SyncLogEntry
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
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.feature.privacy.AboutAppScreen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import us.trmnl.companion.core.ui.R as UiR

/**
 * Dedicated Circuit screen for background sync cadence, battery restriction status,
 * opt-in stale-sync alerts, and on-device recent sync activity.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object SyncSettingsScreen : Screen {
    @Immutable
    data class SyncHistoryItem(
        val timestampLabel: String,
        val sourceLabel: String,
        val outcome: SyncLogOutcome,
        val detailLabel: String,
    )

    @Immutable
    data class State(
        val syncIntervalMinutes: Long,
        val isBackgroundRestricted: Boolean,
        val staleSyncAlertsEnabled: Boolean,
        val recentHistory: List<SyncHistoryItem>,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object NavigateBack : Event

        data object RefreshBackgroundStatus : Event

        data object ClearHistory : Event

        data object OpenAppIntro : Event

        data object OpenAboutApp : Event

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
        val scope = rememberCoroutineScope()

        LaunchedEffect(refreshTrigger) {
            isBackgroundRestricted = batteryRestrictionChecker.isBackgroundRestricted()
        }

        val historyItems = remember(rawHistory) { rawHistory.map { it.toHistoryItem() } }

        return SyncSettingsScreen.State(
            syncIntervalMinutes = syncIntervalMinutes,
            isBackgroundRestricted = isBackgroundRestricted,
            staleSyncAlertsEnabled = staleSyncAlertsEnabled,
            recentHistory = historyItems,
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

                is SyncSettingsScreen.Event.SelectSyncInterval -> {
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
                Text(
                    text = "Sync Frequency",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Syncs ${formatCadenceLabel(state.syncIntervalMinutes)} in the background.",
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                        )
                    }
                }
            }

            TrmnlPaperCard {
                if (state.isBackgroundRestricted) {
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
                                if (state.recentHistory.isEmpty()) {
                                    "Stored on-device only (last 20 events)"
                                } else {
                                    "${state.recentHistory.size} recent on-device events"
                                },
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.recentHistory.isNotEmpty()) {
                        TextButton(
                            onClick = { state.eventSink(SyncSettingsScreen.Event.ClearHistory) },
                        ) {
                            Text("Clear")
                        }
                    }
                }

                if (state.recentHistory.isEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "No sync events recorded yet. Run Sync Now from the home screen to test.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    state.recentHistory.forEachIndexed { index, item ->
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
                }
            }
        }
    }
}

private val syncTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm")

internal fun formatSyncTime(epochMs: Long): String =
    Instant
        .ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(syncTimeFormatter)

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

private fun SyncLogEntry.toHistoryItem(): SyncSettingsScreen.SyncHistoryItem {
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
    return SyncSettingsScreen.SyncHistoryItem(
        timestampLabel = formatSyncTime(timestampEpochMs),
        sourceLabel = sourceLabel,
        outcome = outcome,
        detailLabel = detailParts.joinToString(" · "),
    )
}

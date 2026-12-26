package us.trmnl.companion.feature.dashboard

import android.text.format.DateFormat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.ui.components.TrmnlBackIconButton
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Dedicated Circuit screen displaying the full on-device sync activity log (up to 100 events)
 * with source and outcome filters and a one-tap Clear action.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object SyncHistoryScreen : Screen {
    @Immutable
    data class State(
        val items: List<SyncHistoryItem>,
        val totalCount: Int,
        val selectedSource: SyncSourceId?,
        val selectedOutcome: SyncLogOutcome?,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object NavigateBack : Event

        data class SelectSourceFilter(
            val sourceId: SyncSourceId?,
        ) : Event

        data class SelectOutcomeFilter(
            val outcome: SyncLogOutcome?,
        ) : Event

        data object ResetFilters : Event

        data object ClearHistory : Event
    }
}

@Immutable
data class SyncHistoryItem(
    val timestampEpochMs: Long,
    val sourceId: SyncSourceId,
    val sourceLabel: String,
    val outcome: SyncLogOutcome,
    val detailLabel: String,
)

@AssistedInject
class SyncHistoryPresenter(
    @Assisted private val navigator: Navigator,
    private val syncPreferences: SyncPreferencesRepository,
) : Presenter<SyncHistoryScreen.State> {
    @Composable
    override fun present(): SyncHistoryScreen.State {
        val rawHistory by syncPreferences.syncHistory.collectAsState(initial = emptyList())
        var selectedSource by remember { mutableStateOf<SyncSourceId?>(null) }
        var selectedOutcome by remember { mutableStateOf<SyncLogOutcome?>(null) }
        val scope = rememberCoroutineScope()

        val filteredItems =
            remember(rawHistory, selectedSource, selectedOutcome) {
                rawHistory
                    .asSequence()
                    .filter { entry -> selectedSource == null || entry.sourceId == selectedSource }
                    .filter { entry -> selectedOutcome == null || entry.outcome == selectedOutcome }
                    .map { it.toSyncHistoryItem() }
                    .toList()
            }

        return SyncHistoryScreen.State(
            items = filteredItems,
            totalCount = rawHistory.size,
            selectedSource = selectedSource,
            selectedOutcome = selectedOutcome,
        ) { event ->
            when (event) {
                SyncHistoryScreen.Event.NavigateBack -> {
                    navigator.pop()
                }

                is SyncHistoryScreen.Event.SelectSourceFilter -> {
                    selectedSource = event.sourceId
                }

                is SyncHistoryScreen.Event.SelectOutcomeFilter -> {
                    selectedOutcome = event.outcome
                }

                SyncHistoryScreen.Event.ResetFilters -> {
                    Snapshot.withMutableSnapshot {
                        selectedSource = null
                        selectedOutcome = null
                    }
                }

                SyncHistoryScreen.Event.ClearHistory -> {
                    scope.launch {
                        syncPreferences.clearSyncHistory()
                        Snapshot.withMutableSnapshot {
                            selectedSource = null
                            selectedOutcome = null
                        }
                    }
                }
            }
        }
    }

    @CircuitInject(SyncHistoryScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): SyncHistoryPresenter
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(SyncHistoryScreen::class, AppScope::class)
@Composable
fun SyncHistoryContent(
    state: SyncHistoryScreen.State,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val hasActiveFilter = state.selectedSource != null || state.selectedOutcome != null

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Sync Activity") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TrmnlBackIconButton(
                        onClick = { state.eventSink(SyncHistoryScreen.Event.NavigateBack) },
                    )
                },
                actions = {
                    if (state.totalCount > 0) {
                        TextButton(
                            onClick = { state.eventSink(SyncHistoryScreen.Event.ClearHistory) },
                        ) {
                            Text("Clear")
                        }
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
                    .padding(innerPadding),
        ) {
            if (state.totalCount > 0) {
                SyncHistoryFilterBar(
                    selectedSource = state.selectedSource,
                    selectedOutcome = state.selectedOutcome,
                    showingCount = state.items.size,
                    totalCount = state.totalCount,
                    onSelectSource = { state.eventSink(SyncHistoryScreen.Event.SelectSourceFilter(it)) },
                    onSelectOutcome = { state.eventSink(SyncHistoryScreen.Event.SelectOutcomeFilter(it)) },
                )
            }

            if (state.items.isEmpty()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    TrmnlPaperCard {
                        Text(
                            text =
                                if (hasActiveFilter) {
                                    "No matching events"
                                } else {
                                    "No sync activity yet"
                                },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text =
                                if (hasActiveFilter) {
                                    "Try clearing or changing your source and status filters."
                                } else {
                                    "On-device sync events (last ${SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES}) will appear here after your next sync."
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (hasActiveFilter) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = { state.eventSink(SyncHistoryScreen.Event.ResetFilters) },
                                shape = CircleShape,
                            ) {
                                Text("Reset Filters")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = state.items,
                        key = { item ->
                            "${item.timestampEpochMs}_${item.sourceId.name}_${item.outcome.name}_${item.detailLabel}"
                        },
                    ) { item ->
                        TrmnlPaperCard {
                            SyncHistoryRow(item = item, is24Hour = is24Hour)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncHistoryFilterBar(
    selectedSource: SyncSourceId?,
    selectedOutcome: SyncLogOutcome?,
    showingCount: Int,
    totalCount: Int,
    onSelectSource: (SyncSourceId?) -> Unit,
    onSelectOutcome: (SyncLogOutcome?) -> Unit,
) {
    val chipColors =
        FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedSource == null,
                onClick = { onSelectSource(null) },
                label = { Text("All sources") },
                shape = CircleShape,
                colors = chipColors,
            )
            FilterChip(
                selected = selectedSource == SyncSourceId.HEALTH_CONNECT,
                onClick = { onSelectSource(SyncSourceId.HEALTH_CONNECT) },
                label = { Text("Health Connect") },
                shape = CircleShape,
                colors = chipColors,
            )
            FilterChip(
                selected = selectedSource == SyncSourceId.SCREEN_TIME,
                onClick = { onSelectSource(SyncSourceId.SCREEN_TIME) },
                label = { Text("Screen Time") },
                shape = CircleShape,
                colors = chipColors,
            )
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedOutcome == null,
                onClick = { onSelectOutcome(null) },
                label = { Text("All statuses") },
                shape = CircleShape,
                colors = chipColors,
            )
            FilterChip(
                selected = selectedOutcome == SyncLogOutcome.SENT,
                onClick = { onSelectOutcome(SyncLogOutcome.SENT) },
                label = { Text("Sent") },
                shape = CircleShape,
                colors = chipColors,
            )
            FilterChip(
                selected = selectedOutcome == SyncLogOutcome.UNCHANGED,
                onClick = { onSelectOutcome(SyncLogOutcome.UNCHANGED) },
                label = { Text("Up to date") },
                shape = CircleShape,
                colors = chipColors,
            )
            FilterChip(
                selected = selectedOutcome == SyncLogOutcome.FAILED,
                onClick = { onSelectOutcome(SyncLogOutcome.FAILED) },
                label = { Text("Failed") },
                shape = CircleShape,
                colors = chipColors,
            )
            FilterChip(
                selected = selectedOutcome == SyncLogOutcome.SKIPPED,
                onClick = { onSelectOutcome(SyncLogOutcome.SKIPPED) },
                label = { Text("Skipped") },
                shape = CircleShape,
                colors = chipColors,
            )
        }

        Text(
            text =
                if (showingCount == totalCount) {
                    "$totalCount on-device events (last ${SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES})"
                } else {
                    "Showing $showingCount of $totalCount on-device events"
                },
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
        )
    }
}

@Composable
internal fun SyncHistoryRow(
    item: SyncHistoryItem,
    is24Hour: Boolean,
    modifier: Modifier = Modifier,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val (pillText, pillColors) =
        when (item.outcome) {
            SyncLogOutcome.SENT -> "Sent" to extendedColors.success
            SyncLogOutcome.UNCHANGED -> "Up to date" to extendedColors.info
            SyncLogOutcome.SKIPPED -> "Skipped" to extendedColors.warning
            SyncLogOutcome.FAILED -> "Failed" to extendedColors.errorStatus
        }
    val timestampLabel = remember(item.timestampEpochMs, is24Hour) { formatSyncTime(item.timestampEpochMs, is24Hour) }

    Row(
        modifier = modifier.fillMaxWidth(),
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
                    timestampLabel
                } else {
                    "$timestampLabel · ${item.detailLabel}"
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

private val syncTimeFormatter24h: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm")
private val syncTimeFormatter12h: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a")

internal fun formatSyncTime(
    epochMs: Long,
    is24Hour: Boolean = true,
): String =
    Instant
        .ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(if (is24Hour) syncTimeFormatter24h else syncTimeFormatter12h)

internal fun SyncLogEntry.toSyncHistoryItem(): SyncHistoryItem {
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
    return SyncHistoryItem(
        timestampEpochMs = timestampEpochMs,
        sourceId = sourceId,
        sourceLabel = sourceLabel,
        outcome = outcome,
        detailLabel = detailParts.joinToString(" · "),
    )
}

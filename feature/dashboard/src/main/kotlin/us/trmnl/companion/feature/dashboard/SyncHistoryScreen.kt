package us.trmnl.companion.feature.dashboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.ui.components.TrmnlBackIconButton
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.StatusColorTriplet
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import us.trmnl.companion.core.ui.R as UiR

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
        val isLoading: Boolean,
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

@AssistedInject
class SyncHistoryPresenter(
    @Assisted private val navigator: Navigator,
    private val syncPreferences: SyncPreferencesRepository,
) : Presenter<SyncHistoryScreen.State> {
    @Composable
    override fun present(): SyncHistoryScreen.State {
        val rawHistory by syncPreferences.syncHistory.collectAsState(initial = null)
        var selectedSource by rememberSaveable { mutableStateOf<SyncSourceId?>(null) }
        var selectedOutcome by rememberSaveable { mutableStateOf<SyncLogOutcome?>(null) }
        val scope = rememberCoroutineScope()

        val historyItems = remember(rawHistory) { rawHistory.orEmpty().toSyncHistoryItems() }
        val filteredItems =
            remember(historyItems, selectedSource, selectedOutcome) {
                historyItems.filter { item ->
                    (selectedSource == null || item.sourceId == selectedSource) &&
                        (selectedOutcome == null || item.outcome == selectedOutcome)
                }
            }

        return SyncHistoryScreen.State(
            items = filteredItems,
            totalCount = historyItems.size,
            isLoading = rawHistory == null,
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
    val locale = LocalConfiguration.current.locales[0]
    val calendar = rememberHistoryCalendar(context)
    val groups = remember(state.items, calendar.zone) { state.items.groupByLocalDay(calendar.zone) }
    val listState = rememberLazyListState()
    val sourceFilterFocus = remember { FocusRequester() }
    val emptyHeadingFocus = remember { FocusRequester() }
    var focusEmptyHeading by remember { mutableStateOf(false) }

    LaunchedEffect(state.selectedSource, state.selectedOutcome) {
        // Keep the scroll anchor on inserts. A new filter is a different view of the history.
        listState.scrollToItem(0)
    }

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
                            onClick = {
                                focusEmptyHeading = true
                                state.eventSink(SyncHistoryScreen.Event.ClearHistory)
                            },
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
                    sourceFilterFocus = sourceFilterFocus,
                    onSelectSource = { state.eventSink(SyncHistoryScreen.Event.SelectSourceFilter(it)) },
                    onSelectOutcome = { state.eventSink(SyncHistoryScreen.Event.SelectOutcomeFilter(it)) },
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                when {
                    state.isLoading -> {
                        item(key = "loading") {
                            Text("Checking sync activity…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    state.items.isEmpty() -> {
                        item(key = "empty") {
                            val matchingFilters = state.totalCount > 0
                            LaunchedEffect(matchingFilters, focusEmptyHeading) {
                                if (!matchingFilters && focusEmptyHeading) {
                                    emptyHeadingFocus.requestFocus()
                                    focusEmptyHeading = false
                                }
                            }
                            SyncHistoryEmpty(
                                matchingFilters = matchingFilters,
                                headingModifier = Modifier.focusRequester(emptyHeadingFocus).focusable(),
                                onReset = {
                                    sourceFilterFocus.requestFocus()
                                    state.eventSink(SyncHistoryScreen.Event.ResetFilters)
                                },
                            )
                        }
                    }

                    else -> {
                        groups.forEach { (day, entries) ->
                            item(key = "day:$day", contentType = "day") {
                                Text(
                                    text =
                                        when (day) {
                                            calendar.today -> "Today"
                                            calendar.today.minusDays(1) -> "Yesterday"
                                            else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
                                        },
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier =
                                        Modifier
                                            .padding(top = 8.dp, bottom = 8.dp, start = 24.dp)
                                            .semantics { heading() },
                                )
                            }
                            itemsIndexed(entries, key = { _, item -> item.key }, contentType = { _, _ -> "event" }) { index, item ->
                                TimelineEvent(
                                    item = item,
                                    timestampLabel = formatHistoryTime(item.timestampEpochMs, calendar, locale),
                                    connectAbove = index > 0,
                                    connectBelow = index < entries.lastIndex,
                                    modifier =
                                        Modifier.animateItem(
                                            fadeInSpec = tween(durationMillis = 170),
                                            placementSpec = null,
                                            fadeOutSpec = null,
                                        ),
                                )
                            }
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
    sourceFilterFocus: FocusRequester,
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
                modifier = Modifier.focusRequester(sourceFilterFocus),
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
                    if (totalCount == 1) "1 on-device event" else "$totalCount on-device events"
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
private fun SyncHistoryEmpty(
    matchingFilters: Boolean,
    headingModifier: Modifier,
    onReset: () -> Unit,
) {
    TrmnlPaperCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (matchingFilters) {
                TrmnlSectionIconPlate(
                    containerColor = TrmnlTheme.extendedColors.sectionSand,
                    iconRes = R.drawable.ic_activity_search,
                    size = 48.dp,
                    iconSize = 24.dp,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_activity_sleeping_display),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(width = 84.dp, height = 54.dp),
                )
            }
            Text(
                text = if (matchingFilters) "No matching events" else "All quiet for now",
                style = MaterialTheme.typography.titleMedium,
                modifier = headingModifier.semantics { heading() },
            )
            Text(
                text =
                    if (matchingFilters) {
                        "Change your filters to see more events."
                    } else {
                        "Manual and background syncs will appear here. This phone keeps up to " +
                            "${SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES} events."
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (matchingFilters) {
                OutlinedButton(onClick = onReset, shape = CircleShape) { Text("Reset Filters") }
            }
        }
    }
}

@Composable
private fun TimelineEvent(
    item: SyncHistoryItem,
    timestampLabel: String,
    connectAbove: Boolean,
    connectBelow: Boolean,
    modifier: Modifier = Modifier,
) {
    val railColor = MaterialTheme.colorScheme.outlineVariant
    val markerColor = activityOutcomeColors(item.outcome).rail
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .drawBehind {
                    val railInset = 9.dp.toPx()
                    val x = if (layoutDirection == LayoutDirection.Ltr) railInset else size.width - railInset
                    val y = minOf(31.dp.toPx(), size.height * 0.5f)
                    if (connectAbove) drawLine(railColor, Offset(x, 0f), Offset(x, y), 1.dp.toPx())
                    if (connectBelow) drawLine(railColor, Offset(x, y), Offset(x, size.height), 1.dp.toPx())
                    drawCircle(markerColor, radius = 3.dp.toPx(), center = Offset(x, y))
                }.padding(start = 24.dp, bottom = 8.dp),
    ) {
        TrmnlPaperCard {
            SyncHistoryRow(item, timestampLabel, showDetailsControl = true)
        }
    }
}

@Composable
private fun activityOutcomeColors(outcome: SyncLogOutcome) =
    when (outcome) {
        SyncLogOutcome.SENT -> {
            TrmnlTheme.extendedColors.success
        }

        SyncLogOutcome.UNCHANGED -> {
            StatusColorTriplet(
                container = MaterialTheme.colorScheme.surfaceContainer,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
                rail = MaterialTheme.colorScheme.outline,
            )
        }

        SyncLogOutcome.SKIPPED -> {
            TrmnlTheme.extendedColors.warning
        }

        SyncLogOutcome.FAILED -> {
            TrmnlTheme.extendedColors.errorStatus
        }
    }

@Composable
internal fun SyncHistoryRow(
    item: SyncHistoryItem,
    timestampLabel: String,
    modifier: Modifier = Modifier,
    showDetailsControl: Boolean = false,
) {
    val extendedColors = TrmnlTheme.extendedColors
    val pillText =
        when (item.outcome) {
            SyncLogOutcome.SENT -> "Sent"
            SyncLogOutcome.UNCHANGED -> "Up to date"
            SyncLogOutcome.SKIPPED -> "Skipped"
            SyncLogOutcome.FAILED -> "Failed"
        }
    var expanded by rememberSaveable(item.key) { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDetailsControl) {
                val isHealth = item.sourceId == SyncSourceId.HEALTH_CONNECT
                TrmnlSectionIconPlate(
                    containerColor = if (isHealth) extendedColors.sectionRose else extendedColors.sectionLavender,
                    iconRes = if (isHealth) UiR.drawable.ic_heart_outline else UiR.drawable.ic_clock,
                    size = 32.dp,
                    iconSize = 16.dp,
                )
            }
            Text(
                text = item.sourceLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TrmnlStatusPill(text = pillText, colors = activityOutcomeColors(item.outcome))
        }
        val subtitle =
            listOfNotNull(
                timestampLabel,
                item.byteSize?.let { "%,d B".format(it) },
                if (item.isManual) "Manual" else "Background",
            ).joinToString(" · ")
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (showDetailsControl && item.explanation != null) {
            val chevron = animateFloatAsState(if (expanded) 180f else 0f, label = "activityDetailsChevron")
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
            ) {
                Text(if (expanded) "Hide details" else "Show details")
                Icon(
                    painter = painterResource(UiR.drawable.ic_expand_more),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = chevron.value },
                )
            }
            AnimatedVisibility(visible = expanded, label = "activityDetails") {
                Text(
                    text = item.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

internal data class HistoryCalendar(
    val zone: ZoneId,
    val today: LocalDate,
    val is24Hour: Boolean,
)

@Composable
internal fun rememberHistoryCalendar(context: Context): HistoryCalendar {
    fun current(): HistoryCalendar {
        val zone = ZoneId.systemDefault()
        return HistoryCalendar(zone, LocalDate.now(zone), DateFormat.is24HourFormat(context))
    }

    var calendar by remember(context) { mutableStateOf(current()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { calendar = current() }
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    calendar = current()
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return calendar
}

private fun formatHistoryTime(
    epochMs: Long,
    calendar: HistoryCalendar,
    locale: Locale,
): String =
    Instant.ofEpochMilli(epochMs).atZone(calendar.zone).format(
        DateTimeFormatter.ofPattern(if (calendar.is24Hour) "HH:mm" else "h:mm a", locale),
    )

private val syncTimeFormatter24h: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm")
private val syncTimeFormatter12h: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a")

internal fun formatSyncTime(
    epochMs: Long,
    is24Hour: Boolean = true,
    zone: ZoneId = ZoneId.systemDefault(),
): String =
    Instant
        .ofEpochMilli(epochMs)
        .atZone(zone)
        .format(if (is24Hour) syncTimeFormatter24h else syncTimeFormatter12h)

@TrmnlScreenPreviews
@Composable
private fun SyncHistoryPreview() {
    TRMNLCompanionAppTheme {
        SyncHistoryContent(
            state =
                SyncHistoryScreen.State(
                    items =
                        listOf(
                            SyncHistoryItem(
                                key = 1L,
                                timestampEpochMs = 1_735_230_000_000L,
                                sourceId = SyncSourceId.SCREEN_TIME,
                                outcome = SyncLogOutcome.SENT,
                                byteSize = 455,
                                isManual = true,
                                explanation = null,
                            ),
                            SyncHistoryItem(
                                key = 2L,
                                timestampEpochMs = 1_735_229_400_000L,
                                sourceId = SyncSourceId.HEALTH_CONNECT,
                                outcome = SyncLogOutcome.UNCHANGED,
                                byteSize = 210,
                                isManual = false,
                                explanation = null,
                            ),
                            SyncHistoryItem(
                                key = 3L,
                                timestampEpochMs = 1_735_140_000_000L,
                                sourceId = SyncSourceId.HEALTH_CONNECT,
                                outcome = SyncLogOutcome.SENT,
                                byteSize = 318,
                                isManual = false,
                                explanation = null,
                            ),
                        ),
                    totalCount = 18,
                    isLoading = false,
                    selectedSource = null,
                    selectedOutcome = null,
                    eventSink = {},
                ),
        )
    }
}

@TrmnlScreenPreviews
@Composable
private fun SyncHistoryEmptyPreview() {
    TRMNLCompanionAppTheme {
        SyncHistoryContent(
            state =
                SyncHistoryScreen.State(
                    items = emptyList(),
                    totalCount = 0,
                    isLoading = false,
                    selectedSource = null,
                    selectedOutcome = null,
                    eventSink = {},
                ),
        )
    }
}

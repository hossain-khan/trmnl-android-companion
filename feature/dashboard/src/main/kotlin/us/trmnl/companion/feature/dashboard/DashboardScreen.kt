package us.trmnl.companion.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingState
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.core.sync.SyncSource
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
        val sources: List<SourceItem>,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object OpenPairing : Event

        data object OpenPrivacy : Event

        data object TriggerSyncNow : Event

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
    private val syncSources: Set<SyncSource>,
) : Presenter<DashboardScreen.State> {
    @Composable
    override fun present(): DashboardScreen.State {
        val credentials by credentialStore.credentials.collectAsState(initial = null)
        val unpairedReason by syncPreferences.unpairedReason.collectAsState(initial = null)
        val metadataMap by syncPreferences.observeAllMetadata().collectAsState(initial = emptyMap())
        val scope = rememberCoroutineScope()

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
        val statuses by produceState(initialValue = emptyMap<SyncSourceId, SourceStatus>(), sortedSources) {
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
            sources = sourceItems,
        ) { event ->
            when (event) {
                DashboardScreen.Event.OpenPairing -> {
                    navigator.goTo(PairingScreen())
                }

                DashboardScreen.Event.OpenPrivacy -> {
                    navigator.goTo(PrivacyPolicyScreen)
                }

                DashboardScreen.Event.TriggerSyncNow -> {
                    syncScheduler.triggerImmediateSync()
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("TRMNL Companion") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                actions = {
                    TextButton(onClick = { state.eventSink(DashboardScreen.Event.OpenPrivacy) }) {
                        Text("Privacy")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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
                    onOpenPairing = { state.eventSink(DashboardScreen.Event.OpenPairing) },
                    onSyncNow = { state.eventSink(DashboardScreen.Event.TriggerSyncNow) },
                )
            }

            item(key = "sources_header") {
                Text(
                    text = "Data Sources",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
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
    onOpenPairing: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val extendedColors = TrmnlTheme.extendedColors

    TrmnlPaperCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrmnlSectionIconPlate(
                containerColor = extendedColors.sectionSand,
                label = "TR",
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text =
                        when (pairingState) {
                            is PairingState.Unpaired -> "Not Paired"
                            is PairingState.Paired -> "TRMNL Connected"
                        },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text =
                        when (pairingState) {
                            is PairingState.Unpaired -> "Gateway: ${CompanionDefaults.DEFAULT_BASE_URL}"
                            is PairingState.Paired -> pairingState.baseUrl
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TrmnlStatusPill(
                text = if (pairingState is PairingState.Paired) "Paired" else "Unpaired",
                colors = if (pairingState is PairingState.Paired) extendedColors.success else extendedColors.info,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (pairingState) {
            is PairingState.Unpaired -> {
                Text(
                    text = "Pair with your TRMNL Companion plugin to push compact, opt-in daily summaries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onOpenPairing,
                    shape = CircleShape,
                ) {
                    Text("Pair Display")
                }
            }

            is PairingState.Paired -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSyncNow,
                        shape = CircleShape,
                    ) {
                        Text("Sync Now")
                    }
                    OutlinedButton(
                        onClick = onOpenPairing,
                        shape = CircleShape,
                    ) {
                        Text("Manage")
                    }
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
    val (plateColor, plateLabel) =
        when (source.id) {
            SyncSourceId.HEALTH_CONNECT -> extendedColors.sectionRose to "HC"
            SyncSourceId.SCREEN_TIME -> extendedColors.sectionLavender to "ST"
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
                label = plateLabel,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = source.displayName,
                    style = MaterialTheme.typography.titleSmall,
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
            Spacer(modifier = Modifier.height(6.dp))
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
}

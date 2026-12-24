package us.trmnl.companion.source.screentime

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.theme.TrmnlMonoTextStyle
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import java.time.Instant

@Serializable
@CircuitSerializable(AppScope::class)
data object ScreenTimeSettingsScreen : Screen {
    @Immutable
    data class State(
        val hasUsageAccess: Boolean,
        val testSnapshotSummary: String?,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object RefreshPermission : Event

        data object TestSnapshot : Event

        data object NavigateBack : Event
    }
}

@AssistedInject
class ScreenTimeSettingsPresenter(
    @Assisted private val navigator: Navigator,
    private val reader: UsageEventReader,
    private val collector: ScreenTimeCollector,
) : Presenter<ScreenTimeSettingsScreen.State> {
    @Composable
    override fun present(): ScreenTimeSettingsScreen.State {
        var hasUsageAccess by remember { mutableStateOf(reader.hasUsageAccessPermission()) }
        var testSnapshotSummary by remember { mutableStateOf<String?>(null) }

        return ScreenTimeSettingsScreen.State(
            hasUsageAccess = hasUsageAccess,
            testSnapshotSummary = testSnapshotSummary,
        ) { event ->
            when (event) {
                ScreenTimeSettingsScreen.Event.RefreshPermission -> {
                    hasUsageAccess = reader.hasUsageAccessPermission()
                }

                ScreenTimeSettingsScreen.Event.TestSnapshot -> {
                    testSnapshotSummary =
                        when (val result = collector.collect(Instant.now())) {
                            is CollectResult.Success -> {
                                "Ready · ${result.byteSize} B / ${SyncSourceId.SCREEN_TIME.maxPayloadBytes} B\n${result.jsonPayload}"
                            }

                            CollectResult.PermissionDenied -> {
                                "Enable Usage Access in Android Settings first."
                            }

                            is CollectResult.Skipped -> {
                                result.reason
                            }

                            is CollectResult.Error -> {
                                "Error: ${result.message}"
                            }
                        }
                }

                ScreenTimeSettingsScreen.Event.NavigateBack -> {
                    navigator.pop()
                }
            }
        }
    }

    @CircuitInject(ScreenTimeSettingsScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): ScreenTimeSettingsPresenter
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(ScreenTimeSettingsScreen::class, AppScope::class)
@Composable
fun ScreenTimeSettingsContent(
    state: ScreenTimeSettingsScreen.State,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extendedColors = TrmnlTheme.extendedColors

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    state.eventSink(ScreenTimeSettingsScreen.Event.RefreshPermission)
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
                title = { Text("Screen Time") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TextButton(onClick = { state.eventSink(ScreenTimeSettingsScreen.Event.NavigateBack) }) {
                        Text("← Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrmnlPaperCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrmnlSectionIconPlate(
                        containerColor = extendedColors.sectionLavender,
                        label = "ST",
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Usage Access Disclosure",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Aggregated locally (< 2 KB) · Zero notification text",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TrmnlStatusPill(
                        text = if (state.hasUsageAccess) "Granted" else "Needed",
                        colors = if (state.hasUsageAccess) extendedColors.success else extendedColors.warning,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text =
                        "TRMNL Companion uses Android Usage Access strictly to compute your daily screen time total, " +
                            "unlock count, 7-day trend, and high-level category breakdown for your paired TRMNL e-ink display. " +
                            "Individual app names, notification contents, and window titles are never uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        val packageIntent =
                            Intent(
                                Settings.ACTION_USAGE_ACCESS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                        val fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        runCatching { context.startActivity(packageIntent) }
                            .onFailure { context.startActivity(fallbackIntent) }
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.hasUsageAccess) "Manage Usage Access" else "Open Usage Access Settings")
                }
            }

            TrmnlPaperCard {
                Text(
                    text = "Included Summary Fields",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val fields =
                    listOf(
                        "Daily Screen Time" to "Minutes active today",
                        "Unlock Count" to "Keyguard dismiss events",
                        "7-Day Trend" to "Rolling daily totals",
                        "Category Breakdown" to "Social, Video, Productivity, Other",
                    )
                fields.forEachIndexed { index, (title, subtitle) ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = title, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (state.hasUsageAccess) {
                TrmnlPaperCard {
                    Text(
                        text = "Snapshot Verification",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { state.eventSink(ScreenTimeSettingsScreen.Event.TestSnapshot) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Preview Collected Snapshot")
                    }
                    state.testSnapshotSummary?.let { summary ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = summary,
                            style = TrmnlMonoTextStyle,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(extendedColors.codePlate)
                                    .padding(12.dp),
                        )
                    }
                }
            }
        }
    }
}

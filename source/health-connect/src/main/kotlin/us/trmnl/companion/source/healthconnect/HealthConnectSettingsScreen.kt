package us.trmnl.companion.source.healthconnect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import kotlinx.serialization.Serializable

@Serializable
@CircuitSerializable(AppScope::class)
data object HealthConnectSettingsScreen : Screen {
    @Immutable
    data class State(
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object NavigateBack : Event
    }
}

@AssistedInject
class HealthConnectSettingsPresenter(
    @Assisted private val navigator: Navigator,
) : Presenter<HealthConnectSettingsScreen.State> {
    @Composable
    override fun present(): HealthConnectSettingsScreen.State =
        HealthConnectSettingsScreen.State { event ->
            when (event) {
                HealthConnectSettingsScreen.Event.NavigateBack -> navigator.pop()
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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Health Connect") },
                navigationIcon = {
                    TextButton(onClick = { state.eventSink(HealthConnectSettingsScreen.Event.NavigateBack) }) {
                        Text("Back")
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
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Read-Only Health Telemetry",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text =
                    "Opt-in metrics (steps, sleep stages, heart rate, active calories, workouts, and HRV) " +
                        "and Health Connect permission flows will be implemented here in Phase 2.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

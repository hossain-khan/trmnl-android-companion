package us.trmnl.companion.feature.privacy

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
data object PrivacyPolicyScreen : Screen {
    @Immutable
    data class State(
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object NavigateBack : Event
    }
}

@AssistedInject
class PrivacyPolicyPresenter(
    @Assisted private val navigator: Navigator,
) : Presenter<PrivacyPolicyScreen.State> {
    @Composable
    override fun present(): PrivacyPolicyScreen.State =
        PrivacyPolicyScreen.State { event ->
            when (event) {
                PrivacyPolicyScreen.Event.NavigateBack -> navigator.pop()
            }
        }

    @CircuitInject(PrivacyPolicyScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): PrivacyPolicyPresenter
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(PrivacyPolicyScreen::class, AppScope::class)
@Composable
fun PrivacyPolicyContent(
    state: PrivacyPolicyScreen.State,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Privacy & Disclosures") },
                navigationIcon = {
                    TextButton(onClick = { state.eventSink(PrivacyPolicyScreen.Event.NavigateBack) }) {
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
                text = "Privacy-First Telemetry",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text =
                    "TRMNL Companion only reads data sources you explicitly enable. " +
                        "Compact daily summaries (< 2 KB) are pushed over HTTPS to your paired TRMNL Companion gateway " +
                        "using a revocable device token. No ads, no third-party analytics, and no raw notification text.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

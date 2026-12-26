package us.trmnl.companion.feature.privacy

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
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
import us.trmnl.companion.core.ui.components.TrmnlBackIconButton
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusBanner
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.core.ui.R as UiR

/**
 * Circuit screen presenting privacy policy disclosures for Health Connect and Screen Time access.
 * Also serves as the system target for Health Connect permission rationale intents.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object PrivacyPolicyScreen : Screen {
    @Immutable
    data class State(
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object NavigateBack : Event

        data object OpenAboutApp : Event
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
                PrivacyPolicyScreen.Event.OpenAboutApp -> navigator.goTo(AboutAppScreen)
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
    val extendedColors = TrmnlTheme.extendedColors
    val uriHandler = LocalUriHandler.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Privacy & Disclosures") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TrmnlBackIconButton(
                        onClick = { state.eventSink(PrivacyPolicyScreen.Event.NavigateBack) },
                    )
                },
                actions = {
                    IconButton(
                        onClick = { state.eventSink(PrivacyPolicyScreen.Event.OpenAboutApp) },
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
            TrmnlStatusBanner(
                title = "Privacy-First Telemetry",
                message =
                    "No ads, no third-party analytics, and no data selling. " +
                        "Only compact daily summaries you explicitly enable are sent to your paired TRMNL display.",
                colors = extendedColors.info,
            )

            DisclosureCard(
                iconRes = UiR.drawable.ic_heart_outline,
                iconContainerColor = extendedColors.sectionRose,
                title = "Health Connect Access (Read-Only)",
                body =
                    "When enabled, TRMNL Companion reads only the Health Connect categories you grant " +
                        "(Steps, Sleep stages, Heart Rate, Active Calories, Workouts, and optional HRV). " +
                        "Data is aggregated locally on your phone into a compact daily JSON summary (< 4 KB) " +
                        "and sent over HTTPS to your paired TRMNL Companion gateway solely to render your e-paper display. " +
                        "Optional background read access allows periodic sync via WorkManager without opening the app.",
            )

            DisclosureCard(
                iconRes = UiR.drawable.ic_clock,
                iconContainerColor = extendedColors.sectionLavender,
                title = "Screen Time / Usage Access",
                body =
                    "When enabled, Usage Access is used strictly to compute daily total screen time, " +
                        "device unlock counts, notification counts, recent daily trends, and high-level app category totals (< 2 KB). " +
                        "The summary can also include the first unlock and last active times of the day. " +
                        "Notification counts contain totals only. Raw usage events stay on your phone.",
            )

            DisclosureCard(
                iconRes = UiR.drawable.ic_lock,
                iconContainerColor = extendedColors.sectionSage,
                title = "Minimal Retention & Instant Deletion",
                body =
                    "Your device authenticates using an encrypted, revocable Bearer token stored with " +
                        "Android Keystore + Google Tink - no TRMNL account ID is stored on Android. " +
                        "Disconnecting this device or toggling a source off in the app stops future uploads immediately. " +
                        "The gateway keeps a rolling 30-day history of previously synced summaries, and you can revoke " +
                        "the device or delete all server-side history immediately from the TRMNL portal or by " +
                        "uninstalling the TRMNL plugin.",
            )

            TrmnlPaperCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrmnlSectionIconPlate(
                        containerColor = extendedColors.sectionSand,
                        iconRes = UiR.drawable.ic_github,
                        size = 38.dp,
                        iconSize = 20.dp,
                    )
                    Text(
                        text = "Open Source & Auditable",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text =
                        "Both the TRMNL Companion Android app and the API gateway server are open source " +
                            "under the Apache License 2.0. Anyone can audit how permissions are used, " +
                            "how daily totals are aggregated locally, and how summaries are rendered.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = { uriHandler.openUri(GITHUB_REPO_URL) },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("View Android App on GitHub")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { uriHandler.openUri(GATEWAY_REPO_URL) },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("View API Gateway on GitHub")
                }
            }
        }
    }
}

private const val GITHUB_REPO_URL = "https://github.com/hossain-khan/trmnl-android-companion"
private const val GATEWAY_REPO_URL = "https://github.com/hossain-khan/trmnl-companion-worker"

@Composable
private fun DisclosureCard(
    @DrawableRes iconRes: Int,
    iconContainerColor: Color,
    title: String,
    body: String,
) {
    TrmnlPaperCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrmnlSectionIconPlate(
                containerColor = iconContainerColor,
                iconRes = iconRes,
                size = 38.dp,
                iconSize = 18.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

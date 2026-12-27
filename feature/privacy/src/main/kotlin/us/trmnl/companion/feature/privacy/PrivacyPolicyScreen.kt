package us.trmnl.companion.feature.privacy

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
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
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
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
        Box(
            modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding).padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PrivacyOverview()

                ExpandableDisclosureCard(
                    iconRes = UiR.drawable.ic_smartphone,
                    iconContainerColor = extendedColors.sectionSage,
                    title = "What stays on your phone",
                    summary = "Raw health records and usage events.",
                ) {
                    DisclosureText(
                        "The app does not upload individual app names, notification text, or window contents.",
                    )
                }

                Text(
                    text = "What gets shared",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                )
                ExpandableDisclosureCard(
                    iconRes = UiR.drawable.ic_heart_outline,
                    iconContainerColor = extendedColors.sectionRose,
                    title = "Health Connect (read-only)",
                    summary = "Daily summaries from the health categories you allow.",
                ) {
                    DisclosureText(
                        "Depending on access, the summary can include steps, sleep and sleep stages, heart rate, active calories, " +
                            "workouts, or heart rate variability (< 4 KB).",
                    )
                    DisclosureText(
                        "Background access is optional. It lets the app sync when it is closed.",
                    )
                }

                ExpandableDisclosureCard(
                    iconRes = UiR.drawable.ic_clock,
                    iconContainerColor = extendedColors.sectionLavender,
                    title = "Screen Time (Usage Access)",
                    summary = "Screen time, unlocks, and notification counts.",
                ) {
                    DisclosureText(
                        "Usage Access lets the app summarize screen time, unlocks, notification counts, recent daily trends, " +
                            "and time by app category (< 2 KB). The summary can also include the first unlock and last active " +
                            "times of the day. Notification counts contain totals only.",
                    )
                }

                ExpandableDisclosureCard(
                    iconRes = UiR.drawable.ic_cloud_sync,
                    iconContainerColor = extendedColors.sectionSand,
                    title = "How summaries reach TRMNL",
                    summary = "Your phone sends daily summaries to your paired gateway.",
                ) {
                    DisclosureText(
                        "The app builds daily summaries on your phone. When sync is on, it sends them over HTTPS to your " +
                            "paired gateway so the TRMNL plugin can show them on your e-paper display.",
                    )
                    DisclosureText(
                        "Your phone stores an encrypted, revocable device token with Android Keystore and Google Tink. " +
                            "It does not store your TRMNL account ID.",
                    )
                }

                ExpandableDisclosureCard(
                    iconRes = UiR.drawable.ic_lock,
                    iconContainerColor = extendedColors.sectionSage,
                    title = "Stop syncing or delete data",
                    summary = "Stop sync on this phone or erase history in the plugin settings.",
                ) {
                    DisclosureSubheading("Stop future uploads")
                    DisclosureText(
                        "Turn off a data source on the Dashboard or choose Disconnect This Device under Manage. " +
                            "Disconnecting removes the pairing from this phone. Summaries already sent stay on the gateway.",
                    )

                    DisclosureSubheading("Retention and deletion")
                    DisclosureText(
                        "The hosted TRMNL Companion gateway keeps a rolling 30-day window of synced summaries. " +
                            "For a custom gateway, check with its operator.",
                    )
                    DisclosureText(
                        "To erase synced history on the hosted gateway, open your TRMNL Companion plugin settings. " +
                            "Under Privacy & Data Control, choose Delete All Synced Data & Unpair Devices. " +
                            "This also revokes access for every paired phone. Uninstalling the TRMNL plugin also removes its synced history.",
                    )

                    OutlinedButton(
                        onClick = { uriHandler.openUri(PRIVACY_GUIDE_URL) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open setup and privacy guide")
                    }
                }

                ExpandableDisclosureCard(
                    iconRes = UiR.drawable.ic_github,
                    iconContainerColor = extendedColors.sectionSand,
                    title = "Open Source & Auditable",
                    summary = "The Android app and gateway source are available on GitHub.",
                ) {
                    DisclosureText(
                        "Both projects use the Apache License 2.0. You can audit how permissions are used, " +
                            "how daily totals are aggregated locally, and how summaries are rendered.",
                    )
                    OutlinedButton(
                        onClick = { uriHandler.openUri(GITHUB_REPO_URL) },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("View Android App on GitHub")
                    }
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
}

private const val PRIVACY_GUIDE_URL = "https://companion.trmnl.us/docs"
private const val GITHUB_REPO_URL = "https://github.com/hossain-khan/trmnl-android-companion"
private const val GATEWAY_REPO_URL = "https://github.com/hossain-khan/trmnl-companion-worker"

@Composable
private fun PrivacyOverview() {
    val extendedColors = TrmnlTheme.extendedColors
    TrmnlPaperCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrmnlSectionIconPlate(
                containerColor = extendedColors.sectionSage,
                iconRes = UiR.drawable.ic_verified_user_24dp,
                size = 64.dp,
                iconSize = 32.dp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Text(
                text = "Your data, your choice",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            PrivacyCommitment("Only daily summaries you choose to sync")
            PrivacyCommitment("No app names or notification text uploaded")
            PrivacyCommitment("No ads, third-party analytics, or data selling")
        }
    }
}

@Composable
private fun PrivacyCommitment(text: String) {
    val fontSize = MaterialTheme.typography.bodyMedium.fontSize
    // Place the icon center in the first line's letter height, even when the text wraps.
    val baselineInset = with(LocalDensity.current) { (fontSize.toPx() * 0.35f).toInt() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(UiR.drawable.ic_check),
            contentDescription = null,
            tint = TrmnlTheme.extendedColors.success.content,
            modifier = Modifier.size(18.dp).alignBy { it.measuredHeight / 2 + baselineInset },
        )
        DisclosureText(text, modifier = Modifier.alignByBaseline())
    }
}

@Composable
private fun ExpandableDisclosureCard(
    @DrawableRes iconRes: Int,
    iconContainerColor: Color,
    title: String,
    summary: String,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation = animateFloatAsState(if (expanded) 180f else 0f, label = "disclosureChevron")

    TrmnlPaperCard {
        DisclosureHeader(
            iconRes = iconRes,
            iconContainerColor = iconContainerColor,
            title = title,
            modifier =
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (expanded) "Collapse details" else "Expand details",
                    ) { expanded = !expanded }
                    .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                    .heightIn(min = 48.dp),
        ) {
            Icon(
                painter = painterResource(UiR.drawable.ic_expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = chevronRotation.value },
            )
        }
        Spacer(Modifier.height(6.dp))
        DisclosureText(summary)
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            label = "disclosureDetails",
        ) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun DisclosureHeader(
    @DrawableRes iconRes: Int,
    iconContainerColor: Color,
    title: String,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().semantics { heading() },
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
            modifier = Modifier.weight(1f),
        )
        trailingContent()
    }
}

@Composable
private fun DisclosureSubheading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 4.dp).semantics { heading() },
    )
}

@Composable
private fun DisclosureText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@TrmnlScreenPreviews
@Composable
private fun PrivacyPolicyPreview() {
    TRMNLCompanionAppTheme {
        PrivacyPolicyContent(
            state = PrivacyPolicyScreen.State(eventSink = {}),
        )
    }
}

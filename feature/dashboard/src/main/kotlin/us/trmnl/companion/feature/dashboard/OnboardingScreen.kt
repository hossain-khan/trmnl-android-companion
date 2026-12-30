package us.trmnl.companion.feature.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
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
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.feature.pairing.PairingScreen
import us.trmnl.companion.feature.privacy.AppIntroRouteProvider
import kotlin.math.abs
import us.trmnl.companion.core.ui.R as UiR

/**
 * Swipeable 4-page first-run onboarding explaining the relationship between this app,
 * the TRMNL Companion plugin, and its privacy-first data posture.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data class OnboardingScreen(
    val isReplay: Boolean = false,
) : Screen {
    @Immutable
    data class State(
        val isReplay: Boolean,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object Skip : Event

        data object PairDisplay : Event

        data object ExploreDashboard : Event
    }
}

@AssistedInject
class OnboardingPresenter(
    @Assisted private val screen: OnboardingScreen,
    @Assisted private val navigator: Navigator,
    private val syncPreferences: SyncPreferencesRepository,
) : Presenter<OnboardingScreen.State> {
    @Composable
    override fun present(): OnboardingScreen.State {
        val scope = rememberCoroutineScope()
        return OnboardingScreen.State(
            isReplay = screen.isReplay,
        ) { event ->
            when (event) {
                OnboardingScreen.Event.Skip,
                OnboardingScreen.Event.ExploreDashboard,
                -> {
                    if (screen.isReplay) {
                        navigator.pop()
                    } else {
                        scope.launch {
                            syncPreferences.setOnboardingCompleted(true)
                            navigator.resetRoot(DashboardScreen)
                        }
                    }
                }

                OnboardingScreen.Event.PairDisplay -> {
                    if (screen.isReplay) {
                        navigator.pop()
                    } else {
                        scope.launch {
                            syncPreferences.setOnboardingCompleted(true)
                            navigator.resetRoot(DashboardScreen)
                            navigator.goTo(PairingScreen())
                        }
                    }
                }
            }
        }
    }

    @CircuitInject(OnboardingScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(
            screen: OnboardingScreen,
            navigator: Navigator,
        ): OnboardingPresenter
    }
}

private data class OnboardingPageSpec(
    val eyebrow: String,
    val title: String,
    val body: String,
)

private val onboardingPages =
    listOf(
        OnboardingPageSpec(
            eyebrow = "TRMNL PLUGIN COMPANION",
            title = "Wellness on your TRMNL display",
            body =
                "TRMNL Companion bridges optional Android wellness summaries to the TRMNL Companion plugin on your e-paper screen.",
        ),
        OnboardingPageSpec(
            eyebrow = "OPT-IN SUMMARIES",
            title = "Only compact summaries",
            body =
                "Choose Health Connect, Screen Time, or both. Data is aggregated locally (< 4 KB) and you can inspect the exact JSON before syncing.",
        ),
        OnboardingPageSpec(
            eyebrow = "PRIVACY-FIRST",
            title = "Private by design",
            body =
                "No camera permission, no raw app names or notification text, and zero tracking. Disconnect or erase synced data anytime.",
        ),
        OnboardingPageSpec(
            eyebrow = "QUICK SETUP",
            title = "Ready when you are",
            body =
                "Open the TRMNL Companion plugin settings on your TRMNL dashboard to generate a single-use pairing QR code.",
        ),
    )

@CircuitInject(OnboardingScreen::class, AppScope::class)
@Composable
fun OnboardingContent(
    state: OnboardingScreen.State,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { onboardingPages.size })
    val scope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == onboardingPages.lastIndex

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            val isWideLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = 24.dp,
                            vertical = if (isWideLandscape) 6.dp else 12.dp,
                        ),
            ) {
                // Top brand row + Skip / Close
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(UiR.drawable.ic_trmnl_glyph),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "TRMNL Companion",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    AnimatedVisibility(
                        visible = !isLastPage || state.isReplay,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        label = "onboardingSkipAction",
                    ) {
                        TextButton(
                            onClick = { state.eventSink(OnboardingScreen.Event.Skip) },
                        ) {
                            Text(if (state.isReplay) "Close" else "Skip")
                        }
                    }
                }

                // Swipeable pager
                HorizontalPager(
                    state = pagerState,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                ) { pageIndex ->
                    val spec = onboardingPages[pageIndex]
                    val pageOffsetProvider = {
                        (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                    }

                    if (isWideLandscape) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .weight(0.46f)
                                        .fillMaxHeight(),
                                contentAlignment = Alignment.Center,
                            ) {
                                OnboardingPageArtwork(
                                    pageIndex = pageIndex,
                                    pageOffsetProvider = pageOffsetProvider,
                                    compact = true,
                                )
                            }

                            Column(
                                modifier =
                                    Modifier
                                        .weight(0.54f)
                                        .graphicsLayer {
                                            val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                                            translationX = -offset * 36f
                                            alpha = 1f - abs(offset) * 0.65f
                                        },
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = spec.eyebrow,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = spec.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = spec.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(264.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                OnboardingPageArtwork(
                                    pageIndex = pageIndex,
                                    pageOffsetProvider = pageOffsetProvider,
                                    compact = false,
                                )
                            }

                            Spacer(modifier = Modifier.height(28.dp))

                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val offset = pageOffsetProvider().coerceIn(-1f, 1f)
                                            translationX = -offset * 40f
                                            alpha = 1f - abs(offset) * 0.65f
                                        },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = spec.eyebrow,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = spec.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = spec.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }

                if (isWideLandscape) {
                    // Single-row compact bottom bar in landscape
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OnboardingPageIndicator(
                            pageCount = onboardingPages.size,
                            currentPage = pagerState.currentPage,
                        )

                        AnimatedContent(
                            targetState = isLastPage,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "onboardingLandscapeCta",
                        ) { onLastPage ->
                            if (!onLastPage) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    },
                                    shape = CircleShape,
                                ) {
                                    Text("Continue")
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (!state.isReplay) {
                                        TextButton(
                                            onClick = {
                                                state.eventSink(OnboardingScreen.Event.ExploreDashboard)
                                            },
                                        ) {
                                            Text("Explore Dashboard")
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            state.eventSink(OnboardingScreen.Event.PairDisplay)
                                        },
                                        shape = CircleShape,
                                    ) {
                                        if (!state.isReplay) {
                                            Icon(
                                                painter = painterResource(UiR.drawable.ic_qr_code),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Pair Display")
                                        } else {
                                            Text("Done")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Portrait stacked indicator + full-width CTA
                    OnboardingPageIndicator(
                        pageCount = onboardingPages.size,
                        currentPage = pagerState.currentPage,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                    )

                    AnimatedContent(
                        targetState = isLastPage,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "onboardingCta",
                    ) { onLastPage ->
                        if (!onLastPage) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Continue")
                                }
                                Spacer(modifier = Modifier.height(48.dp))
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Button(
                                    onClick = {
                                        state.eventSink(OnboardingScreen.Event.PairDisplay)
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (!state.isReplay) {
                                        Icon(
                                            painter = painterResource(UiR.drawable.ic_qr_code),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Pair Display")
                                    } else {
                                        Text("Done")
                                    }
                                }
                                if (!state.isReplay) {
                                    TextButton(
                                        onClick = { state.eventSink(OnboardingScreen.Event.ExploreDashboard) },
                                    ) {
                                        Text("Explore Dashboard")
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(48.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPageArtwork(
    pageIndex: Int,
    pageOffsetProvider: () -> Float,
    compact: Boolean,
) {
    when (pageIndex) {
        0 -> PhoneToDisplayArtwork(pageOffsetProvider = pageOffsetProvider, compact = compact)
        1 -> SummariesArtwork(pageOffsetProvider = pageOffsetProvider, compact = compact)
        2 -> PrivacyShieldArtwork(pageOffsetProvider = pageOffsetProvider, compact = compact)
        else -> PairReadyArtwork(pageOffsetProvider = pageOffsetProvider, compact = compact)
    }
}

@Composable
private fun OnboardingPageIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val selected = currentPage == index
            val indicatorTransition =
                updateTransition(
                    targetState = selected,
                    label = "onboardingIndicator_$index",
                )
            val width by indicatorTransition.animateDp(
                transitionSpec = { spring(dampingRatio = 0.75f) },
                label = "indicatorWidth",
            ) { isSelected ->
                if (isSelected) 26.dp else 8.dp
            }
            val color =
                indicatorTransition.animateColor(
                    label = "indicatorColor",
                ) { isSelected ->
                    if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                }
            if (index > 0) {
                Spacer(modifier = Modifier.width(6.dp))
            }
            Box(
                modifier =
                    Modifier
                        .height(8.dp)
                        .width(width)
                        .clip(CircleShape)
                        .drawBehind { drawRect(color.value) },
            )
        }
    }
}

@ContributesBinding(AppScope::class)
internal class DashboardAppIntroRouteProvider : AppIntroRouteProvider {
    override fun create(): Screen = OnboardingScreen(isReplay = true)
}

@TrmnlScreenPreviews
@Composable
private fun OnboardingPreview() {
    TRMNLCompanionAppTheme {
        OnboardingContent(
            state = OnboardingScreen.State(isReplay = false, eventSink = {}),
        )
    }
}

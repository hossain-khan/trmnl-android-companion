package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.sync.FakeSyncPreferencesRepository
import us.trmnl.companion.feature.pairing.PairingScreen

class OnboardingPresenterTest {
    @Test
    fun `skip marks onboarding completed and resets root to dashboard`() =
        runTest {
            val screen = OnboardingScreen(isReplay = false)
            val navigator = FakeNavigator(screen)
            val prefs = FakeSyncPreferencesRepository()
            val presenter = OnboardingPresenter(screen, navigator, prefs)

            presenter.test {
                val state = awaitItem()
                assertThat(state.isReplay).isFalse()

                state.eventSink(OnboardingScreen.Event.Skip)
                val reset = navigator.awaitResetRoot()
                assertThat(reset.newRoot).isEqualTo(DashboardScreen)
                assertThat(prefs.hasCompletedOnboarding.first()).isTrue()
            }
        }

    @Test
    fun `pair display marks onboarding completed resets root to dashboard and opens pairing`() =
        runTest {
            val screen = OnboardingScreen(isReplay = false)
            val navigator = FakeNavigator(screen)
            val prefs = FakeSyncPreferencesRepository()
            val presenter = OnboardingPresenter(screen, navigator, prefs)

            presenter.test {
                val state = awaitItem()
                state.eventSink(OnboardingScreen.Event.PairDisplay)

                val reset = navigator.awaitResetRoot()
                assertThat(reset.newRoot).isEqualTo(DashboardScreen)
                assertThat(navigator.awaitNextScreen()).isEqualTo(PairingScreen())
                assertThat(prefs.hasCompletedOnboarding.first()).isTrue()
            }
        }

    @Test
    fun `replay mode pops without mutating onboarding preference`() =
        runTest {
            val screen = OnboardingScreen(isReplay = true)
            val navigator = FakeNavigator(screen)
            val prefs = FakeSyncPreferencesRepository()
            val presenter = OnboardingPresenter(screen, navigator, prefs)

            presenter.test {
                val state = awaitItem()
                assertThat(state.isReplay).isTrue()

                state.eventSink(OnboardingScreen.Event.Skip)
                navigator.awaitPop()
                assertThat(prefs.hasCompletedOnboarding.first()).isFalse()
            }
        }
}

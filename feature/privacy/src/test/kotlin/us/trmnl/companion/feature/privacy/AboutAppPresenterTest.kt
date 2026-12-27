package us.trmnl.companion.feature.privacy

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.runtime.screen.Screen
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.AppBuildInfo

class AboutAppPresenterTest {
    @Test
    fun `exposes build metadata, opens app intro, and pops on navigate back`() =
        runTest {
            val buildInfo =
                AppBuildInfo(
                    versionName = "0.4.0",
                    versionCode = 5,
                    buildType = "release",
                    gitCommitSha = "fc4d17b",
                )
            val navigator = FakeNavigator(AboutAppScreen)
            val presenter =
                AboutAppPresenter(
                    navigator = navigator,
                    appBuildInfo = buildInfo,
                    appIntroRouteProvider = AppIntroRouteProvider { FakeAppIntroScreen },
                )

            presenter.test {
                val state = awaitItem()
                assertThat(state.buildInfo).isEqualTo(buildInfo)

                state.eventSink(AboutAppScreen.Event.OpenAppIntro)
                assertThat(navigator.awaitNextScreen()).isEqualTo(FakeAppIntroScreen)

                state.eventSink(AboutAppScreen.Event.NavigateBack)
                navigator.awaitPop()
            }
        }

    @Test
    fun `privacy policy presenter navigates to AboutAppScreen and pops on back`() =
        runTest {
            val navigator = FakeNavigator(PrivacyPolicyScreen)
            val presenter = PrivacyPolicyPresenter(navigator = navigator)

            presenter.test {
                val state = awaitItem()

                state.eventSink(PrivacyPolicyScreen.Event.OpenAboutApp)
                assertThat(navigator.awaitNextScreen()).isEqualTo(AboutAppScreen)

                state.eventSink(PrivacyPolicyScreen.Event.NavigateBack)
                navigator.awaitPop()
            }
        }
}

private data object FakeAppIntroScreen : Screen

package us.trmnl.companion.source.screentime

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.sync.FakeSyncPreferencesRepository
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ScreenTimeSettingsPresenterTest {
    @Test
    fun `generating preview toggles loading state and populates ledger on completion`() =
        runTest {
            val readStarted = CountDownLatch(1)
            val allowFinish = CountDownLatch(1)
            val reader =
                GatedUsageEventReader(
                    granted = true,
                    onReadEvents = {
                        readStarted.countDown()
                        allowFinish.await(5, TimeUnit.SECONDS)
                        emptyList()
                    },
                )
            val presenter =
                ScreenTimeSettingsPresenter(
                    navigator = FakeNavigator(ScreenTimeSettingsScreen),
                    reader = reader,
                    collector = ScreenTimeCollector(reader),
                    syncPreferences = FakeSyncPreferencesRepository(),
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val ready = expectMostRecentItem()
                assertThat(ready.hasUsageAccess).isTrue()
                assertThat(ready.isGeneratingPreview).isFalse()

                ready.eventSink(ScreenTimeSettingsScreen.Event.TestSnapshot)
                val loading = awaitItem()
                assertThat(loading.isGeneratingPreview).isTrue()
                assertThat(readStarted.await(5, TimeUnit.SECONDS)).isTrue()

                allowFinish.countDown()
                var settled = awaitItem()
                while (settled.isGeneratingPreview) {
                    settled = awaitItem()
                }
                assertThat(settled.isGeneratingPreview).isFalse()
                assertThat(settled.snapshotError).isNull()
                assertThat(settled.snapshotPreview).isNotNull()

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `granting usage access enables source and confirms grant, revoking clears preview`() =
        runTest {
            val reader = GatedUsageEventReader(granted = false)
            val prefs = FakeSyncPreferencesRepository()
            val presenter =
                ScreenTimeSettingsPresenter(
                    navigator = FakeNavigator(ScreenTimeSettingsScreen),
                    reader = reader,
                    collector = ScreenTimeCollector(reader),
                    syncPreferences = prefs,
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val initial = expectMostRecentItem()
                assertThat(initial.hasUsageAccess).isFalse()

                initial.eventSink(ScreenTimeSettingsScreen.Event.OpenUsageAccessSettings)
                reader.granted = true
                initial.eventSink(ScreenTimeSettingsScreen.Event.RefreshPermission)
                testScheduler.advanceUntilIdle()
                val granted = expectMostRecentItem()
                assertThat(granted.hasUsageAccess).isTrue()
                assertThat(granted.showAccessConfirmation).isTrue()
                assertThat(granted.syncEnabled).isTrue()

                reader.granted = false
                granted.eventSink(ScreenTimeSettingsScreen.Event.RefreshPermission)
                testScheduler.advanceUntilIdle()
                val revoked = expectMostRecentItem()
                assertThat(revoked.hasUsageAccess).isFalse()
                assertThat(revoked.showAccessConfirmation).isFalse()
                assertThat(revoked.snapshotPreview).isNull()

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `settings launch failure surfaces banner, preview error surfaces cleanly, and back pops`() =
        runTest {
            val reader =
                GatedUsageEventReader(
                    granted = true,
                    onReadEvents = { throw IllegalStateException("usage stats failed") },
                )
            val navigator = FakeNavigator(ScreenTimeSettingsScreen)
            val presenter =
                ScreenTimeSettingsPresenter(
                    navigator = navigator,
                    reader = reader,
                    collector = ScreenTimeCollector(reader),
                    syncPreferences = FakeSyncPreferencesRepository(),
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val initial = expectMostRecentItem()
                assertThat(initial.settingsLaunchFailed).isFalse()

                initial.eventSink(ScreenTimeSettingsScreen.Event.UsageAccessSettingsLaunchFailed)
                val failedLaunch = awaitItem()
                assertThat(failedLaunch.settingsLaunchFailed).isTrue()

                failedLaunch.eventSink(ScreenTimeSettingsScreen.Event.OpenUsageAccessSettings)
                val clearedLaunch = awaitItem()
                assertThat(clearedLaunch.settingsLaunchFailed).isFalse()

                clearedLaunch.eventSink(ScreenTimeSettingsScreen.Event.TestSnapshot)
                var errored = awaitItem()
                while (errored.isGeneratingPreview) {
                    errored = awaitItem()
                }
                assertThat(errored.snapshotPreview).isNull()
                assertThat(errored.snapshotError).contains("usage stats failed")

                errored.eventSink(ScreenTimeSettingsScreen.Event.NavigateBack)
                navigator.awaitPop()

                cancelAndIgnoreRemainingEvents()
            }
        }

    private class GatedUsageEventReader(
        var granted: Boolean,
        private val onReadEvents: () -> List<UsageEventRecord> = { emptyList() },
    ) : UsageEventReader {
        override fun hasUsageAccessPermission(): Boolean = granted

        override fun readEvents(
            startMs: Long,
            endMs: Long,
        ): List<UsageEventRecord> = onReadEvents()

        override fun resolveCategoryName(packageName: String): String = AndroidUsageEventReader.CATEGORY_OTHER
    }
}

package us.trmnl.companion.source.healthconnect

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.sync.FakeSyncPreferencesRepository
import java.time.Instant

class HealthConnectSettingsPresenterTest {
    @Test
    fun `generating preview toggles loading state, ignores duplicate taps, and populates ledger`() =
        runTest {
            val readGate = CompletableDeferred<Unit>()
            var readStarted = 0
            val reader =
                GatedHealthDataReader(
                    grantedPermissions = setOf(HealthConnectPermissions.READ_STEPS),
                    onReadSteps = {
                        readStarted++
                        readGate.await()
                        8_420
                    },
                )
            val presenter =
                HealthConnectSettingsPresenter(
                    navigator = FakeNavigator(HealthConnectSettingsScreen),
                    reader = reader,
                    collector = HealthConnectCollector(reader),
                    syncPreferences = FakeSyncPreferencesRepository(),
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val ready = expectMostRecentItem()
                assertThat(ready.hasAnyForegroundPermission).isTrue()
                assertThat(ready.isGeneratingPreview).isFalse()
                assertThat(ready.snapshotPreview).isNull()

                ready.eventSink(HealthConnectSettingsScreen.Event.TestSnapshot)
                val loading = awaitItem()
                assertThat(loading.isGeneratingPreview).isTrue()

                // Duplicate tap while already generating is ignored
                loading.eventSink(HealthConnectSettingsScreen.Event.TestSnapshot)
                testScheduler.advanceUntilIdle()
                assertThat(readStarted).isEqualTo(1)

                readGate.complete(Unit)
                testScheduler.advanceUntilIdle()
                val settled = expectMostRecentItem()
                assertThat(settled.isGeneratingPreview).isFalse()
                assertThat(settled.snapshotError).isNull()
                assertThat(settled.snapshotPreview).isNotNull()
                assertThat(settled.snapshotPreview!!.ledgerEntries).isNotEmpty()

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `revoking permissions cancels in-flight preview and resets loading state`() =
        runTest {
            val readGate = CompletableDeferred<Unit>()
            val reader =
                GatedHealthDataReader(
                    grantedPermissions = setOf(HealthConnectPermissions.READ_STEPS),
                    onReadSteps = {
                        readGate.await()
                        5_000
                    },
                )
            val presenter =
                HealthConnectSettingsPresenter(
                    navigator = FakeNavigator(HealthConnectSettingsScreen),
                    reader = reader,
                    collector = HealthConnectCollector(reader),
                    syncPreferences = FakeSyncPreferencesRepository(),
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val ready = expectMostRecentItem()

                ready.eventSink(HealthConnectSettingsScreen.Event.TestSnapshot)
                val loading = awaitItem()
                assertThat(loading.isGeneratingPreview).isTrue()

                reader.grantedPermissions = emptySet()
                loading.eventSink(HealthConnectSettingsScreen.Event.RefreshPermissions)
                testScheduler.advanceUntilIdle()
                val revoked = expectMostRecentItem()
                assertThat(revoked.hasAnyForegroundPermission).isFalse()
                assertThat(revoked.isGeneratingPreview).isFalse()
                assertThat(revoked.snapshotPreview).isNull()

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `permission request grants auto-enable source, preview errors surface cleanly, and back pops`() =
        runTest {
            val reader =
                GatedHealthDataReader(
                    grantedPermissions = emptySet(),
                    onReadSteps = { throw IllegalStateException("health read failed") },
                )
            val navigator = FakeNavigator(HealthConnectSettingsScreen)
            val prefs = FakeSyncPreferencesRepository()
            val presenter =
                HealthConnectSettingsPresenter(
                    navigator = navigator,
                    reader = reader,
                    collector = HealthConnectCollector(reader),
                    syncPreferences = prefs,
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val initial = expectMostRecentItem()
                assertThat(initial.hasAnyForegroundPermission).isFalse()

                initial.eventSink(HealthConnectSettingsScreen.Event.PermissionRequestStarted)
                reader.grantedPermissions = setOf(HealthConnectPermissions.READ_STEPS)
                initial.eventSink(HealthConnectSettingsScreen.Event.PermissionRequestFinished)
                testScheduler.advanceUntilIdle()

                val granted = expectMostRecentItem()
                assertThat(granted.hasAnyForegroundPermission).isTrue()
                assertThat(granted.permissionFeedbackTitle).isNotNull()
                assertThat(granted.syncEnabled).isTrue()

                granted.eventSink(HealthConnectSettingsScreen.Event.TestSnapshot)
                testScheduler.advanceUntilIdle()
                val errored = expectMostRecentItem()
                assertThat(errored.isGeneratingPreview).isFalse()
                assertThat(errored.snapshotPreview).isNull()
                assertThat(errored.snapshotError).contains("health read failed")

                errored.eventSink(HealthConnectSettingsScreen.Event.NavigateBack)
                navigator.awaitPop()

                cancelAndIgnoreRemainingEvents()
            }
        }

    private class GatedHealthDataReader(
        var grantedPermissions: Set<String>,
        private val onReadSteps: suspend () -> Int?,
    ) : HealthDataReader {
        override fun getAvailability(): HealthAvailability = HealthAvailability.Available

        override suspend fun getPermissionsSnapshot(): HealthPermissionsSnapshot =
            HealthPermissionsSnapshot(
                grantedPermissions = grantedPermissions,
                supportsBackgroundRead = true,
            )

        override suspend fun readStepsTotal(
            start: Instant,
            end: Instant,
        ): Int? = onReadSteps()

        override suspend fun readActiveCaloriesKcal(
            start: Instant,
            end: Instant,
        ): Int? = null

        override suspend fun readSleepSummary(
            start: Instant,
            end: Instant,
        ): SleepPayload? = null

        override suspend fun readHeartRateSummary(
            start: Instant,
            end: Instant,
        ): HeartRatePayload? = null

        override suspend fun readLatestHrvRmssdMs(
            start: Instant,
            end: Instant,
        ): Double? = null

        override suspend fun readWorkouts(
            start: Instant,
            end: Instant,
        ): List<WorkoutPayload> = emptyList()
    }
}

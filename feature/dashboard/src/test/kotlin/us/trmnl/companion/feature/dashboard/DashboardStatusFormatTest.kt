package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.runtime.screen.Screen
import org.junit.Test
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId

class DashboardStatusFormatTest {
    @Test
    fun `formatGatewayHost strips scheme and trailing slash`() {
        assertThat(formatGatewayHost("https://companion.trmnl.us/")).isEqualTo("companion.trmnl.us")
        assertThat(formatGatewayHost("http://192.168.1.5:8080/")).isEqualTo("192.168.1.5:8080")
        assertThat(formatGatewayHost("HTTPS://custom.example.com///")).isEqualTo("custom.example.com")
        assertThat(formatGatewayHost("  companion.trmnl.us  ")).isEqualTo("companion.trmnl.us")
    }

    @Test
    fun `resolveSyncHealthDot returns NONE while checking or before choosing sources`() {
        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.CHECKING,
                isBackgroundRestricted = false,
                sources = listOf(sourceItem(status = SourceStatus.Ready, lastSyncLabel = "Dec 30, 00:18")),
            ),
        ).isEqualTo(SyncHealthDot.NONE)

        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES,
                isBackgroundRestricted = false,
                sources = listOf(sourceItem(enabled = false)),
            ),
        ).isEqualTo(SyncHealthDot.NONE)
    }

    @Test
    fun `resolveSyncHealthDot returns HEALTHY when enabled source is ready and synced`() {
        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.SYNC_NOW,
                isBackgroundRestricted = false,
                sources = listOf(sourceItem(status = SourceStatus.Ready, lastSyncLabel = "Dec 30, 00:18")),
            ),
        ).isEqualTo(SyncHealthDot.HEALTHY)
    }

    @Test
    fun `resolveSyncHealthDot returns NONE when enabled source has not synced yet`() {
        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.SEND_FIRST_SUMMARY,
                isBackgroundRestricted = false,
                sources = listOf(sourceItem(status = SourceStatus.Ready, lastSyncLabel = null)),
            ),
        ).isEqualTo(SyncHealthDot.NONE)
    }

    @Test
    fun `resolveSyncHealthDot returns WARNING when battery restricted or permission missing`() {
        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.SYNC_NOW,
                isBackgroundRestricted = true,
                sources = listOf(sourceItem(status = SourceStatus.Ready, lastSyncLabel = "Dec 30, 00:18")),
            ),
        ).isEqualTo(SyncHealthDot.WARNING)

        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.SYNC_NOW,
                isBackgroundRestricted = false,
                sources =
                    listOf(
                        sourceItem(status = SourceStatus.BackgroundPermissionMissing, lastSyncLabel = "Dec 30, 00:18"),
                    ),
            ),
        ).isEqualTo(SyncHealthDot.WARNING)
    }

    @Test
    fun `resolveSyncHealthDot prioritizes ERROR over WARNING`() {
        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.RETRY_PENDING,
                isBackgroundRestricted = true,
                sources = listOf(sourceItem(status = SourceStatus.Ready, lastSyncLabel = "Dec 30, 00:18")),
            ),
        ).isEqualTo(SyncHealthDot.ERROR)

        assertThat(
            resolveSyncHealthDot(
                primaryAction = DashboardScreen.PrimaryAction.SYNC_NOW,
                isBackgroundRestricted = true,
                sources =
                    listOf(
                        sourceItem(
                            status = SourceStatus.Ready,
                            lastSyncLabel = "Dec 30, 00:18",
                            lastError = "Network timeout",
                        ),
                    ),
            ),
        ).isEqualTo(SyncHealthDot.ERROR)
    }

    private fun sourceItem(
        enabled: Boolean = true,
        status: SourceStatus? = SourceStatus.Ready,
        lastSyncLabel: String? = null,
        lastError: String? = null,
    ): DashboardScreen.SourceItem =
        DashboardScreen.SourceItem(
            id = SyncSourceId.HEALTH_CONNECT,
            displayName = "Health Connect",
            description = "Steps and sleep",
            status = status,
            enabled = enabled,
            lastSyncLabel = lastSyncLabel,
            lastError = lastError,
            settingsScreen = DummyScreen,
        )

    private data object DummyScreen : Screen
}

package us.trmnl.companion.core.sync

import com.slack.circuit.runtime.screen.Screen
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant

class FakeSyncSource(
    override val id: SyncSourceId = SyncSourceId.HEALTH_CONNECT,
    private val status: SourceStatus = SourceStatus.Ready,
    private val collectResult: CollectResult = CollectResult.Skipped("No snapshot configured"),
    override val displayName: String = id.name,
    override val settingsScreen: Screen = PlaceholderSettingsScreen,
    private val statusProvider: (suspend () -> SourceStatus)? = null,
    private val beforeCollect: suspend () -> Unit = {},
) : SyncSource {
    override val description: String = "Fake sync source"
    override val defaultIntervalHours: Long = 1L

    var collectionCount = 0
        private set

    override suspend fun checkStatus(): SourceStatus = statusProvider?.invoke() ?: status

    override suspend fun collectSnapshot(now: Instant): CollectResult {
        collectionCount++
        beforeCollect()
        return collectResult
    }

    private data object PlaceholderSettingsScreen : Screen
}

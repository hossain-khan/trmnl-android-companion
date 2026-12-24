package us.trmnl.companion.core.sync

import com.slack.circuit.runtime.screen.Screen
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant

/**
 * Core plugin contract implemented by every `:source:*` module.
 *
 * Implementations contribute themselves into `Set<SyncSource>` via Metro's
 * `@ContributesIntoSet(AppScope::class, binding = binding<SyncSource>())` so
 * `:core:sync` and `:feature:dashboard` discover all sources automatically.
 */
interface SyncSource {
    val id: SyncSourceId
    val displayName: String
    val description: String
    val defaultIntervalHours: Long

    /** Circuit [Screen] destination for source-specific onboarding, disclosures, and metric toggles. */
    val settingsScreen: Screen

    /** Current OS permission and availability state for this source. */
    suspend fun checkStatus(): SourceStatus

    /** Build a compact, aggregated JSON payload (< 2 KB) ready for `/api/v1/{id.apiPath}/sync`. */
    suspend fun collectSnapshot(now: Instant): CollectResult
}

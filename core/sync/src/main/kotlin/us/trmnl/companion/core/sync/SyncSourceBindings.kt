package us.trmnl.companion.core.sync

import androidx.work.ListenableWorker
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Multibinds
import kotlin.reflect.KClass

/**
 * Declares multibinding containers for pluggable [SyncSource] plugins and WorkManager worker factories.
 */
@ContributesTo(AppScope::class)
@BindingContainer
interface SyncSourceBindings {
    @Multibinds(allowEmpty = true)
    fun syncSources(): Set<SyncSource>

    @Multibinds(allowEmpty = true)
    fun workerProviders(): Map<KClass<out ListenableWorker>, WorkerInstanceFactory<*>>
}

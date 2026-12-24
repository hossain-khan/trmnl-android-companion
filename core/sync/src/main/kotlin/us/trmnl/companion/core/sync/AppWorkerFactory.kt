package us.trmnl.companion.core.sync

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlin.reflect.KClass

/**
 * Assisted factory contract for Metro-injected WorkManager workers.
 */
interface WorkerInstanceFactory<T : ListenableWorker> {
    fun create(params: WorkerParameters): T
}

/**
 * Custom [WorkerFactory] that instantiates workers from Metro's multibound [WorkerInstanceFactory] map.
 */
@ContributesBinding(AppScope::class)
internal class AppWorkerFactory(
    private val workerProviders: Map<KClass<out ListenableWorker>, WorkerInstanceFactory<*>>,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = workerProviders[Class.forName(workerClassName).kotlin]?.create(workerParameters)
}

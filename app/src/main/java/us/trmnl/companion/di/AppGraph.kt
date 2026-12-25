package us.trmnl.companion.di

import android.content.Context
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import com.slack.circuit.foundation.Circuit
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.android.MetroAppComponentProviders
import us.trmnl.companion.BuildConfig
import us.trmnl.companion.core.di.ApplicationContext
import us.trmnl.companion.core.model.PairingNetworkPolicy
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.SyncScheduler

/**
 * Root Metro dependency graph for [AppScope], exposing Circuit, WorkManager, and sync entry points.
 */
@DependencyGraph(scope = AppScope::class)
interface AppGraph : MetroAppComponentProviders {
    val circuit: Circuit
    val workManager: WorkManager
    val workerFactory: WorkerFactory
    val credentialStore: CredentialStore
    val syncScheduler: SyncScheduler

    @Provides
    fun providesWorkManager(
        @ApplicationContext context: Context,
    ): WorkManager = WorkManager.getInstance(context)

    /**
     * Confines cleartext `http://` pairing origins to debug builds so release builds
     * strictly require `https://` across QR scans, deep links, paste, and manual entry.
     */
    @Provides
    fun providesPairingNetworkPolicy(): PairingNetworkPolicy = PairingNetworkPolicy(allowHttp = BuildConfig.DEBUG)

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(
            @ApplicationContext @Provides context: Context,
        ): AppGraph
    }
}

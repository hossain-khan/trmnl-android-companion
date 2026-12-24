package us.trmnl.companion

import android.app.Application
import androidx.work.Configuration
import dev.zacsweers.metro.createGraphFactory
import dev.zacsweers.metrox.android.MetroAppComponentProviders
import dev.zacsweers.metrox.android.MetroApplication
import us.trmnl.companion.di.AppGraph

/**
 * Application entry point providing the Metro DI graph and custom WorkManager factory.
 */
class TRMNLCompanionApp :
    Application(),
    MetroApplication,
    Configuration.Provider {
    val appGraph by lazy { createGraphFactory<AppGraph.Factory>().create(this) }

    override val appComponentProviders: MetroAppComponentProviders
        get() = appGraph

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(appGraph.workerFactory).build()
}

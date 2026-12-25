package us.trmnl.companion

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Quick Settings tile allowing users to trigger an immediate TRMNL sync from the notification shade.
 */
class SyncTileService : TileService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        serviceScope.launch {
            val isPaired = isDevicePaired()
            val model = resolveTileState(isPaired = isPaired, isSyncing = false)
            applyTileModel(model)
        }
    }

    override fun onClick() {
        super.onClick()
        serviceScope.launch {
            if (!isDevicePaired()) {
                applyTileModel(resolveTileState(isPaired = false, isSyncing = false))
                val intent =
                    Intent(this@SyncTileService, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pendingIntent =
                        PendingIntent.getActivity(
                            this@SyncTileService,
                            0,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    startActivityAndCollapse(pendingIntent)
                } else {
                    startActivityAndCollapseLegacy(intent)
                }
                return@launch
            }

            applyTileModel(resolveTileState(isPaired = true, isSyncing = true))
            val appGraph = (application as TRMNLCompanionApp).appGraph
            appGraph.syncScheduler.triggerImmediateSync()
            applyTileModel(
                TileModel(
                    state = Tile.STATE_INACTIVE,
                    subtitle = "Sync queued",
                ),
            )
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun startActivityAndCollapseLegacy(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun isDevicePaired(): Boolean {
        val appGraph = (application as TRMNLCompanionApp).appGraph
        val creds = appGraph.credentialStore.credentials.firstOrNull()
        return creds != null && creds.ingestToken.isNotBlank()
    }

    private fun applyTileModel(model: TileModel) {
        val tile = qsTile ?: return
        tile.label = TILE_LABEL
        tile.state = model.state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = model.subtitle
        }
        tile.updateTile()
    }

    internal data class TileModel(
        val state: Int,
        val subtitle: String,
    )

    internal companion object {
        const val TILE_LABEL = "TRMNL Sync"

        fun resolveTileState(
            isPaired: Boolean,
            isSyncing: Boolean,
        ): TileModel =
            when {
                !isPaired -> TileModel(state = Tile.STATE_INACTIVE, subtitle = "Not paired")
                isSyncing -> TileModel(state = Tile.STATE_ACTIVE, subtitle = "Syncing...")
                else -> TileModel(state = Tile.STATE_INACTIVE, subtitle = "Tap to sync")
            }
    }
}

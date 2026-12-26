package us.trmnl.companion.feature.pairing

import com.slack.circuit.runtime.screen.Screen

/**
 * Supplies the Circuit [Screen] for Sync Settings without creating a module dependency cycle
 * between `:feature:pairing` and `:feature:dashboard`.
 */
fun interface SyncSettingsRouteProvider {
    fun create(): Screen
}

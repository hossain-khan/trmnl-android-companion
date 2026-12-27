package us.trmnl.companion.feature.privacy

import com.slack.circuit.runtime.screen.Screen

/**
 * Supplies the Circuit [Screen] for replaying the app intro without creating a module
 * dependency cycle between `:feature:privacy` and `:feature:dashboard`.
 */
fun interface AppIntroRouteProvider {
    fun create(): Screen
}

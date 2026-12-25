package us.trmnl.companion.core.sync

import android.app.ActivityManager
import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import us.trmnl.companion.core.di.ApplicationContext

/**
 * Checks whether Android is restricting background execution for this app.
 *
 * Returns `true` only when the user or OS has explicitly set background usage to Restricted,
 * avoiding false-positive warnings on Android's normal "Optimized" default.
 */
interface BatteryRestrictionChecker {
    fun isBackgroundRestricted(): Boolean
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class AndroidBatteryRestrictionChecker(
    @ApplicationContext private val context: Context,
) : BatteryRestrictionChecker {
    override fun isBackgroundRestricted(): Boolean {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        return activityManager?.isBackgroundRestricted == true
    }
}

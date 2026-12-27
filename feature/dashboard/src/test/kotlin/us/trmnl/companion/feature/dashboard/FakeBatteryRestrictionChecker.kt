package us.trmnl.companion.feature.dashboard

import us.trmnl.companion.core.sync.BatteryRestrictionChecker

internal class FakeBatteryRestrictionChecker(
    var restricted: Boolean = false,
) : BatteryRestrictionChecker {
    override fun isBackgroundRestricted(): Boolean = restricted
}

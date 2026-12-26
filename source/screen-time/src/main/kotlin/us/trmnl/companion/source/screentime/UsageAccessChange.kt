package us.trmnl.companion.source.screentime

internal data class UsageAccessChange(
    val enableSource: Boolean,
    val confirmGrant: Boolean,
)

internal fun resolveUsageAccessChange(
    previous: Boolean,
    current: Boolean,
    requestBaseline: Boolean?,
): UsageAccessChange =
    UsageAccessChange(
        enableSource = current && !(requestBaseline ?: previous),
        confirmGrant = current && requestBaseline == false,
    )

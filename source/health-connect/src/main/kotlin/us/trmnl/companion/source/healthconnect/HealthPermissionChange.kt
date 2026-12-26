package us.trmnl.companion.source.healthconnect

internal data class HealthPermissionChange(
    val enableSource: Boolean,
    val invalidatePreview: Boolean,
    val newlyGranted: Set<String>,
)

internal fun resolveHealthPermissionChange(
    previous: Set<String>?,
    current: Set<String>,
    requestBaseline: Set<String>?,
): HealthPermissionChange {
    val previousMetrics = previous?.intersect(HealthConnectPermissions.FOREGROUND_PERMISSIONS)
    val beforeGrant = requestBaseline?.intersect(HealthConnectPermissions.FOREGROUND_PERMISSIONS) ?: previousMetrics
    val currentMetrics = current.intersect(HealthConnectPermissions.FOREGROUND_PERMISSIONS)
    val supported = HealthConnectPermissions.FOREGROUND_PERMISSIONS + HealthConnectPermissions.READ_BACKGROUND
    return HealthPermissionChange(
        enableSource = beforeGrant?.isEmpty() == true && currentMetrics.isNotEmpty(),
        invalidatePreview = previousMetrics != currentMetrics,
        newlyGranted = requestBaseline?.let { (current - it).intersect(supported) }.orEmpty(),
    )
}

internal fun healthPermissionFeedbackTitle(newlyGranted: Set<String>): String? {
    val metricCount = newlyGranted.count { it in HealthConnectPermissions.FOREGROUND_PERMISSIONS }
    return when {
        metricCount == 1 -> "1 metric allowed"
        metricCount > 1 -> "$metricCount metrics allowed"
        HealthConnectPermissions.READ_BACKGROUND in newlyGranted -> "Background read access granted"
        else -> null
    }
}

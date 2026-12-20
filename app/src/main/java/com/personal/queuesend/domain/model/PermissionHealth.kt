package com.personal.queuesend.domain.model

data class PermissionHealth(
    val accessibilityEnabled: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val batteryOptimizationIgnored: Boolean = false,
    val isAndroid13Plus: Boolean = false
) {
    val allRequiredReady: Boolean
        get() = accessibilityEnabled && overlayGranted && (!isAndroid13Plus || notificationsGranted)

    val showRestrictedSettingsGuide: Boolean
        get() = isAndroid13Plus && !accessibilityEnabled

    val grantedRequiredCount: Int
        get() {
            var count = 0
            if (accessibilityEnabled) count++
            if (overlayGranted) count++
            if (!isAndroid13Plus || notificationsGranted) count++
            return count
        }

    val totalRequiredCount: Int
        get() = if (isAndroid13Plus) 3 else 2
}

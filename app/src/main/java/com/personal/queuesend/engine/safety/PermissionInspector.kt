package com.personal.queuesend.engine.safety

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.core.app.NotificationManagerCompat
import com.personal.queuesend.domain.model.PermissionHealth
import com.personal.queuesend.engine.accessibility.QueueSendAccessibilityService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PermissionInspector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _status = MutableStateFlow(computeStatus())
    val status: StateFlow<PermissionHealth> = _status.asStateFlow()

    fun refresh(): PermissionHealth {
        val latest = computeStatus()
        _status.value = latest
        return latest
    }

    private fun computeStatus(): PermissionHealth {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val enabledServices = am?.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        ).orEmpty()
        val expectedClass = QueueSendAccessibilityService::class.java.name
        val accEnabled = enabledServices.any { info ->
            info.resolveInfo.serviceInfo.packageName == context.packageName &&
                info.resolveInfo.serviceInfo.name == expectedClass
        }

        val overlayGranted = Settings.canDrawOverlays(context)
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } else {
            true
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        return PermissionHealth(
            accessibilityEnabled = accEnabled,
            overlayGranted = overlayGranted,
            notificationsGranted = notificationsGranted,
            batteryOptimizationIgnored = batteryIgnored,
            isAndroid13Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )
    }
}

@Singleton
class OverlayBoundsTracker @Inject constructor() {
    @Volatile
    var currentPillBounds: Rect? = null
}

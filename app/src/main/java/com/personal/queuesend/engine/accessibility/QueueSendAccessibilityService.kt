package com.personal.queuesend.engine.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.personal.queuesend.domain.model.StopReason
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.engine.orchestrator.AutomationOrchestrator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class QueueSendAccessibilityService : AccessibilityService() {

    @Inject lateinit var bridge: AccessibilityServiceBridge
    @Inject lateinit var orchestrator: AutomationOrchestrator
    @Inject lateinit var windowSelector: WindowSelector
    @Inject lateinit var preferencesRepository: PreferencesRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var volumeStopEnabledCached: Boolean = true
    private var consumingVolumeDownUp: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        bridge.attach(this)
        serviceScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                volumeStopEnabledCached = prefs.volumeDownEmergencyStop
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // O(1) immediate return when not actively sending to ensure zero idle battery drain
        if (!orchestrator.isRunning()) return
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val activePkg = windowSelector.getActiveApplicationPackage(this) ?: return
            serviceScope.launch {
                orchestrator.onPackageSwitched(activePkg)
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null || event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (volumeStopEnabledCached && orchestrator.isRunning()) {
                consumingVolumeDownUp = true
                serviceScope.launch {
                    val prefs = preferencesRepository.preferences.first()
                    if (prefs.volumeDownEmergencyStop) {
                        orchestrator.stop(StopReason.VOLUME_KEY_EMERGENCY)
                    }
                }
                return true
            }
            return false
        }
        if (event.action == KeyEvent.ACTION_UP && consumingVolumeDownUp) {
            consumingVolumeDownUp = false
            return true
        }
        return false
    }

    override fun onInterrupt() {
        serviceScope.launch {
            orchestrator.onAccessibilityDisconnected()
        }
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        bridge.detach(this)
        serviceScope.launch {
            orchestrator.onAccessibilityDisconnected()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        bridge.detach(this)
        serviceScope.cancel()
        super.onDestroy()
    }
}

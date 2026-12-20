package com.personal.queuesend.engine.accessibility

import android.accessibilityservice.AccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccessibilityServiceBridge @Inject constructor() {
    @Volatile
    private var serviceRef: WeakReference<AccessibilityService>? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    fun attach(service: AccessibilityService) {
        serviceRef = WeakReference(service)
        _connected.value = true
    }

    fun detach(service: AccessibilityService) {
        if (serviceRef?.get() === service) {
            serviceRef = null
            _connected.value = false
        }
    }

    fun getService(): AccessibilityService? = serviceRef?.get()
}

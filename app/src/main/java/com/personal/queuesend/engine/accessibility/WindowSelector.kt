package com.personal.queuesend.engine.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import javax.inject.Inject
import javax.inject.Singleton

fun AccessibilityNodeInfo.recycleIfLegacy() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        @Suppress("DEPRECATION")
        runCatching { recycle() }
    }
}

@Singleton
class WindowSelector @Inject constructor() {

    /**
     * Strictly selects the highest-layer TYPE_APPLICATION window.
     * Excludes TYPE_APPLICATION_OVERLAY, TYPE_ACCESSIBILITY_OVERLAY, TYPE_INPUT_METHOD, and TYPE_SYSTEM
     * so Test Chat Sandbox (same package as the floating overlay) never collides with our own pill.
     */
    fun getActiveApplicationRoot(service: AccessibilityService, preferredPackage: String? = null): AccessibilityNodeInfo? {
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        val appWindows = windows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .sortedByDescending { it.layer }

        // First try matching preferredPackage if provided
        if (!preferredPackage.isNullOrBlank()) {
            for (win in appWindows) {
                val root = runCatching { win.root }.getOrNull() ?: continue
                if (root.packageName?.toString() == preferredPackage) {
                    return root
                }
                root.recycleIfLegacy()
            }
        }

        // Otherwise return top-most TYPE_APPLICATION root
        for (win in appWindows) {
            val root = runCatching { win.root }.getOrNull()
            if (root != null) {
                return root
            }
        }

        // Last-resort fallback
        return runCatching { service.rootInActiveWindow }.getOrNull()
    }

    fun getActiveApplicationPackage(service: AccessibilityService): String? {
        val root = getActiveApplicationRoot(service, preferredPackage = null) ?: return null
        return try {
            root.packageName?.toString()
        } finally {
            root.recycleIfLegacy()
        }
    }

    /**
     * Returns union screen Rect of any visible IME (soft keyboard) window.
     */
    fun getImeBounds(service: AccessibilityService): Rect? {
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        val imeWindows = windows.filter { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        if (imeWindows.isEmpty()) return null
        val union = Rect()
        val tmp = Rect()
        var found = false
        for (win in imeWindows) {
            win.getBoundsInScreen(tmp)
            if (!tmp.isEmpty) {
                if (!found) {
                    union.set(tmp)
                    found = true
                } else {
                    union.union(tmp)
                }
            }
        }
        return if (found) union else null
    }
}

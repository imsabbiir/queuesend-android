package com.personal.queuesend.engine.accessibility

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.accessibility.AccessibilityNodeInfo
import com.personal.queuesend.data.profiles.TargetAppProfileRegistry
import com.personal.queuesend.domain.model.AppCalibration
import com.personal.queuesend.domain.model.AutomationError
import com.personal.queuesend.domain.model.PauseReason
import com.personal.queuesend.engine.orchestrator.AutomationActionDriver
import com.personal.queuesend.engine.orchestrator.StepSendResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccessibilityActionDriver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bridge: AccessibilityServiceBridge,
    private val windowSelector: WindowSelector,
    private val nodeDiscovery: NodeDiscoveryEngine,
    private val gestureExecutor: GestureExecutor,
    private val profileRegistry: TargetAppProfileRegistry
) : AutomationActionDriver {

    override fun isConnected(): Boolean = bridge.getService() != null

    override fun getForegroundPackage(): String? {
        val service = bridge.getService() ?: return null
        return windowSelector.getActiveApplicationPackage(service)
    }

    override fun snapshotChatHeader(packageName: String): String? {
        val service = bridge.getService() ?: return null
        val root = windowSelector.getActiveApplicationRoot(service, packageName) ?: return null
        val profile = profileRegistry.profileFor(packageName)
        val screenHeight = gestureExecutor.getPhysicalDisplaySize(context).y
        return try {
            nodeDiscovery.snapshotChatTitle(root, profile, screenHeight)
        } finally {
            root.recycleIfLegacy()
        }
    }

    override suspend fun sendMessage(
        targetPackage: String,
        messageText: String,
        calibration: AppCalibration?,
        clipboardRestoreEnabled: Boolean,
        preSendSettleMs: Long
    ): StepSendResult {
        val service = bridge.getService()
            ?: return StepSendResult.Failed(AutomationError.ACCESSIBILITY_DISCONNECTED)

        val profile = profileRegistry.profileFor(targetPackage)
        val displaySize = gestureExecutor.getPhysicalDisplaySize(context)
        val density = context.resources.displayMetrics.density

        var root = windowSelector.getActiveApplicationRoot(service, targetPackage)
            ?: return StepSendResult.Paused(PauseReason.TARGET_APP_UNRESPONSIVE)

        // Check Instagram DM composer guard if we're in Instagram
        val inputNodeInitially = nodeDiscovery.findInputNode(root, profile, displaySize.y)
        if (inputNodeInitially == null && calibration?.inputNormX == null) {
            root.recycleIfLegacy()
            if (targetPackage == "com.instagram.android") {
                return StepSendResult.Paused(PauseReason.LEFT_DM_SCREEN)
            }
            return StepSendResult.Failed(AutomationError.INPUT_NOT_FOUND)
        }

        // Focus input (using calibrated tap if node missing or preferGestureFallback)
        if (inputNodeInitially != null && calibration?.preferGestureFallback != true) {
            inputNodeInitially.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            inputNodeInitially.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            delay(80L)
        } else if (calibration?.inputNormX != null && calibration.inputNormY != null) {
            when (val tap = gestureExecutor.tapNormalized(service, calibration.inputNormX, calibration.inputNormY, checkImeOcclusion = false)) {
                GestureTapResult.Completed -> delay(160L)
                GestureTapResult.OwnOverlayOccluded -> {
                    root.recycleIfLegacy()
                    return StepSendResult.Paused(PauseReason.OWN_OVERLAY_OCCLUDING_TARGET)
                }
                else -> {
                    root.recycleIfLegacy()
                    return StepSendResult.Failed(AutomationError.GESTURE_CANCELLED)
                }
            }
        }

        // Re-query input after focus
        root.recycleIfLegacy()
        root = windowSelector.getActiveApplicationRoot(service, targetPackage)
            ?: return StepSendResult.Paused(PauseReason.TARGET_APP_UNRESPONSIVE)

        val inputNode = nodeDiscovery.findInputNode(root, profile, displaySize.y)
        if (inputNode == null) {
            root.recycleIfLegacy()
            return StepSendResult.Failed(AutomationError.INPUT_NOT_FOUND)
        }

        // Inject text (ACTION_SET_TEXT primary, Clipboard + ACTION_PASTE fallback)
        var injected = false
        var savedClip: ClipData? = null
        var usedPasteFallback = false

        if (!profile.preferPasteFallback) {
            injected = injectViaSetText(inputNode, messageText)
        }

        if (!injected) {
            val clipboardOutcome = injectViaClipboardPaste(inputNode, messageText, clipboardRestoreEnabled)
            if (clipboardOutcome is ClipboardInjectResult.Denied) {
                root.recycleIfLegacy()
                return StepSendResult.Failed(AutomationError.CLIPBOARD_DENIED, clipboardOutcome.reason)
            }
            if (clipboardOutcome is ClipboardInjectResult.Success) {
                injected = true
                usedPasteFallback = true
                savedClip = clipboardOutcome.previousClip
            } else if (profile.preferPasteFallback) {
                // Messenger fallback retry with ACTION_SET_TEXT if paste fails
                injected = injectViaSetText(inputNode, messageText)
            }
        }

        if (!injected) {
            root.recycleIfLegacy()
            return StepSendResult.Failed(AutomationError.INJECTION_FAILED)
        }

        val inputRect = Rect()
        inputNode.getBoundsInScreen(inputRect)
        root.recycleIfLegacy()

        // Human-like pre-send settle delay (also lets WhatsApp/Messenger mutate mic/like -> Send)
        delay(preSendSettleMs)

        // Poll Send button every 100ms up to 1200ms
        var sentClicked = false
        var disabledSeen = false
        val pollDeadlineMs = System.currentTimeMillis() + 1200L

        while (!sentClicked && System.currentTimeMillis() <= pollDeadlineMs) {
            val pollRoot = windowSelector.getActiveApplicationRoot(service, targetPackage)
            if (pollRoot != null) {
                val res = nodeDiscovery.findSendNode(pollRoot, profile, inputRect, density)
                val sendNode = res.node
                if (sendNode != null) {
                    sentClicked = sendNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    pollRoot.recycleIfLegacy()
                    if (sentClicked) break
                } else {
                    if (res.foundDisabledCandidate) disabledSeen = true
                    pollRoot.recycleIfLegacy()
                }
            }
            delay(100L)
        }

        // Tier 4 fallback: Manual calibrated Send button gesture tap
        if (!sentClicked && calibration != null) {
            when (gestureExecutor.tapNormalized(service, calibration.sendNormX, calibration.sendNormY, checkImeOcclusion = true)) {
                GestureTapResult.Completed -> sentClicked = true
                GestureTapResult.ImeOccluded -> {
                    restoreClipBestEffort(savedClip, usedPasteFallback && clipboardRestoreEnabled)
                    return StepSendResult.Paused(PauseReason.IME_OCCLUDING_TARGET)
                }
                GestureTapResult.OwnOverlayOccluded -> {
                    restoreClipBestEffort(savedClip, usedPasteFallback && clipboardRestoreEnabled)
                    return StepSendResult.Paused(PauseReason.OWN_OVERLAY_OCCLUDING_TARGET)
                }
                GestureTapResult.Cancelled -> {
                    restoreClipBestEffort(savedClip, usedPasteFallback && clipboardRestoreEnabled)
                    return StepSendResult.Failed(AutomationError.GESTURE_CANCELLED)
                }
            }
        }

        if (!sentClicked) {
            restoreClipBestEffort(savedClip, usedPasteFallback && clipboardRestoreEnabled)
            return if (disabledSeen) {
                StepSendResult.Paused(PauseReason.SLOW_MODE_OR_DISABLED)
            } else {
                StepSendResult.Failed(AutomationError.SEND_BUTTON_NOT_FOUND)
            }
        }

        // Poll input clear every 150ms up to 1200ms (anti-duplicate check)
        var cleared = pollInputCleared(service, targetPackage, profile, displaySize.y, messageText)

        // Retry Send click AT MOST 1x after 800ms ONLY if text remains (NEVER re-paste!)
        if (!cleared) {
            delay(800L)
            val retryRoot = windowSelector.getActiveApplicationRoot(service, targetPackage)
            if (retryRoot != null) {
                val res = nodeDiscovery.findSendNode(retryRoot, profile, inputRect, density)
                val retryClicked = res.node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                retryRoot.recycleIfLegacy()
                if (!retryClicked && calibration != null) {
                    gestureExecutor.tapNormalized(service, calibration.sendNormX, calibration.sendNormY, checkImeOcclusion = true)
                }
            }
            cleared = pollInputCleared(service, targetPackage, profile, displaySize.y, messageText)
        }

        restoreClipBestEffort(savedClip, usedPasteFallback && clipboardRestoreEnabled)

        return if (cleared) {
            StepSendResult.Success
        } else {
            StepSendResult.Paused(PauseReason.SEND_NOT_CLEARED)
        }
    }

    private suspend fun injectViaSetText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) return false
        delay(80L)
        node.refresh()
        val live = node.text?.toString().orEmpty()
        return isExpectedTextPresent(live, text)
    }

    private sealed class ClipboardInjectResult {
        data class Success(val previousClip: ClipData?) : ClipboardInjectResult()
        data class Denied(val reason: String) : ClipboardInjectResult()
        data object Failed : ClipboardInjectResult()
    }

    private suspend fun injectViaClipboardPaste(
        node: AccessibilityNodeInfo,
        text: String,
        shouldSnapshot: Boolean
    ): ClipboardInjectResult {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return ClipboardInjectResult.Failed

        // On API 29+, primaryClip silently returns null in background; never overwrite with null.
        val previousClip: ClipData? = if (shouldSnapshot) {
            runCatching { clipboard.primaryClip }.getOrNull()
        } else null

        val clip = ClipData.newPlainText("QueueSend", text).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }

        try {
            clipboard.setPrimaryClip(clip)
        } catch (se: SecurityException) {
            return ClipboardInjectResult.Denied(se.message ?: "Clipboard access denied")
        }

        delay(60L)
        val pasted = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        if (!pasted) return ClipboardInjectResult.Failed
        delay(120L)
        node.refresh()
        val live = node.text?.toString().orEmpty()
        return if (isExpectedTextPresent(live, text)) {
            ClipboardInjectResult.Success(previousClip)
        } else {
            ClipboardInjectResult.Failed
        }
    }

    private suspend fun restoreClipBestEffort(previousClip: ClipData?, enabled: Boolean) {
        if (!enabled || previousClip == null) return
        delay(350L)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        runCatching { clipboard.setPrimaryClip(previousClip) }
    }

    private suspend fun pollInputCleared(
        service: android.accessibilityservice.AccessibilityService,
        targetPackage: String,
        profile: com.personal.queuesend.domain.model.AppTargetProfile,
        screenHeightPx: Int,
        expectedText: String
    ): Boolean {
        val deadline = System.currentTimeMillis() + 1200L
        while (System.currentTimeMillis() <= deadline) {
            val root = windowSelector.getActiveApplicationRoot(service, targetPackage)
            if (root != null) {
                val input = nodeDiscovery.findInputNode(root, profile, screenHeightPx)
                val liveText = input?.text?.toString().orEmpty()
                val hintText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    input?.hintText?.toString().orEmpty()
                } else ""
                root.recycleIfLegacy()
                if (input == null || liveText.isBlank() || (hintText.isNotEmpty() && liveText == hintText) || !isExpectedTextPresent(liveText, expectedText)) {
                    return true
                }
            }
            delay(150L)
        }
        return false
    }

    private fun isExpectedTextPresent(liveText: String, expectedText: String): Boolean {
        if (liveText.isBlank()) return false
        val needle = expectedText.trim()
        if (needle.isEmpty()) return false
        return liveText.contains(needle.take(minOf(needle.length, 16)))
    }
}

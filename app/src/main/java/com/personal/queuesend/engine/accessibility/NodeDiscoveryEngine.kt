package com.personal.queuesend.engine.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.personal.queuesend.data.profiles.TargetAppProfileRegistry
import com.personal.queuesend.domain.model.AppTargetProfile
import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton

data class SendNodeSearchResult(
    val node: AccessibilityNodeInfo?,
    val foundDisabledCandidate: Boolean = false
)

@Singleton
class NodeDiscoveryEngine @Inject constructor() {

    fun findInputNode(
        root: AccessibilityNodeInfo,
        profile: AppTargetProfile,
        screenHeightPx: Int
    ): AccessibilityNodeInfo? {
        // Tier 1: View ID or Compose testTag BFS scan
        for (id in profile.inputViewIds) {
            val found = findByViewIdOrTag(root, id) { node ->
                node.isEditable || node.className?.toString()?.contains("EditText", ignoreCase = true) == true
            }
            if (found != null) return found
            // Also accept exact match without strict class filter if visible
            val exact = findByViewIdOrTag(root, id) { node ->
                node.isVisibleToUser && !node.isPassword
            }
            if (exact != null) return exact
        }

        // Tier 3: Generic spatial heuristic (bottom 55%, visible, editable, non-password)
        val candidates = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()
        bfsWalk(root) { node ->
            if (node.isVisibleToUser && node.isEditable && !node.isPassword) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!rect.isEmpty && rect.bottom >= (screenHeightPx * 0.45f)) {
                    candidates.add(node to rect)
                }
            }
            false // continue walking
        }

        return candidates
            .sortedWith(compareByDescending<Pair<AccessibilityNodeInfo, Rect>> { it.first.isFocused }
                .thenByDescending { it.second.bottom })
            .firstOrNull()?.first
    }

    fun findSendNode(
        root: AccessibilityNodeInfo,
        profile: AppTargetProfile,
        inputRect: Rect?,
        density: Float
    ): SendNodeSearchResult {
        var foundDisabled = false

        // Tier 1: Profile View ID or Compose testTag BFS scan
        for (id in profile.sendViewIds) {
            val node = findByViewIdOrTag(root, id) { it.isVisibleToUser }
            if (node != null) {
                val target = nearestClickableAncestor(node) ?: node
                if (isBlockedNegativeNode(node) || isBlockedNegativeNode(target)) {
                    continue
                }
                if (target.isEnabled && target.isClickable) {
                    return SendNodeSearchResult(target, false)
                }
                if (!target.isEnabled) {
                    foundDisabled = true
                }
            }
        }

        // Tier 2: Semantic English + Bengali positive label match with negative blocklist
        var semanticMatch: AccessibilityNodeInfo? = null
        bfsWalk(root) { node ->
            if (!node.isVisibleToUser) return@bfsWalk false
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val combined = "$desc $text".trim()
            if (combined.isEmpty()) return@bfsWalk false

            val isNegative = TargetAppProfileRegistry.NEGATIVE_SEND_BLOCKLIST.any { bad ->
                combined.contains(bad)
            }
            if (isNegative) return@bfsWalk false

            val isPositive = TargetAppProfileRegistry.POSITIVE_SEND_LABELS.any { good ->
                desc == good || text == good || desc.startsWith("$good ") || text.startsWith("$good ")
            }
            if (isPositive) {
                val clickable = nearestClickableAncestor(node)
                if (clickable != null && !isBlockedNegativeNode(clickable)) {
                    if (clickable.isEnabled) {
                        semanticMatch = clickable
                        return@bfsWalk true
                    } else {
                        foundDisabled = true
                    }
                }
            }
            false
        }
        if (semanticMatch != null) {
            return SendNodeSearchResult(semanticMatch, false)
        }

        // Tier 3: Generic spatial heuristic right of the input box
        if (inputRect != null && !inputRect.isEmpty) {
            val verticalTolPx = (40f * density).toInt()
            val horizontalOverlapPx = (24f * density).toInt()
            val spatialCandidates = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()

            bfsWalk(root) { node ->
                if (!node.isVisibleToUser || !node.isClickable || !node.isEnabled) return@bfsWalk false
                if (node.isEditable) return@bfsWalk false
                if (isBlockedNegativeNode(node)) return@bfsWalk false
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.isEmpty) return@bfsWalk false
                val verticallyAligned = kotlin.math.abs(rect.centerY() - inputRect.centerY()) <= verticalTolPx
                val rightOfInput = rect.left >= (inputRect.right - horizontalOverlapPx)
                val reasonableSize = rect.width() <= (110f * density).toInt() && rect.height() <= (110f * density).toInt()
                if (verticallyAligned && rightOfInput && reasonableSize) {
                    spatialCandidates.add(node to rect)
                }
                false
            }

            val best = spatialCandidates.maxByOrNull { it.second.right }?.first
            if (best != null) {
                return SendNodeSearchResult(best, false)
            }
        }

        return SendNodeSearchResult(null, foundDisabled)
    }

    fun snapshotChatTitle(
        root: AccessibilityNodeInfo,
        profile: AppTargetProfile,
        screenHeightPx: Int
    ): String? {
        if (profile.isSandbox) return null

        // Try known view IDs first
        for (id in profile.chatTitleViewIds) {
            val node = findByViewIdOrTag(root, id) { it.isVisibleToUser && !it.text.isNullOrBlank() }
            if (node != null) {
                return node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            }
        }

        // Fallback: top-bar TextView (top 14% of screen)
        val topLimit = (screenHeightPx * 0.14f).toInt()
        val titles = mutableListOf<Pair<String, Rect>>()
        bfsWalk(root) { node ->
            if (!node.isVisibleToUser || node.isEditable) return@bfsWalk false
            val className = node.className?.toString().orEmpty()
            if (!className.contains("TextView")) return@bfsWalk false
            val text = node.text?.toString()?.trim().orEmpty()
            if (text.length < 2 || text.length > 60) return@bfsWalk false
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty && rect.top in 0..topLimit && rect.height() in 16..200) {
                titles.add(text to rect)
            }
            false
        }
        return titles.minByOrNull { it.second.top }?.first
    }

    /**
     * Checks both findAccessibilityNodeInfosByViewId AND falls back to BFS scan matching bare
     * Compose testTagsAsResourceId strings or ":id/<shortId>" suffixes.
     */
    private fun findByViewIdOrTag(
        root: AccessibilityNodeInfo,
        id: String,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        val shortId = id.substringAfter(":id/", id)

        // Standard Android View lookup when ID is qualified
        if (id.contains(":id/")) {
            val direct = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull().orEmpty()
            for (node in direct) {
                if (predicate(node)) return node
            }
        }

        // BFS scan for Compose bare testTag or obfuscated package prefix
        var match: AccessibilityNodeInfo? = null
        bfsWalk(root) { node ->
            val resId = node.viewIdResourceName ?: return@bfsWalk false
            if ((resId == id || resId == shortId || resId.endsWith(":id/$shortId")) && predicate(node)) {
                match = node
                true
            } else {
                false
            }
        }
        return match
    }

    private fun isBlockedNegativeNode(node: AccessibilityNodeInfo): Boolean {
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val resId = node.viewIdResourceName?.lowercase().orEmpty()
        if (desc.isEmpty() && text.isEmpty() && resId.isEmpty()) return false
        return TargetAppProfileRegistry.NEGATIVE_SEND_BLOCKLIST.any { bad ->
            desc.contains(bad) || text.contains(bad) || resId.contains(bad)
        }
    }

    private fun nearestClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 4) {
            if (cur.isClickable) return cur
            cur = runCatching { cur?.parent }.getOrNull()
            hops++
        }
        return null
    }

    private fun bfsWalk(root: AccessibilityNodeInfo, visitor: (AccessibilityNodeInfo) -> Boolean) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        val maxNodes = 400
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            if (visitor(node)) return
            val count = node.childCount
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) {
                    queue.add(child)
                }
            }
        }
    }
}

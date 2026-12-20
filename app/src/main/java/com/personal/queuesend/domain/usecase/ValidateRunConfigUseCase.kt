package com.personal.queuesend.domain.usecase

import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.UserPreferences
import javax.inject.Inject

data class RunValidationResult(
    val activeMessageCount: Int,
    val totalPlannedSends: Int,
    val effectiveSendsAfterCap: Int,
    val estimatedDurationMs: Long,
    val requiresCautionBadge: Boolean,
    val requiresHighCountConfirm: Boolean,
    val exceedsHardCap: Boolean,
    val smsUnicodeSegmentWarning: Boolean,
    val maxSmsSegments: Int,
    val isValid: Boolean
)

class ValidateRunConfigUseCase @Inject constructor() {

    operator fun invoke(
        preset: MessagePreset,
        prefs: UserPreferences,
        isSmsTarget: Boolean,
        isSandbox: Boolean
    ): RunValidationResult {
        val active = preset.messages.filter { it.isEnabled && it.text.isNotBlank() }
        val repeat = preset.repeatCount.coerceAtLeast(0)
        val totalPlanned = when (preset.loopMode) {
            LoopMode.FULL_SEQUENCE -> active.size * repeat
            LoopMode.PER_MESSAGE -> active.sumOf { (it.perMessageRepeat ?: repeat).coerceAtLeast(0) }
        }
        val capped = totalPlanned.coerceAtMost(prefs.sessionHardCap)
        val floor = if (isSandbox) ComputeDelayUseCase.SANDBOX_FLOOR_MS else prefs.minDelayFloorMs
        val effectiveDelay = preset.delayMs.coerceAtLeast(floor)
        val perSendOverheadMs = 700L
        val breatherCount = if (prefs.cooldownEveryN > 0 && capped > 1) {
            (capped - 1) / prefs.cooldownEveryN
        } else 0
        val estimatedMs = if (capped <= 0) 0L else {
            (capped - 1) * (effectiveDelay + perSendOverheadMs) + (breatherCount * prefs.cooldownDurationMs) + perSendOverheadMs
        }

        val hasNonGsm = isSmsTarget && active.any { containsNonGsm7Char(it.text) }
        val maxSegments = if (isSmsTarget && active.isNotEmpty()) {
            active.maxOf { estimateSmsSegments(it.text) }
        } else 0

        return RunValidationResult(
            activeMessageCount = active.size,
            totalPlannedSends = totalPlanned,
            effectiveSendsAfterCap = capped,
            estimatedDurationMs = estimatedMs,
            requiresCautionBadge = !isSandbox && totalPlanned > CAUTION_THRESHOLD,
            requiresHighCountConfirm = !isSandbox && totalPlanned > prefs.highCountConfirmThreshold,
            exceedsHardCap = totalPlanned > prefs.sessionHardCap,
            smsUnicodeSegmentWarning = hasNonGsm,
            maxSmsSegments = maxSegments,
            isValid = active.isNotEmpty() && repeat > 0
        )
    }

    fun containsNonGsm7Char(text: String): Boolean {
        return text.any { ch -> ch !in GSM7_BASIC_CHARS }
    }

    fun estimateSmsSegments(text: String): Int {
        if (text.isEmpty()) return 0
        val isUnicode = containsNonGsm7Char(text)
        val len = text.length
        return if (isUnicode) {
            if (len <= 70) 1 else (len + 66) / 67
        } else {
            if (len <= 160) 1 else (len + 152) / 153
        }
    }

    companion object {
        const val CAUTION_THRESHOLD = 30
        private val GSM7_BASIC_CHARS: Set<Char> = buildSet {
            for (c in 'a'..'z') add(c)
            for (c in 'A'..'Z') add(c)
            for (c in '0'..'9') add(c)
            "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./:;<=>?¡ÄÖÑÜ§¿äöñüà"
                .forEach { add(it) }
        }
    }
}

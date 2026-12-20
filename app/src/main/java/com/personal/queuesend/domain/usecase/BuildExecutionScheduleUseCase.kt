package com.personal.queuesend.domain.usecase

import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.SendStep
import javax.inject.Inject

class BuildExecutionScheduleUseCase @Inject constructor() {

    operator fun invoke(
        preset: MessagePreset,
        sessionHardCap: Int,
        cooldownEveryN: Int = 0,
        cooldownDurationMs: Long = 15_000L
    ): List<SendStep> {
        val activeMessages = preset.messages
            .sortedBy { it.orderIndex }
            .filter { it.isEnabled && it.text.isNotBlank() }

        if (activeMessages.isEmpty() || preset.repeatCount <= 0 || sessionHardCap <= 0) {
            return emptyList()
        }

        val totalMsgs = activeMessages.size
        val repeat = preset.repeatCount.coerceAtLeast(1)
        val raw = mutableListOf<Pair<Int, String>>()

        when (preset.loopMode) {
            LoopMode.FULL_SEQUENCE -> {
                for (round in 0 until repeat) {
                    for (idx in activeMessages.indices) {
                        raw.add(idx to activeMessages[idx].text)
                        if (raw.size >= sessionHardCap) break
                    }
                    if (raw.size >= sessionHardCap) break
                }
            }
            LoopMode.PER_MESSAGE -> {
                for (idx in activeMessages.indices) {
                    val count = (activeMessages[idx].perMessageRepeat ?: repeat).coerceAtLeast(1)
                    for (r in 0 until count) {
                        raw.add(idx to activeMessages[idx].text)
                        if (raw.size >= sessionHardCap) break
                    }
                    if (raw.size >= sessionHardCap) break
                }
            }
        }

        return raw.mapIndexed { stepIdx, (msgIdx, text) ->
            val sentSoFar = stepIdx + 1
            val isLast = stepIdx == raw.lastIndex
            val breather = if (!isLast && cooldownEveryN > 0 && sentSoFar % cooldownEveryN == 0) {
                cooldownDurationMs.coerceAtLeast(0L)
            } else {
                0L
            }
            SendStep(
                stepIndex = stepIdx,
                messageIndex = msgIdx,
                totalMessagesInQueue = totalMsgs,
                text = text,
                breatherAfterMs = breather
            )
        }
    }
}

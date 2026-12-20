package com.personal.queuesend.domain.usecase

import javax.inject.Inject
import kotlin.math.roundToLong
import kotlin.random.Random

class ComputeDelayUseCase(
    private val random: Random
) {
    @Inject
    constructor() : this(Random.Default)

    fun effectiveFloorMs(isSandbox: Boolean, configuredFloorMs: Long): Long {
        return if (isSandbox) SANDBOX_FLOOR_MS else configuredFloorMs.coerceAtLeast(EXTERNAL_ABSOLUTE_MIN_MS)
    }

    fun computeDelayMs(
        baseDelayMs: Long,
        jitterEnabled: Boolean,
        jitterPercent: Int,
        isSandbox: Boolean,
        configuredFloorMs: Long
    ): Long {
        val floor = effectiveFloorMs(isSandbox, configuredFloorMs)
        val clampedBase = baseDelayMs.coerceAtLeast(floor)
        if (!jitterEnabled || jitterPercent <= 0) {
            return clampedBase
        }
        val pct = jitterPercent.coerceIn(0, 50)
        val delta = (clampedBase * pct / 100.0).roundToLong()
        if (delta <= 0L) return clampedBase
        val jitterOffset = random.nextLong(-delta, delta + 1L)
        return (clampedBase + jitterOffset).coerceAtLeast(floor)
    }

    fun computeDelayRangeMs(
        baseDelayMs: Long,
        jitterEnabled: Boolean,
        jitterPercent: Int,
        isSandbox: Boolean,
        configuredFloorMs: Long
    ): LongRange {
        val floor = effectiveFloorMs(isSandbox, configuredFloorMs)
        val clampedBase = baseDelayMs.coerceAtLeast(floor)
        if (!jitterEnabled || jitterPercent <= 0) {
            return clampedBase..clampedBase
        }
        val delta = (clampedBase * jitterPercent.coerceIn(0, 50) / 100.0).roundToLong()
        val low = (clampedBase - delta).coerceAtLeast(floor)
        val high = clampedBase + delta
        return low..high
    }

    fun computePreSendSettleMs(): Long {
        return random.nextLong(PRE_SEND_SETTLE_MIN_MS, PRE_SEND_SETTLE_MAX_MS + 1L)
    }

    companion object {
        const val SANDBOX_FLOOR_MS = 500L
        const val EXTERNAL_ABSOLUTE_MIN_MS = 1000L
        const val PRE_SEND_SETTLE_MIN_MS = 250L
        const val PRE_SEND_SETTLE_MAX_MS = 500L
    }
}

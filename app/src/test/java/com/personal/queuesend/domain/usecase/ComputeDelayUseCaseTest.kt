package com.personal.queuesend.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ComputeDelayUseCaseTest {

    @Test
    fun externalDelayNeverDropsBelowConfiguredFloorUnderNegativeJitter() {
        val uc = ComputeDelayUseCase(Random(42))
        repeat(200) {
            val delay = uc.computeDelayMs(
                baseDelayMs = 1500L,
                jitterEnabled = true,
                jitterPercent = 50,
                isSandbox = false,
                configuredFloorMs = 1500L
            )
            assertTrue("Expected delay >= 1500 but got $delay", delay >= 1500L)
            assertTrue("Expected delay <= 2250 but got $delay", delay <= 2250L)
        }
    }

    @Test
    fun sandboxAllowsHalfSecondFloor() {
        val uc = ComputeDelayUseCase(Random(7))
        val d = uc.computeDelayMs(
            baseDelayMs = 500L,
            jitterEnabled = false,
            jitterPercent = 0,
            isSandbox = true,
            configuredFloorMs = 1500L
        )
        assertEquals(500L, d)
    }

    @Test
    fun jitterStaysWithinComputedRange() {
        val uc = ComputeDelayUseCase(Random(123))
        val range = uc.computeDelayRangeMs(
            baseDelayMs = 2000L,
            jitterEnabled = true,
            jitterPercent = 25,
            isSandbox = false,
            configuredFloorMs = 1500L
        )
        assertEquals(1500L..2500L, range)
        repeat(200) {
            val actual = uc.computeDelayMs(2000L, true, 25, false, 1500L)
            assertTrue(actual in range)
        }
    }

    @Test
    fun preSendSettleStaysWithinHumanWindow() {
        val uc = ComputeDelayUseCase(Random(99))
        repeat(100) {
            val settle = uc.computePreSendSettleMs()
            assertTrue(settle in 250L..500L)
        }
    }
}

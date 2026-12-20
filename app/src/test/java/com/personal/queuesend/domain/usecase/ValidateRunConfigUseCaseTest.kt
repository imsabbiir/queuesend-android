package com.personal.queuesend.domain.usecase

import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.QueueMessage
import com.personal.queuesend.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateRunConfigUseCaseTest {

    private val uc = ValidateRunConfigUseCase()
    private val defaultPrefs = UserPreferences()

    @Test
    fun flagsCautionConfirmAndHardCap() {
        val preset = MessagePreset(
            name = "Big",
            targetPackage = "com.whatsapp",
            loopMode = LoopMode.FULL_SEQUENCE,
            repeatCount = 60,
            delayMs = 2000L,
            messages = listOf(
                QueueMessage(orderIndex = 0, text = "1"),
                QueueMessage(orderIndex = 1, text = "2"),
                QueueMessage(orderIndex = 2, text = "3"),
                QueueMessage(orderIndex = 3, text = "4")
            )
        )
        val res = uc(preset, defaultPrefs, isSmsTarget = false, isSandbox = false)
        assertEquals(240, res.totalPlannedSends)
        assertEquals(200, res.effectiveSendsAfterCap)
        assertTrue(res.requiresCautionBadge)
        assertTrue(res.requiresHighCountConfirm)
        assertTrue(res.exceedsHardCap)
        assertFalse(res.smsUnicodeSegmentWarning)
    }

    @Test
    fun detectsBengaliSmsUnicodeSegmentWarning() {
        val preset = MessagePreset(
            name = "SMS BN",
            targetPackage = "com.google.android.apps.messaging",
            loopMode = LoopMode.FULL_SEQUENCE,
            repeatCount = 2,
            messages = listOf(QueueMessage(orderIndex = 0, text = "কেমন আছেন ভাই? আজকে দেখা হবে!"))
        )
        val res = uc(preset, defaultPrefs, isSmsTarget = true, isSandbox = false)
        assertTrue(res.smsUnicodeSegmentWarning)
        assertEquals(1, res.maxSmsSegments)
        assertEquals(2, uc.estimateSmsSegments("ক".repeat(71)))
    }

    @Test
    fun gsm7EnglishSmsDoesNotTriggerUnicodeWarning() {
        val preset = MessagePreset(
            name = "SMS EN",
            targetPackage = "com.google.android.apps.messaging",
            loopMode = LoopMode.FULL_SEQUENCE,
            repeatCount = 3,
            messages = listOf(QueueMessage(orderIndex = 0, text = "Hello! Meeting at 5 PM."))
        )
        val res = uc(preset, defaultPrefs, isSmsTarget = true, isSandbox = false)
        assertFalse(res.smsUnicodeSegmentWarning)
        assertEquals(1, res.maxSmsSegments)
    }
}

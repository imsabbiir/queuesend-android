package com.personal.queuesend.domain.usecase

import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.QueueMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildExecutionScheduleUseCaseTest {

    private val useCase = BuildExecutionScheduleUseCase()

    @Test
    fun singleMessageRepeatProducesExactCount() {
        val preset = MessagePreset(
            name = "Single",
            targetPackage = "com.whatsapp",
            loopMode = LoopMode.FULL_SEQUENCE,
            repeatCount = 5,
            messages = listOf(QueueMessage(orderIndex = 0, text = "Assalamu Alaikum! কেমন আছেন?"))
        )
        val steps = useCase(preset, sessionHardCap = 200)
        assertEquals(5, steps.size)
        assertTrue(steps.all { it.text == "Assalamu Alaikum! কেমন আছেন?" && it.totalMessagesInQueue == 1 })
    }

    @Test
    fun fullSequenceLoopsABCABC() {
        val preset = MessagePreset(
            name = "Serial",
            targetPackage = "com.whatsapp",
            loopMode = LoopMode.FULL_SEQUENCE,
            repeatCount = 2,
            messages = listOf(
                QueueMessage(orderIndex = 0, text = "A"),
                QueueMessage(orderIndex = 1, text = "B ✅"),
                QueueMessage(orderIndex = 2, text = "যুক্তবর্ণ\nline2")
            )
        )
        val steps = useCase(preset, sessionHardCap = 200)
        assertEquals(listOf("A", "B ✅", "যুক্তবর্ণ\nline2", "A", "B ✅", "যুক্তবর্ণ\nline2"), steps.map { it.text })
        assertEquals(listOf(0, 1, 2, 0, 1, 2), steps.map { it.messageIndex })
    }

    @Test
    fun perMessageLoopsAABBB() {
        val preset = MessagePreset(
            name = "PerMsg",
            targetPackage = "com.facebook.orca",
            loopMode = LoopMode.PER_MESSAGE,
            repeatCount = 3,
            messages = listOf(
                QueueMessage(orderIndex = 0, text = "A"),
                QueueMessage(orderIndex = 1, text = "B")
            )
        )
        val steps = useCase(preset, sessionHardCap = 200)
        assertEquals(listOf("A", "A", "A", "B", "B", "B"), steps.map { it.text })
        assertEquals(listOf(0, 0, 0, 1, 1, 1), steps.map { it.messageIndex })
    }

    @Test
    fun filtersBlankAndDisabledAndRespectsHardCap() {
        val preset = MessagePreset(
            name = "Filtered",
            targetPackage = null,
            loopMode = LoopMode.FULL_SEQUENCE,
            repeatCount = 10,
            messages = listOf(
                QueueMessage(orderIndex = 0, text = "   "),
                QueueMessage(orderIndex = 1, text = "X", isEnabled = false),
                QueueMessage(orderIndex = 2, text = "Valid1"),
                QueueMessage(orderIndex = 3, text = "Valid2")
            )
        )
        val steps = useCase(preset, sessionHardCap = 5)
        assertEquals(5, steps.size)
        assertEquals(listOf("Valid1", "Valid2", "Valid1", "Valid2", "Valid1"), steps.map { it.text })
    }

    @Test
    fun breatherCooldownAttachesAtExactIntervalAndNotOnLastStep() {
        val preset = MessagePreset(
            name = "Cooldown",
            targetPackage = "com.whatsapp",
            loopMode = LoopMode.FULL_SEQUENCE,
            repeatCount = 6,
            messages = listOf(QueueMessage(orderIndex = 0, text = "Ping"))
        )
        val steps = useCase(preset, sessionHardCap = 200, cooldownEveryN = 3, cooldownDurationMs = 15_000L)
        assertEquals(0L, steps[0].breatherAfterMs)
        assertEquals(0L, steps[1].breatherAfterMs)
        assertEquals(15_000L, steps[2].breatherAfterMs)
        assertEquals(0L, steps[3].breatherAfterMs)
        assertEquals(0L, steps[4].breatherAfterMs)
        assertEquals(0L, steps[5].breatherAfterMs) // last step never gets trailing breather
    }
}

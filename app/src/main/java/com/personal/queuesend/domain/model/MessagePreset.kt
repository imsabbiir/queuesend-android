package com.personal.queuesend.domain.model

data class QueueMessage(
    val id: Long = 0L,
    val presetId: Long = 0L,
    val orderIndex: Int,
    val text: String,
    val perMessageRepeat: Int? = null,
    val isEnabled: Boolean = true
)

data class MessagePreset(
    val id: Long = 0L,
    val name: String,
    val targetPackage: String?,
    val loopMode: LoopMode = LoopMode.FULL_SEQUENCE,
    val repeatCount: Int = 5,
    val delayMs: Long = 2500L,
    val jitterEnabled: Boolean = true,
    val jitterPercent: Int = 25,
    val messages: List<QueueMessage> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

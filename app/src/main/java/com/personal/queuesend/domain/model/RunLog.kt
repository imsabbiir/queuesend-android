package com.personal.queuesend.domain.model

data class RunLog(
    val id: Long = 0L,
    val presetId: Long?,
    val targetPackage: String,
    val startedAt: Long,
    val endedAt: Long,
    val sentCount: Int,
    val plannedCount: Int,
    val terminalState: String,
    val errorDetail: String? = null
)

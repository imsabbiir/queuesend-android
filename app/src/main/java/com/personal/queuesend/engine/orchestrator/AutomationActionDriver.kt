package com.personal.queuesend.engine.orchestrator

import com.personal.queuesend.domain.model.AppCalibration
import com.personal.queuesend.domain.model.AutomationError
import com.personal.queuesend.domain.model.PauseReason

sealed class StepSendResult {
    data object Success : StepSendResult()
    data class Paused(val reason: PauseReason, val detail: String? = null) : StepSendResult()
    data class Failed(val error: AutomationError, val detail: String? = null) : StepSendResult()
}

interface AutomationActionDriver {
    fun isConnected(): Boolean
    fun getForegroundPackage(): String?
    fun snapshotChatHeader(packageName: String): String?
    suspend fun sendMessage(
        targetPackage: String,
        messageText: String,
        calibration: AppCalibration?,
        clipboardRestoreEnabled: Boolean,
        preSendSettleMs: Long
    ): StepSendResult
}

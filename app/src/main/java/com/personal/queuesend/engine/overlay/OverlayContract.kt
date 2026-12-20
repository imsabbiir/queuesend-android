package com.personal.queuesend.engine.overlay

import com.personal.queuesend.domain.model.AutomationError
import com.personal.queuesend.domain.model.AutomationStatus
import com.personal.queuesend.domain.model.PauseReason
import com.personal.queuesend.domain.model.StopReason

enum class OverlayMode {
    PILL,
    BUBBLE,
    CALIBRATING_INPUT,
    CALIBRATING_SEND,
    CALIBRATING_PASSTHROUGH
}

data class OverlayUiState(
    val status: AutomationStatus = AutomationStatus.IDLE,
    val overlayMode: OverlayMode = OverlayMode.PILL,
    val presetName: String = "",
    val targetPackage: String? = null,
    val targetDisplayName: String = "Active App",
    val lockedPackage: String? = null,
    val isSandbox: Boolean = false,
    val sentCount: Int = 0,
    val totalCount: Int = 0,
    val currentMsgIndex: Int = 0,
    val queueSize: Int = 0,
    val nextDelayRemainingMs: Long = 0L,
    val currentStepDelayTotalMs: Long = 0L,
    val runDurationMs: Long = 0L,
    val pauseReason: PauseReason? = null,
    val stopReason: StopReason? = null,
    val error: AutomationError? = null,
    val errorDetail: String? = null,
    val isMinimized: Boolean = false,
    val opacity: Float = 0.92f,
    val hapticFeedback: Boolean = true,
    val calibrationPackage: String? = null,
    val calibrationTargetName: String = "",
    val calibrationInputNormX: Float? = null,
    val calibrationInputNormY: Float? = null,
    val calibrationSendNormX: Float = 0.90f,
    val calibrationSendNormY: Float = 0.56f,
    val calibrationStepReturnMode: OverlayMode = OverlayMode.CALIBRATING_SEND
)

sealed interface OverlayCommand {
    data object Play : OverlayCommand
    data object Pause : OverlayCommand
    data object Resume : OverlayCommand
    data object Stop : OverlayCommand
    data object Restart : OverlayCommand
    data object Retry : OverlayCommand
    data object DismissOverlay : OverlayCommand
    data object ToggleMinimize : OverlayCommand
    data class EnterCalibration(val packageName: String) : OverlayCommand
    data class LockCalibrationInput(val normX: Float, val normY: Float) : OverlayCommand
    data object BackToCalibrationInput : OverlayCommand
    data class SetCalibrationPassThrough(val enabled: Boolean) : OverlayCommand
    data class SaveCalibration(
        val packageName: String,
        val orientation: Int,
        val inputNormX: Float?,
        val inputNormY: Float?,
        val sendNormX: Float,
        val sendNormY: Float,
        val imeWasVisible: Boolean
    ) : OverlayCommand
    data object CancelCalibration : OverlayCommand
    data class ReturnToTargetApp(val packageName: String) : OverlayCommand
}

package com.personal.queuesend.domain.model

enum class AutomationStatus {
    IDLE,
    RUNNING,
    PAUSED,
    STOPPED,
    COMPLETED,
    ERROR
}

enum class PauseReason(val label: String) {
    USER_PAUSED("Paused by user"),
    APP_SWITCHED("Left target app (auto-paused)"),
    CHAT_CHANGED("Active chat changed (auto-paused)"),
    SCREEN_OFF("Screen turned off (auto-paused)"),
    IME_OCCLUDING_TARGET("Keyboard covering calibrated Send button"),
    OWN_OVERLAY_OCCLUDING_TARGET("Overlay pill covering target button"),
    TARGET_APP_UNRESPONSIVE("Target app closed or unresponsive"),
    SLOW_MODE_OR_DISABLED("Send button disabled (Slow Mode?)"),
    SEND_NOT_CLEARED("Message didn't clear — check network"),
    LEFT_DM_SCREEN("Left DM composer screen")
}

enum class StopReason(val label: String) {
    USER_STOPPED("Stopped"),
    VOLUME_KEY_EMERGENCY("Emergency stop (Volume-Down)"),
    NOTIFICATION_STOP("Stopped from notification"),
    OVERLAY_DISMISSED("Overlay closed")
}

enum class AutomationError(val label: String) {
    ACCESSIBILITY_DISCONNECTED("Accessibility service disconnected"),
    INPUT_NOT_FOUND("Message input box not found"),
    SEND_BUTTON_NOT_FOUND("Send button not found"),
    INJECTION_FAILED("Could not insert message text"),
    GESTURE_CANCELLED("Screen tap gesture cancelled"),
    CLIPBOARD_DENIED("Clipboard paste blocked by device"),
    EMPTY_QUEUE("No enabled messages in queue")
}

data class SendStep(
    val stepIndex: Int,
    val messageIndex: Int,
    val totalMessagesInQueue: Int,
    val text: String,
    val breatherAfterMs: Long = 0L
)

data class AutomationRuntimeState(
    val status: AutomationStatus = AutomationStatus.IDLE,
    val activePresetId: Long? = null,
    val activePresetName: String = "",
    val targetPackage: String? = null,
    val lockedPackage: String? = null,
    val lockedChatAnchor: String? = null,
    val isSandbox: Boolean = false,
    val sentCount: Int = 0,
    val totalCount: Int = 0,
    val currentStepIndex: Int = 0,
    val currentMsgIndex: Int = 0,
    val queueSize: Int = 0,
    val nextDelayRemainingMs: Long = 0L,
    val currentStepDelayTotalMs: Long = 0L,
    val runDurationMs: Long = 0L,
    val pauseReason: PauseReason? = null,
    val stopReason: StopReason? = null,
    val error: AutomationError? = null,
    val errorDetail: String? = null
)

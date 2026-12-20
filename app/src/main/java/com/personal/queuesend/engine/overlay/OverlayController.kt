package com.personal.queuesend.engine.overlay

import android.content.Context
import android.content.Intent
import com.personal.queuesend.data.profiles.TargetAppProfileRegistry
import com.personal.queuesend.domain.model.AppCalibration
import com.personal.queuesend.domain.model.StopReason
import com.personal.queuesend.domain.repository.CalibrationRepository
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.engine.accessibility.AccessibilityServiceBridge
import com.personal.queuesend.engine.accessibility.WindowSelector
import com.personal.queuesend.engine.orchestrator.AutomationOrchestrator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OverlayController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val orchestrator: AutomationOrchestrator,
    private val calibrationRepository: CalibrationRepository,
    private val preferencesRepository: PreferencesRepository,
    private val profileRegistry: TargetAppProfileRegistry,
    private val bridge: AccessibilityServiceBridge,
    private val windowSelector: WindowSelector
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _overlayUiExtras = MutableStateFlow(Extras())
    private val _uiState = MutableStateFlow(OverlayUiState())
    val uiState: StateFlow<OverlayUiState> = _uiState.asStateFlow()

    var onDismissRequested: (() -> Unit)? = null
    var onOverlayModeChanged: ((OverlayMode) -> Unit)? = null

    private data class Extras(
        val overlayMode: OverlayMode = OverlayMode.PILL,
        val isMinimized: Boolean = false,
        val calibrationPackage: String? = null,
        val calibrationInputNormX: Float? = null,
        val calibrationInputNormY: Float? = null,
        val calibrationSendNormX: Float = 0.88f,
        val calibrationSendNormY: Float = 0.56f,
        val calibrationReturnMode: OverlayMode = OverlayMode.CALIBRATING_SEND
    )

    init {
        scope.launch {
            combine(
                orchestrator.state,
                preferencesRepository.preferences,
                _overlayUiExtras
            ) { runtime, prefs, extras ->
                val targetPkg = runtime.lockedPackage ?: runtime.targetPackage
                val calibPkg = extras.calibrationPackage ?: targetPkg
                OverlayUiState(
                    status = runtime.status,
                    overlayMode = extras.overlayMode,
                    presetName = runtime.activePresetName,
                    targetPackage = runtime.targetPackage,
                    targetDisplayName = profileRegistry.displayNameFor(targetPkg),
                    lockedPackage = runtime.lockedPackage,
                    isSandbox = runtime.isSandbox,
                    sentCount = runtime.sentCount,
                    totalCount = runtime.totalCount,
                    currentMsgIndex = runtime.currentMsgIndex,
                    queueSize = runtime.queueSize,
                    nextDelayRemainingMs = runtime.nextDelayRemainingMs,
                    currentStepDelayTotalMs = runtime.currentStepDelayTotalMs,
                    runDurationMs = runtime.runDurationMs,
                    pauseReason = runtime.pauseReason,
                    stopReason = runtime.stopReason,
                    error = runtime.error,
                    errorDetail = runtime.errorDetail,
                    isMinimized = extras.isMinimized,
                    opacity = prefs.overlayOpacity,
                    hapticFeedback = prefs.hapticFeedback,
                    calibrationPackage = calibPkg,
                    calibrationTargetName = profileRegistry.displayNameFor(calibPkg),
                    calibrationInputNormX = extras.calibrationInputNormX,
                    calibrationInputNormY = extras.calibrationInputNormY,
                    calibrationSendNormX = extras.calibrationSendNormX,
                    calibrationSendNormY = extras.calibrationSendNormY,
                    calibrationStepReturnMode = extras.calibrationReturnMode
                )
            }.collect { combined ->
                _uiState.value = combined
            }
        }
    }

    fun resetToPill() {
        val next = Extras(overlayMode = OverlayMode.PILL, isMinimized = false)
        _overlayUiExtras.value = next
        onOverlayModeChanged?.invoke(OverlayMode.PILL)
    }

    fun isImeCurrentlyVisible(): Boolean {
        val service = bridge.getService() ?: return false
        return windowSelector.getImeBounds(service) != null
    }

    fun dispatch(command: OverlayCommand) {
        when (command) {
            OverlayCommand.Play -> scope.launch { orchestrator.play() }
            OverlayCommand.Pause -> scope.launch {
                orchestrator.pause(com.personal.queuesend.domain.model.PauseReason.USER_PAUSED)
            }
            OverlayCommand.Resume -> scope.launch { orchestrator.resume() }
            OverlayCommand.Stop -> scope.launch { orchestrator.stop(StopReason.USER_STOPPED) }
            OverlayCommand.Restart -> scope.launch { orchestrator.restart() }
            OverlayCommand.Retry -> scope.launch { orchestrator.retry() }
            OverlayCommand.DismissOverlay -> scope.launch {
                orchestrator.stop(StopReason.OVERLAY_DISMISSED)
                orchestrator.dismiss()
                resetToPill()
                onDismissRequested?.invoke()
            }
            OverlayCommand.ToggleMinimize -> {
                val cur = _overlayUiExtras.value
                val minimize = !cur.isMinimized
                val nextMode = if (minimize) OverlayMode.BUBBLE else OverlayMode.PILL
                _overlayUiExtras.value = cur.copy(isMinimized = minimize, overlayMode = nextMode)
                onOverlayModeChanged?.invoke(nextMode)
            }
            is OverlayCommand.EnterCalibration -> {
                val cur = _overlayUiExtras.value
                _overlayUiExtras.value = cur.copy(
                    overlayMode = OverlayMode.CALIBRATING_INPUT,
                    isMinimized = false,
                    calibrationPackage = command.packageName,
                    calibrationInputNormX = null,
                    calibrationInputNormY = null,
                    calibrationReturnMode = OverlayMode.CALIBRATING_INPUT
                )
                onOverlayModeChanged?.invoke(OverlayMode.CALIBRATING_INPUT)
            }
            is OverlayCommand.LockCalibrationInput -> {
                val cur = _overlayUiExtras.value
                _overlayUiExtras.value = cur.copy(
                    overlayMode = OverlayMode.CALIBRATING_SEND,
                    calibrationInputNormX = command.normX,
                    calibrationInputNormY = command.normY,
                    calibrationReturnMode = OverlayMode.CALIBRATING_SEND
                )
                onOverlayModeChanged?.invoke(OverlayMode.CALIBRATING_SEND)
            }
            OverlayCommand.BackToCalibrationInput -> {
                val cur = _overlayUiExtras.value
                _overlayUiExtras.value = cur.copy(
                    overlayMode = OverlayMode.CALIBRATING_INPUT,
                    calibrationReturnMode = OverlayMode.CALIBRATING_INPUT
                )
                onOverlayModeChanged?.invoke(OverlayMode.CALIBRATING_INPUT)
            }
            is OverlayCommand.SetCalibrationPassThrough -> {
                val cur = _overlayUiExtras.value
                if (command.enabled) {
                    val backTo = if (cur.overlayMode == OverlayMode.CALIBRATING_INPUT) {
                        OverlayMode.CALIBRATING_INPUT
                    } else {
                        OverlayMode.CALIBRATING_SEND
                    }
                    _overlayUiExtras.value = cur.copy(
                        overlayMode = OverlayMode.CALIBRATING_PASSTHROUGH,
                        calibrationReturnMode = backTo
                    )
                    onOverlayModeChanged?.invoke(OverlayMode.CALIBRATING_PASSTHROUGH)
                } else {
                    val resumeMode = cur.calibrationReturnMode
                    _overlayUiExtras.value = cur.copy(overlayMode = resumeMode)
                    onOverlayModeChanged?.invoke(resumeMode)
                }
            }
            is OverlayCommand.SaveCalibration -> scope.launch {
                calibrationRepository.save(
                    AppCalibration(
                        packageName = command.packageName,
                        orientation = command.orientation,
                        inputNormX = command.inputNormX,
                        inputNormY = command.inputNormY,
                        sendNormX = command.sendNormX,
                        sendNormY = command.sendNormY,
                        imeWasVisible = command.imeWasVisible,
                        preferGestureFallback = false
                    )
                )
                resetToPill()
            }
            OverlayCommand.CancelCalibration -> resetToPill()
            is OverlayCommand.ReturnToTargetApp -> {
                val launch = context.packageManager.getLaunchIntentForPackage(command.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    runCatching { context.startActivity(launch) }
                }
            }
        }
    }
}

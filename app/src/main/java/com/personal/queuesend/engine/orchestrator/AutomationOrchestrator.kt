package com.personal.queuesend.engine.orchestrator

import com.personal.queuesend.domain.model.AutomationError
import com.personal.queuesend.domain.model.AutomationRuntimeState
import com.personal.queuesend.domain.model.AutomationStatus
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.PauseReason
import com.personal.queuesend.domain.model.RunLog
import com.personal.queuesend.domain.model.SendStep
import com.personal.queuesend.domain.model.StopReason
import com.personal.queuesend.domain.repository.CalibrationRepository
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.domain.repository.RunLogRepository
import com.personal.queuesend.domain.usecase.BuildExecutionScheduleUseCase
import com.personal.queuesend.domain.usecase.ComputeDelayUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AutomationOrchestrator @Inject constructor(
    private val driver: AutomationActionDriver,
    private val buildSchedule: BuildExecutionScheduleUseCase,
    private val computeDelay: ComputeDelayUseCase,
    private val preferencesRepository: PreferencesRepository,
    private val calibrationRepository: CalibrationRepository,
    private val runLogRepository: RunLogRepository
) {
    private var scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timeProvider: () -> Long = { System.currentTimeMillis() }
    private var orientationProvider: () -> Int = { 1 } // Configuration.ORIENTATION_PORTRAIT

    // Constructor overload for clean JVM unit testing
    constructor(
        driver: AutomationActionDriver,
        buildSchedule: BuildExecutionScheduleUseCase,
        computeDelay: ComputeDelayUseCase,
        preferencesRepository: PreferencesRepository,
        calibrationRepository: CalibrationRepository,
        runLogRepository: RunLogRepository,
        externalScope: CoroutineScope,
        clock: () -> Long = { System.currentTimeMillis() },
        orientation: () -> Int = { 1 }
    ) : this(
        driver,
        buildSchedule,
        computeDelay,
        preferencesRepository,
        calibrationRepository,
        runLogRepository
    ) {
        this.scope = externalScope
        this.timeProvider = clock
        this.orientationProvider = orientation
    }

    private val mutex = Mutex()
    private val _state = MutableStateFlow(AutomationRuntimeState())
    val state: StateFlow<AutomationRuntimeState> = _state.asStateFlow()

    private var runJob: Job? = null
    private var armedPreset: MessagePreset? = null
    private var armedIsSandbox: Boolean = false
    private var schedule: List<SendStep> = emptyList()
    private var runStartedAtMs: Long = 0L

    fun isRunning(): Boolean = _state.value.status == AutomationStatus.RUNNING

    suspend fun armPreset(preset: MessagePreset, isSandbox: Boolean) = mutex.withLock {
        runJob?.cancel()
        runJob = null
        val prefs = preferencesRepository.preferences.first()
        val steps = buildSchedule(
            preset = preset,
            sessionHardCap = prefs.sessionHardCap,
            cooldownEveryN = if (isSandbox) 0 else prefs.cooldownEveryN,
            cooldownDurationMs = prefs.cooldownDurationMs
        )
        armedPreset = preset
        armedIsSandbox = isSandbox
        schedule = steps
        runStartedAtMs = 0L

        if (steps.isEmpty()) {
            _state.value = AutomationRuntimeState(
                status = AutomationStatus.ERROR,
                activePresetId = preset.id,
                activePresetName = preset.name,
                targetPackage = preset.targetPackage,
                isSandbox = isSandbox,
                error = AutomationError.EMPTY_QUEUE,
                errorDetail = AutomationError.EMPTY_QUEUE.label
            )
            return@withLock
        }

        _state.value = AutomationRuntimeState(
            status = AutomationStatus.IDLE,
            activePresetId = preset.id,
            activePresetName = preset.name,
            targetPackage = preset.targetPackage,
            isSandbox = isSandbox,
            sentCount = 0,
            totalCount = steps.size,
            currentStepIndex = 0,
            currentMsgIndex = steps.first().messageIndex,
            queueSize = steps.first().totalMessagesInQueue
        )
    }

    suspend fun play() = mutex.withLock {
        val current = _state.value
        when (current.status) {
            AutomationStatus.RUNNING -> return@withLock
            AutomationStatus.PAUSED -> {
                startLoopLocked(isResume = true)
            }
            AutomationStatus.IDLE, AutomationStatus.STOPPED, AutomationStatus.COMPLETED, AutomationStatus.ERROR -> {
                if (schedule.isEmpty()) {
                    _state.value = current.copy(
                        status = AutomationStatus.ERROR,
                        error = AutomationError.EMPTY_QUEUE,
                        errorDetail = AutomationError.EMPTY_QUEUE.label
                    )
                    return@withLock
                }
                startLoopLocked(isResume = false)
            }
        }
    }

    suspend fun resume() = mutex.withLock {
        if (_state.value.status == AutomationStatus.PAUSED) {
            startLoopLocked(isResume = true)
        }
    }

    suspend fun pause(reason: PauseReason, detail: String? = null) = mutex.withLock {
        val current = _state.value
        if (current.status != AutomationStatus.RUNNING) return@withLock
        runJob?.cancel()
        runJob = null
        _state.value = current.copy(
            status = AutomationStatus.PAUSED,
            nextDelayRemainingMs = 0L,
            currentStepDelayTotalMs = 0L,
            pauseReason = reason,
            error = null,
            errorDetail = detail ?: reason.label,
            runDurationMs = elapsedMs()
        )
    }

    suspend fun stop(reason: StopReason) = mutex.withLock {
        val current = _state.value
        val wasActive = current.status == AutomationStatus.RUNNING ||
            current.status == AutomationStatus.PAUSED ||
            current.status == AutomationStatus.ERROR
        runJob?.cancel()
        runJob = null
        val duration = elapsedMs()
        _state.value = current.copy(
            status = AutomationStatus.STOPPED,
            nextDelayRemainingMs = 0L,
            currentStepDelayTotalMs = 0L,
            stopReason = reason,
            pauseReason = null,
            error = null,
            errorDetail = reason.label,
            runDurationMs = duration
        )
        if (wasActive && current.totalCount > 0) {
            recordRunLogLocked(terminalState = AutomationStatus.STOPPED.name, detail = reason.label)
        }
    }

    suspend fun restart() = mutex.withLock {
        val preset = armedPreset ?: return@withLock
        runJob?.cancel()
        runJob = null
        val prefs = preferencesRepository.preferences.first()
        val steps = buildSchedule(
            preset = preset,
            sessionHardCap = prefs.sessionHardCap,
            cooldownEveryN = if (armedIsSandbox) 0 else prefs.cooldownEveryN,
            cooldownDurationMs = prefs.cooldownDurationMs
        )
        schedule = steps
        if (steps.isEmpty()) {
            _state.value = _state.value.copy(
                status = AutomationStatus.ERROR,
                error = AutomationError.EMPTY_QUEUE,
                errorDetail = AutomationError.EMPTY_QUEUE.label
            )
            return@withLock
        }
        _state.value = AutomationRuntimeState(
            status = AutomationStatus.IDLE,
            activePresetId = preset.id,
            activePresetName = preset.name,
            targetPackage = preset.targetPackage,
            isSandbox = armedIsSandbox,
            sentCount = 0,
            totalCount = steps.size,
            currentStepIndex = 0,
            currentMsgIndex = steps.first().messageIndex,
            queueSize = steps.first().totalMessagesInQueue
        )
        startLoopLocked(isResume = false)
    }

    suspend fun retry() = mutex.withLock {
        val current = _state.value
        if (current.status == AutomationStatus.ERROR || current.status == AutomationStatus.PAUSED) {
            startLoopLocked(isResume = true)
        }
    }

    suspend fun dismiss() = mutex.withLock {
        runJob?.cancel()
        runJob = null
        armedPreset = null
        schedule = emptyList()
        runStartedAtMs = 0L
        _state.value = AutomationRuntimeState()
    }

    suspend fun onPackageSwitched(newPackage: String) {
        val prefs = preferencesRepository.preferences.first()
        if (!prefs.pauseOnAppSwitch) return
        val current = _state.value
        if (current.status != AutomationStatus.RUNNING) return
        val locked = current.lockedPackage ?: return
        if (newPackage != locked) {
            pause(PauseReason.APP_SWITCHED, "Left active app (now in ${newPackage.substringAfterLast('.')})")
        }
    }

    suspend fun onScreenOff() {
        val prefs = preferencesRepository.preferences.first()
        if (!prefs.pauseOnScreenOff) return
        if (_state.value.status == AutomationStatus.RUNNING) {
            pause(PauseReason.SCREEN_OFF)
        }
    }

    suspend fun onAccessibilityDisconnected() = mutex.withLock {
        val current = _state.value
        if (current.status == AutomationStatus.RUNNING || current.status == AutomationStatus.PAUSED) {
            runJob?.cancel()
            runJob = null
            _state.value = current.copy(
                status = AutomationStatus.ERROR,
                error = AutomationError.ACCESSIBILITY_DISCONNECTED,
                errorDetail = AutomationError.ACCESSIBILITY_DISCONNECTED.label,
                nextDelayRemainingMs = 0L
            )
            recordRunLogLocked(AutomationStatus.ERROR.name, AutomationError.ACCESSIBILITY_DISCONNECTED.label)
        }
    }

    private suspend fun startLoopLocked(isResume: Boolean) {
        if (!driver.isConnected()) {
            _state.value = _state.value.copy(
                status = AutomationStatus.ERROR,
                error = AutomationError.ACCESSIBILITY_DISCONNECTED,
                errorDetail = AutomationError.ACCESSIBILITY_DISCONNECTED.label
            )
            return
        }

        val current = _state.value
        val preset = armedPreset ?: return
        val fgPkg = driver.getForegroundPackage()
        val lockedPkg = if (isResume && !current.lockedPackage.isNullOrBlank()) {
            current.lockedPackage
        } else {
            fgPkg ?: current.targetPackage
        }

        if (lockedPkg.isNullOrBlank()) {
            _state.value = current.copy(
                status = AutomationStatus.ERROR,
                error = AutomationError.INPUT_NOT_FOUND,
                errorDetail = "Open a chat window first, then tap Play"
            )
            return
        }

        val lockedAnchor = if (isResume && current.lockedChatAnchor != null) {
            current.lockedChatAnchor
        } else {
            driver.snapshotChatHeader(lockedPkg)
        }

        val startStep = if (isResume) current.currentStepIndex else 0
        val startSent = if (isResume) current.sentCount else 0
        if (!isResume) {
            runStartedAtMs = timeProvider()
        }

        _state.value = current.copy(
            status = AutomationStatus.RUNNING,
            lockedPackage = lockedPkg,
            lockedChatAnchor = lockedAnchor,
            sentCount = startSent,
            currentStepIndex = startStep,
            currentMsgIndex = schedule.getOrNull(startStep)?.messageIndex ?: 0,
            queueSize = schedule.firstOrNull()?.totalMessagesInQueue ?: 0,
            nextDelayRemainingMs = 0L,
            currentStepDelayTotalMs = 0L,
            pauseReason = null,
            stopReason = null,
            error = null,
            errorDetail = null
        )

        runJob?.cancel()
        runJob = scope.launch {
            executeSteps(preset, lockedPkg, lockedAnchor, startStep)
        }
    }

    private suspend fun executeSteps(
        preset: MessagePreset,
        lockedPkg: String,
        lockedAnchor: String?,
        startStepIndex: Int
    ) {
        try {
            val prefs = preferencesRepository.preferences.first()
            val total = schedule.size

            for (idx in startStepIndex until total) {
                val step = schedule[idx]

                // Update active message pointer before sending
                mutex.withLock {
                    if (_state.value.status != AutomationStatus.RUNNING) return
                    _state.value = _state.value.copy(
                        currentStepIndex = idx,
                        currentMsgIndex = step.messageIndex,
                        queueSize = step.totalMessagesInQueue,
                        nextDelayRemainingMs = 0L,
                        currentStepDelayTotalMs = 0L
                    )
                }

                // Active package guard
                val currentFg = driver.getForegroundPackage()
                if (prefs.pauseOnAppSwitch && currentFg != null && currentFg != lockedPkg) {
                    pause(PauseReason.APP_SWITCHED)
                    return
                }

                // Chat anchor guard
                if (prefs.pauseOnChatChange && !lockedAnchor.isNullOrBlank()) {
                    val liveAnchor = driver.snapshotChatHeader(lockedPkg)
                    if (!liveAnchor.isNullOrBlank() && liveAnchor != lockedAnchor) {
                        pause(
                            PauseReason.CHAT_CHANGED,
                            "Chat changed: expected \"$lockedAnchor\", found \"$liveAnchor\""
                        )
                        return
                    }
                }

                // Fetch latest calibration for this package + orientation
                val calibration = calibrationRepository.get(lockedPkg, orientationProvider())
                val settleMs = if (armedIsSandbox) 120L else computeDelay.computePreSendSettleMs()

                val result = driver.sendMessage(
                    targetPackage = lockedPkg,
                    messageText = step.text,
                    calibration = calibration,
                    clipboardRestoreEnabled = prefs.clipboardRestoreEnabled,
                    preSendSettleMs = settleMs
                )

                when (result) {
                    is StepSendResult.Success -> {
                        val newSentCount = idx + 1
                        val isLast = newSentCount >= total
                        mutex.withLock {
                            if (_state.value.status != AutomationStatus.RUNNING) return
                            _state.value = _state.value.copy(
                                sentCount = newSentCount,
                                currentStepIndex = if (isLast) idx else newSentCount,
                                runDurationMs = elapsedMs()
                            )
                        }
                        if (isLast) {
                            mutex.withLock {
                                _state.value = _state.value.copy(
                                    status = AutomationStatus.COMPLETED,
                                    nextDelayRemainingMs = 0L,
                                    currentStepDelayTotalMs = 0L,
                                    runDurationMs = elapsedMs()
                                )
                                recordRunLogLocked(AutomationStatus.COMPLETED.name, null)
                            }
                            return
                        }

                        // Delay + jitter (+ optional breather cooldown)
                        val baseDelay = computeDelay.computeDelayMs(
                            baseDelayMs = preset.delayMs,
                            jitterEnabled = preset.jitterEnabled,
                            jitterPercent = preset.jitterPercent,
                            isSandbox = armedIsSandbox,
                            configuredFloorMs = prefs.minDelayFloorMs
                        )
                        val waitMs = baseDelay + step.breatherAfterMs
                        countdownDelay(waitMs)
                    }

                    is StepSendResult.Paused -> {
                        pause(result.reason, result.detail)
                        return
                    }

                    is StepSendResult.Failed -> {
                        mutex.withLock {
                            if (_state.value.status != AutomationStatus.RUNNING) return
                            _state.value = _state.value.copy(
                                status = AutomationStatus.ERROR,
                                nextDelayRemainingMs = 0L,
                                currentStepDelayTotalMs = 0L,
                                error = result.error,
                                errorDetail = result.detail ?: result.error.label,
                                runDurationMs = elapsedMs()
                            )
                            recordRunLogLocked(
                                AutomationStatus.ERROR.name,
                                result.detail ?: result.error.label
                            )
                        }
                        return
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            mutex.withLock {
                _state.value = _state.value.copy(
                    status = AutomationStatus.ERROR,
                    nextDelayRemainingMs = 0L,
                    error = AutomationError.INJECTION_FAILED,
                    errorDetail = t.message ?: "Unexpected engine error",
                    runDurationMs = elapsedMs()
                )
                recordRunLogLocked(AutomationStatus.ERROR.name, t.message)
            }
        }
    }

    private suspend fun countdownDelay(totalMs: Long) {
        if (totalMs <= 0L) return
        var remaining = totalMs
        mutex.withLock {
            if (_state.value.status != AutomationStatus.RUNNING) return
            _state.value = _state.value.copy(
                nextDelayRemainingMs = remaining,
                currentStepDelayTotalMs = totalMs
            )
        }
        val sliceMs = 100L
        while (remaining > 0L) {
            val step = minOf(sliceMs, remaining)
            delay(step)
            remaining = (remaining - step).coerceAtLeast(0L)
            mutex.withLock {
                if (_state.value.status != AutomationStatus.RUNNING) return
                _state.value = _state.value.copy(
                    nextDelayRemainingMs = remaining,
                    runDurationMs = elapsedMs()
                )
            }
        }
    }

    private fun elapsedMs(): Long {
        if (runStartedAtMs <= 0L) return 0L
        return (timeProvider() - runStartedAtMs).coerceAtLeast(0L)
    }

    private suspend fun recordRunLogLocked(terminalState: String, detail: String?) {
        val current = _state.value
        val now = timeProvider()
        runLogRepository.record(
            RunLog(
                presetId = current.activePresetId,
                targetPackage = current.lockedPackage ?: current.targetPackage ?: "unknown",
                startedAt = if (runStartedAtMs > 0L) runStartedAtMs else now,
                endedAt = now,
                sentCount = current.sentCount,
                plannedCount = current.totalCount,
                terminalState = terminalState,
                errorDetail = detail
            )
        )
    }
}

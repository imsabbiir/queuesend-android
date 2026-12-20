package com.personal.queuesend.engine.orchestrator

import com.personal.queuesend.domain.model.AppCalibration
import com.personal.queuesend.domain.model.AutomationStatus
import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.PauseReason
import com.personal.queuesend.domain.model.QueueMessage
import com.personal.queuesend.domain.model.RunLog
import com.personal.queuesend.domain.model.StopReason
import com.personal.queuesend.domain.model.UserPreferences
import com.personal.queuesend.domain.repository.CalibrationRepository
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.domain.repository.RunLogRepository
import com.personal.queuesend.domain.usecase.BuildExecutionScheduleUseCase
import com.personal.queuesend.domain.usecase.ComputeDelayUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class AutomationOrchestratorTest {

    private class FakeDriver(
        var connected: Boolean = true,
        var fgPackage: String? = "com.whatsapp",
        var header: String? = "Test Chat",
        var nextResult: StepSendResult = StepSendResult.Success
    ) : AutomationActionDriver {
        val sentMessages = mutableListOf<String>()

        override fun isConnected(): Boolean = connected
        override fun getForegroundPackage(): String? = fgPackage
        override fun snapshotChatHeader(packageName: String): String? = header
        override suspend fun sendMessage(
            targetPackage: String,
            messageText: String,
            calibration: AppCalibration?,
            clipboardRestoreEnabled: Boolean,
            preSendSettleMs: Long
        ): StepSendResult {
            if (nextResult is StepSendResult.Success) {
                sentMessages.add(messageText)
            }
            return nextResult
        }
    }

    private class FakePrefsRepo(initial: UserPreferences = UserPreferences()) : PreferencesRepository {
        private val flow = MutableStateFlow(initial)
        override val preferences: Flow<UserPreferences> = flow
        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            flow.value = transform(flow.value)
        }
    }

    private class FakeCalibRepo : CalibrationRepository {
        private val map = MutableStateFlow<List<AppCalibration>>(emptyList())
        override fun observeAll(): Flow<List<AppCalibration>> = map
        override suspend fun get(packageName: String, orientation: Int): AppCalibration? =
            map.value.firstOrNull { it.packageName == packageName && it.orientation == orientation }
        override suspend fun save(calibration: AppCalibration) { map.value = map.value + calibration }
        override suspend fun deleteByPackage(packageName: String) {
            map.value = map.value.filterNot { it.packageName == packageName }
        }
    }

    private class FakeLogRepo : RunLogRepository {
        val logs = mutableListOf<RunLog>()
        private val flow = MutableStateFlow<List<RunLog>>(emptyList())
        override fun observeRecent(): Flow<List<RunLog>> = flow
        override suspend fun record(log: RunLog) { logs.add(log); flow.value = logs.toList() }
    }

    private fun serialPreset(): MessagePreset = MessagePreset(
        id = 1L,
        name = "Serial 3",
        targetPackage = "com.whatsapp",
        loopMode = LoopMode.FULL_SEQUENCE,
        repeatCount = 2,
        delayMs = 1500L,
        jitterEnabled = false,
        jitterPercent = 0,
        messages = listOf(
            QueueMessage(orderIndex = 0, text = "M1"),
            QueueMessage(orderIndex = 1, text = "M2"),
            QueueMessage(orderIndex = 2, text = "M3")
        )
    )

    @Test
    fun completesFullSerialRunAndLogsResult() = runTest {
        val driver = FakeDriver()
        val logs = FakeLogRepo()
        val orchestrator = AutomationOrchestrator(
            driver = driver,
            buildSchedule = BuildExecutionScheduleUseCase(),
            computeDelay = ComputeDelayUseCase(Random(1)),
            preferencesRepository = FakePrefsRepo(),
            calibrationRepository = FakeCalibRepo(),
            runLogRepository = logs,
            externalScope = this,
            clock = { 1000L }
        )

        orchestrator.armPreset(serialPreset(), isSandbox = false)
        assertEquals(AutomationStatus.IDLE, orchestrator.state.value.status)
        assertEquals(6, orchestrator.state.value.totalCount)

        orchestrator.play()
        advanceTimeBy(12_000L)
        runCurrent()

        assertEquals(AutomationStatus.COMPLETED, orchestrator.state.value.status)
        assertEquals(listOf("M1", "M2", "M3", "M1", "M2", "M3"), driver.sentMessages)
        assertEquals(1, logs.logs.size)
        assertEquals("COMPLETED", logs.logs.first().terminalState)
    }

    @Test
    fun pauseAndResumeContinuesExactCursorWithoutDuplicate() = runTest {
        val driver = FakeDriver()
        val orchestrator = AutomationOrchestrator(
            driver = driver,
            buildSchedule = BuildExecutionScheduleUseCase(),
            computeDelay = ComputeDelayUseCase(Random(1)),
            preferencesRepository = FakePrefsRepo(),
            calibrationRepository = FakeCalibRepo(),
            runLogRepository = FakeLogRepo(),
            externalScope = this,
            clock = { 2000L }
        )

        orchestrator.armPreset(serialPreset(), isSandbox = false)
        orchestrator.play()
        runCurrent() // sends M1, enters 1500ms delay
        assertEquals(listOf("M1"), driver.sentMessages)

        orchestrator.pause(PauseReason.USER_PAUSED)
        runCurrent()
        assertEquals(AutomationStatus.PAUSED, orchestrator.state.value.status)
        advanceTimeBy(5000L)
        assertEquals(1, driver.sentMessages.size) // no trailing sends while paused

        orchestrator.resume()
        advanceTimeBy(12_000L)
        runCurrent()
        assertEquals(AutomationStatus.COMPLETED, orchestrator.state.value.status)
        assertEquals(listOf("M1", "M2", "M3", "M1", "M2", "M3"), driver.sentMessages)
    }

    @Test
    fun stopCancelsPendingDelayWithZeroTrailingSends() = runTest {
        val driver = FakeDriver()
        val logs = FakeLogRepo()
        val orchestrator = AutomationOrchestrator(
            driver = driver,
            buildSchedule = BuildExecutionScheduleUseCase(),
            computeDelay = ComputeDelayUseCase(Random(1)),
            preferencesRepository = FakePrefsRepo(),
            calibrationRepository = FakeCalibRepo(),
            runLogRepository = logs,
            externalScope = this,
            clock = { 3000L }
        )

        orchestrator.armPreset(serialPreset(), isSandbox = false)
        orchestrator.play()
        runCurrent()
        assertEquals(1, driver.sentMessages.size)

        orchestrator.stop(StopReason.VOLUME_KEY_EMERGENCY)
        advanceTimeBy(10_000L)
        runCurrent()

        assertEquals(AutomationStatus.STOPPED, orchestrator.state.value.status)
        assertEquals(1, driver.sentMessages.size)
        assertEquals(StopReason.VOLUME_KEY_EMERGENCY, orchestrator.state.value.stopReason)
        assertTrue(logs.logs.any { it.terminalState == "STOPPED" })
    }

    @Test
    fun appSwitchAutoPausesRun() = runTest {
        val driver = FakeDriver(fgPackage = "com.whatsapp")
        val orchestrator = AutomationOrchestrator(
            driver = driver,
            buildSchedule = BuildExecutionScheduleUseCase(),
            computeDelay = ComputeDelayUseCase(Random(1)),
            preferencesRepository = FakePrefsRepo(),
            calibrationRepository = FakeCalibRepo(),
            runLogRepository = FakeLogRepo(),
            externalScope = this
        )

        orchestrator.armPreset(serialPreset(), isSandbox = false)
        orchestrator.play()
        runCurrent()

        orchestrator.onPackageSwitched("com.android.launcher3")
        runCurrent()

        assertEquals(AutomationStatus.PAUSED, orchestrator.state.value.status)
        assertEquals(PauseReason.APP_SWITCHED, orchestrator.state.value.pauseReason)
    }
}

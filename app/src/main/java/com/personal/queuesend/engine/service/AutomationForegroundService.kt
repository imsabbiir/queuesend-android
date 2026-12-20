package com.personal.queuesend.engine.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.personal.queuesend.MainActivity
import com.personal.queuesend.QueueSendApp
import com.personal.queuesend.R
import com.personal.queuesend.domain.model.AutomationRuntimeState
import com.personal.queuesend.domain.model.AutomationStatus
import com.personal.queuesend.domain.model.PauseReason
import com.personal.queuesend.domain.model.StopReason
import com.personal.queuesend.domain.repository.PresetRepository
import com.personal.queuesend.engine.orchestrator.AutomationOrchestrator
import com.personal.queuesend.engine.overlay.OverlayCommand
import com.personal.queuesend.engine.overlay.OverlayController
import com.personal.queuesend.engine.overlay.OverlayWindowManager
import com.personal.queuesend.engine.safety.ScreenStateReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class AutomationForegroundService : Service() {

    @Inject lateinit var orchestrator: AutomationOrchestrator
    @Inject lateinit var presetRepository: PresetRepository
    @Inject lateinit var overlayController: OverlayController
    @Inject lateinit var overlayWindowManager: OverlayWindowManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var screenStateReceiver: ScreenStateReceiver? = null
    private var isStartedForeground = false

    override fun onCreate() {
        super.onCreate()
        overlayController.onDismissRequested = {
            overlayWindowManager.hide()
            stopSelfSafely()
        }

        // Dynamic receiver with explicit RECEIVER_NOT_EXPORTED (API 34+ crash fix)
        val receiver = ScreenStateReceiver {
            serviceScope.launch { orchestrator.onScreenOff() }
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenStateReceiver = receiver

        serviceScope.launch {
            orchestrator.state.collect { runtime ->
                if (isStartedForeground) {
                    updateNotification(runtime)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground(orchestrator.state.value)

        when (intent?.action) {
            ACTION_LAUNCH_OVERLAY -> {
                val presetId = intent.getLongExtra(EXTRA_PRESET_ID, -1L)
                val isSandbox = intent.getBooleanExtra(EXTRA_IS_SANDBOX, false)
                val openTargetApp = intent.getBooleanExtra(EXTRA_OPEN_TARGET_APP, false)
                val calibratePkg = intent.getStringExtra(EXTRA_CALIBRATE_PACKAGE)

                serviceScope.launch {
                    if (presetId > 0L) {
                        val preset = presetRepository.getById(presetId)
                        if (preset != null) {
                            orchestrator.armPreset(preset, isSandbox = isSandbox)
                        }
                    }
                    overlayWindowManager.show()
                    if (!calibratePkg.isNullOrBlank()) {
                        overlayController.dispatch(OverlayCommand.EnterCalibration(calibratePkg))
                    } else if (openTargetApp && !isSandbox) {
                        val targetPkg = orchestrator.state.value.targetPackage
                        if (!targetPkg.isNullOrBlank()) {
                            overlayController.dispatch(OverlayCommand.ReturnToTargetApp(targetPkg))
                        }
                    }
                }
            }
            ACTION_PAUSE_RESUME -> {
                serviceScope.launch {
                    when (orchestrator.state.value.status) {
                        AutomationStatus.RUNNING -> orchestrator.pause(PauseReason.USER_PAUSED)
                        AutomationStatus.PAUSED -> orchestrator.resume()
                        AutomationStatus.IDLE, AutomationStatus.STOPPED, AutomationStatus.ERROR -> orchestrator.play()
                        AutomationStatus.COMPLETED -> orchestrator.restart()
                    }
                }
            }
            ACTION_STOP -> {
                serviceScope.launch {
                    orchestrator.stop(StopReason.NOTIFICATION_STOP)
                }
            }
            ACTION_DISMISS -> {
                overlayController.dispatch(OverlayCommand.DismissOverlay)
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayWindowManager.onConfigurationChanged(newConfig)
    }

    override fun onDestroy() {
        screenStateReceiver?.let {
            runCatching { unregisterReceiver(it) }
        }
        screenStateReceiver = null
        overlayController.onDismissRequested = null
        overlayWindowManager.hide()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureForeground(runtime: AutomationRuntimeState) {
        if (isStartedForeground) return
        val notif = buildNotification(runtime)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, notif, fgsType)
            isStartedForeground = true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                stopSelf()
            }
        }
    }

    private fun updateNotification(runtime: AutomationRuntimeState) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        runCatching { nm.notify(NOTIF_ID, buildNotification(runtime)) }
    }

    private fun buildNotification(runtime: AutomationRuntimeState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pauseResumeIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AutomationForegroundService::class.java).apply {
                action = ACTION_PAUSE_RESUME
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AutomationForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val statusTitle = when (runtime.status) {
            AutomationStatus.RUNNING -> "Running ${runtime.sentCount}/${runtime.totalCount} · Msg ${runtime.currentMsgIndex + 1}/${runtime.queueSize.coerceAtLeast(1)}"
            AutomationStatus.PAUSED -> "Paused ${runtime.sentCount}/${runtime.totalCount}"
            AutomationStatus.COMPLETED -> "Done ${runtime.sentCount}/${runtime.totalCount}"
            AutomationStatus.STOPPED -> "Stopped ${runtime.sentCount}/${runtime.totalCount}"
            AutomationStatus.ERROR -> runtime.errorDetail ?: "Needs attention"
            AutomationStatus.IDLE -> "Ready · ${runtime.activePresetName.ifBlank { "QueueSend" }}"
        }

        val pauseActionLabel = if (runtime.status == AutomationStatus.RUNNING) {
            getString(R.string.action_pause)
        } else {
            getString(R.string.action_resume)
        }

        return NotificationCompat.Builder(this, QueueSendApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(statusTitle)
            .setContentText(runtime.pauseReason?.label ?: "Tap STOP anytime to halt immediately")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, pauseActionLabel, pauseResumeIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    private fun stopSelfSafely() {
        isStartedForeground = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val NOTIF_ID = 4102

        const val ACTION_LAUNCH_OVERLAY = "com.personal.queuesend.ACTION_LAUNCH_OVERLAY"
        const val ACTION_PAUSE_RESUME = "com.personal.queuesend.ACTION_PAUSE_RESUME"
        const val ACTION_STOP = "com.personal.queuesend.ACTION_STOP"
        const val ACTION_DISMISS = "com.personal.queuesend.ACTION_DISMISS"

        const val EXTRA_PRESET_ID = "extra_preset_id"
        const val EXTRA_IS_SANDBOX = "extra_is_sandbox"
        const val EXTRA_OPEN_TARGET_APP = "extra_open_target_app"
        const val EXTRA_CALIBRATE_PACKAGE = "extra_calibrate_package"

        fun launchOverlay(
            context: Context,
            presetId: Long,
            isSandbox: Boolean,
            openTargetApp: Boolean,
            calibratePackage: String? = null
        ) {
            val intent = Intent(context, AutomationForegroundService::class.java).apply {
                action = ACTION_LAUNCH_OVERLAY
                putExtra(EXTRA_PRESET_ID, presetId)
                putExtra(EXTRA_IS_SANDBOX, isSandbox)
                putExtra(EXTRA_OPEN_TARGET_APP, openTargetApp)
                if (calibratePackage != null) {
                    putExtra(EXTRA_CALIBRATE_PACKAGE, calibratePackage)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendStop(context: Context) {
            val intent = Intent(context, AutomationForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}

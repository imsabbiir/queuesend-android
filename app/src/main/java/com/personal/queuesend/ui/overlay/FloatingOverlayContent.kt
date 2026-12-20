package com.personal.queuesend.ui.overlay

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.queuesend.domain.model.AutomationStatus
import com.personal.queuesend.domain.model.PauseReason
import com.personal.queuesend.domain.usecase.CoordinateMath
import com.personal.queuesend.engine.overlay.OverlayCommand
import com.personal.queuesend.engine.overlay.OverlayMode
import com.personal.queuesend.engine.overlay.OverlayUiState
import com.personal.queuesend.ui.theme.QueueSendColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FloatingOverlayContent(
    uiState: OverlayUiState,
    displayWidthPx: Int,
    displayHeightPx: Int,
    orientation: Int,
    onCommand: (OverlayCommand) -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    isImeVisibleProvider: () -> Boolean
) {
    when (uiState.overlayMode) {
        OverlayMode.PILL -> ExpandedPill(
            uiState = uiState,
            onCommand = onCommand,
            onDragBy = onDragBy,
            onDragEnd = onDragEnd
        )
        OverlayMode.BUBBLE -> MinimizedBubble(
            uiState = uiState,
            onCommand = onCommand,
            onDragBy = onDragBy,
            onDragEnd = onDragEnd
        )
        OverlayMode.CALIBRATING_INPUT -> CrosshairCalibrationOverlay(
            isInputStep = true,
            targetName = uiState.calibrationTargetName,
            initialNormX = uiState.calibrationInputNormX ?: 0.40f,
            initialNormY = uiState.calibrationInputNormY ?: 0.56f,
            displayWidthPx = displayWidthPx,
            displayHeightPx = displayHeightPx,
            onBackOrCancel = { onCommand(OverlayCommand.CancelCalibration) },
            onPassThrough = { onCommand(OverlayCommand.SetCalibrationPassThrough(true)) },
            onConfirm = { nx, ny -> onCommand(OverlayCommand.LockCalibrationInput(nx, ny)) }
        )
        OverlayMode.CALIBRATING_SEND -> CrosshairCalibrationOverlay(
            isInputStep = false,
            targetName = uiState.calibrationTargetName,
            initialNormX = uiState.calibrationSendNormX,
            initialNormY = uiState.calibrationSendNormY,
            displayWidthPx = displayWidthPx,
            displayHeightPx = displayHeightPx,
            onBackOrCancel = { onCommand(OverlayCommand.BackToCalibrationInput) },
            onPassThrough = { onCommand(OverlayCommand.SetCalibrationPassThrough(true)) },
            onConfirm = { nx, ny ->
                val pkg = uiState.calibrationPackage ?: return@CrosshairCalibrationOverlay
                onCommand(
                    OverlayCommand.SaveCalibration(
                        packageName = pkg,
                        orientation = orientation,
                        inputNormX = uiState.calibrationInputNormX,
                        inputNormY = uiState.calibrationInputNormY,
                        sendNormX = nx,
                        sendNormY = ny,
                        imeWasVisible = isImeVisibleProvider()
                    )
                )
            }
        )
        OverlayMode.CALIBRATING_PASSTHROUGH -> PassThroughBanner(
            targetName = uiState.calibrationTargetName,
            onResumeAim = { onCommand(OverlayCommand.SetCalibrationPassThrough(false)) }
        )
    }
}

@Composable
private fun ExpandedPill(
    uiState: OverlayUiState,
    onCommand: (OverlayCommand) -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val view = LocalView.current
    fun haptic() {
        if (uiState.hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    val statusText = when (uiState.status) {
        AutomationStatus.IDLE -> "Ready · 0/${uiState.totalCount}"
        AutomationStatus.RUNNING -> "${uiState.sentCount}/${uiState.totalCount} · Msg ${uiState.currentMsgIndex + 1}/${uiState.queueSize.coerceAtLeast(1)}"
        AutomationStatus.PAUSED -> "Paused · ${uiState.sentCount}/${uiState.totalCount}"
        AutomationStatus.STOPPED -> "Stopped · ${uiState.sentCount}/${uiState.totalCount}"
        AutomationStatus.COMPLETED -> "Done · ${uiState.sentCount}/${uiState.totalCount} ✓"
        AutomationStatus.ERROR -> uiState.error?.label ?: "Error · ${uiState.sentCount}/${uiState.totalCount}"
    }

    val subText = when (uiState.status) {
        AutomationStatus.IDLE -> "${uiState.presetName.ifBlank { "Preset" }} · ${uiState.targetDisplayName}"
        AutomationStatus.RUNNING -> {
            if (uiState.nextDelayRemainingMs > 0L) {
                val sec = String.format(Locale.US, "%.1fs", uiState.nextDelayRemainingMs / 1000f)
                "Next in $sec · ${uiState.targetDisplayName}"
            } else {
                "Sending... · ${uiState.targetDisplayName}"
            }
        }
        AutomationStatus.PAUSED -> uiState.errorDetail ?: uiState.pauseReason?.label ?: "Paused"
        AutomationStatus.STOPPED -> uiState.errorDetail ?: uiState.stopReason?.label ?: "Cancelled"
        AutomationStatus.COMPLETED -> {
            val secs = (uiState.runDurationMs / 1000L).coerceAtLeast(0L)
            "Completed in ${secs}s"
        }
        AutomationStatus.ERROR -> "Paused at ${uiState.sentCount}/${uiState.totalCount}"
    }

    val borderColor = when (uiState.status) {
        AutomationStatus.RUNNING -> MaterialTheme.colorScheme.primary
        AutomationStatus.PAUSED -> QueueSendColors.WarningAmber
        AutomationStatus.COMPLETED -> QueueSendColors.Success
        AutomationStatus.ERROR, AutomationStatus.STOPPED -> QueueSendColors.StopRed
        AutomationStatus.IDLE -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .alpha(uiState.opacity.coerceIn(0.75f, 1.0f))
            .widthIn(min = 250.dp, max = 310.dp)
            .border(1.5.dp, borderColor, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 44.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragEnd
                            ) { change, dragAmount ->
                                change.consume()
                                onDragBy(dragAmount.x, dragAmount.y)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag overlay",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Primary left action (48dp touch target)
                when (uiState.status) {
                    AutomationStatus.IDLE -> OverlayCircleButton(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        contentDescription = "Play",
                        onClick = { haptic(); onCommand(OverlayCommand.Play) }
                    ) { Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(26.dp)) }

                    AutomationStatus.RUNNING -> OverlayCircleButton(
                        color = QueueSendColors.WarningAmber,
                        contentColor = Color.White,
                        contentDescription = "Pause",
                        onClick = { haptic(); onCommand(OverlayCommand.Pause) }
                    ) { Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(24.dp)) }

                    AutomationStatus.PAUSED -> OverlayCircleButton(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        contentDescription = "Resume",
                        onClick = { haptic(); onCommand(OverlayCommand.Resume) }
                    ) { Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(26.dp)) }

                    AutomationStatus.STOPPED, AutomationStatus.COMPLETED -> OverlayCircleButton(
                        color = if (uiState.status == AutomationStatus.COMPLETED) QueueSendColors.Success else MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                        contentDescription = "Restart",
                        onClick = { haptic(); onCommand(OverlayCommand.Restart) }
                    ) { Icon(Icons.Rounded.Replay, null, modifier = Modifier.size(22.dp)) }

                    AutomationStatus.ERROR -> OverlayCircleButton(
                        color = QueueSendColors.WarningAmber,
                        contentColor = Color.White,
                        contentDescription = "Retry",
                        onClick = { haptic(); onCommand(OverlayCommand.Retry) }
                    ) { Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(22.dp)) }
                }

                Spacer(Modifier.width(8.dp))

                // Status & Counter text
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (uiState.status == AutomationStatus.COMPLETED) {
                            QueueSendColors.Success
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = subText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Right action: Prominent RED STOP when RUNNING/PAUSED, otherwise Dismiss (X)
                if (uiState.status == AutomationStatus.RUNNING || uiState.status == AutomationStatus.PAUSED) {
                    Spacer(Modifier.width(4.dp))
                    OverlayCircleButton(
                        color = QueueSendColors.StopRed,
                        contentColor = Color.White,
                        contentDescription = "Emergency Stop",
                        onClick = { haptic(); onCommand(OverlayCommand.Stop) }
                    ) { Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(24.dp)) }
                } else {
                    IconButton(
                        onClick = { haptic(); onCommand(OverlayCommand.DismissOverlay) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close overlay", modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Secondary compact toolbar row (Collapse + Calibrate)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onCommand(OverlayCommand.ToggleMinimize) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Collapse", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(2.dp))
                    Text("Bubble", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                val calibPkg = uiState.lockedPackage ?: uiState.targetPackage
                if (!calibPkg.isNullOrBlank() && uiState.status != AutomationStatus.RUNNING) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onCommand(OverlayCommand.EnterCalibration(calibPkg)) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.GpsFixed, contentDescription = "Calibrate", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(3.dp))
                        Text("Pick target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Countdown bar during RUNNING
            if (uiState.status == AutomationStatus.RUNNING && uiState.currentStepDelayTotalMs > 0L) {
                val progress = 1f - (uiState.nextDelayRemainingMs.toFloat() / uiState.currentStepDelayTotalMs.toFloat()).coerceIn(0f, 1f)
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            // Contextual Drawer: Return to App when paused on app switch
            if (uiState.status == AutomationStatus.PAUSED &&
                uiState.pauseReason == PauseReason.APP_SWITCHED &&
                !uiState.lockedPackage.isNullOrBlank()
            ) {
                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = { onCommand(OverlayCommand.ReturnToTargetApp(uiState.lockedPackage)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Return to ${uiState.targetDisplayName}", fontSize = 12.sp)
                }
            }

            // Contextual Drawer: Manual Crosshair Picker on Error
            if (uiState.status == AutomationStatus.ERROR) {
                val calibPkg = uiState.lockedPackage ?: uiState.targetPackage
                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!calibPkg.isNullOrBlank()) {
                        FilledTonalButton(
                            onClick = { onCommand(OverlayCommand.EnterCalibration(calibPkg)) },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Icon(Icons.Rounded.GpsFixed, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pick Target", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { onCommand(OverlayCommand.Retry) },
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("Retry", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimizedBubble(
    uiState: OverlayUiState,
    onCommand: (OverlayCommand) -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val view = LocalView.current
    val progress = if (uiState.totalCount > 0) {
        (uiState.sentCount.toFloat() / uiState.totalCount.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val ringColor = when (uiState.status) {
        AutomationStatus.RUNNING -> MaterialTheme.colorScheme.primary
        AutomationStatus.PAUSED -> QueueSendColors.WarningAmber
        AutomationStatus.COMPLETED -> QueueSendColors.Success
        AutomationStatus.ERROR, AutomationStatus.STOPPED -> QueueSendColors.StopRed
        AutomationStatus.IDLE -> MaterialTheme.colorScheme.outline
    }

    Box(
        modifier = Modifier
            .alpha(uiState.opacity.coerceIn(0.75f, 1.0f))
            .size(54.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd
                ) { change, dragAmount ->
                    change.consume()
                    onDragBy(dragAmount.x, dragAmount.y)
                }
            }
            .combinedClickable(
                onClick = { onCommand(OverlayCommand.ToggleMinimize) },
                onLongClick = {
                    if (uiState.status == AutomationStatus.RUNNING || uiState.status == AutomationStatus.PAUSED) {
                        if (uiState.hapticFeedback) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                        onCommand(OverlayCommand.Stop)
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
            drawCircle(
                color = ringColor.copy(alpha = 0.25f),
                style = Stroke(width = 4.dp.toPx())
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Text(
            text = "${uiState.sentCount}/${uiState.totalCount}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CrosshairCalibrationOverlay(
    isInputStep: Boolean,
    targetName: String,
    initialNormX: Float,
    initialNormY: Float,
    displayWidthPx: Int,
    displayHeightPx: Int,
    onBackOrCancel: () -> Unit,
    onPassThrough: () -> Unit,
    onConfirm: (Float, Float) -> Unit
) {
    val safeW = displayWidthPx.coerceAtLeast(1)
    val safeH = displayHeightPx.coerceAtLeast(1)
    var reticleX by remember(isInputStep) { mutableFloatStateOf(CoordinateMath.toPixel(initialNormX, safeW)) }
    var reticleY by remember(isInputStep) { mutableFloatStateOf(CoordinateMath.toPixel(initialNormY, safeH)) }

    val normX = CoordinateMath.toNormalized(reticleX, safeW)
    val normY = CoordinateMath.toNormalized(reticleY, safeH)
    val reticleColor = if (isInputStep) QueueSendColors.ReticleInput else QueueSendColors.ReticleSend
    val reticleSizePx = 72.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.30f))
    ) {
        // Floating Instruction Card at top
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 44.dp, start = 16.dp, end = 16.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Calibrate $targetName",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isInputStep) "Step 1 of 2" else "Step 2 of 2",
                        style = MaterialTheme.typography.labelMedium,
                        color = reticleColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isInputStep) {
                        "Drag the blue crosshair directly over the message INPUT box."
                    } else {
                        "Drag the green crosshair onto the SEND icon. Tap \"Type in Chat\" below if Send is hidden until text is typed."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = String.format(Locale.US, "Target: %.1f%%, %.1f%%", normX * 100f, normY * 100f),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = reticleColor
                )
                if (!isInputStep) {
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = onPassThrough,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Keyboard, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Type in Chat (Pass-Through)")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onBackOrCancel,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isInputStep) "Cancel" else "← Back")
                    }
                    Button(
                        onClick = { onConfirm(normX, normY) },
                        colors = ButtonDefaults.buttonColors(containerColor = reticleColor),
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Text(if (isInputStep) "Lock Input →" else "✓ Save Target")
                    }
                }
            }
        }

        // Draggable precision crosshair reticle
        Box(
            modifier = Modifier
                .offset {
                    val half = (reticleSizePx.toPx() / 2f).roundToInt()
                    IntOffset(reticleX.roundToInt() - half, reticleY.roundToInt() - half)
                }
                .size(reticleSizePx)
                .pointerInput(isInputStep) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        reticleX = (reticleX + dragAmount.x).coerceIn(0f, (safeW - 1).toFloat())
                        reticleY = (reticleY + dragAmount.y).coerceIn(0f, (safeH - 1).toFloat())
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * 0.34f
                drawCircle(color = reticleColor.copy(alpha = 0.22f), radius = r)
                drawCircle(color = reticleColor, radius = r, style = Stroke(width = 3.dp.toPx()))
                drawLine(reticleColor, Offset(0f, c.y), Offset(size.width, c.y), strokeWidth = 2.dp.toPx())
                drawLine(reticleColor, Offset(c.x, 0f), Offset(c.x, size.height), strokeWidth = 2.dp.toPx())
                drawCircle(color = Color.White, radius = 5.dp.toPx())
                drawCircle(color = reticleColor, radius = 3.dp.toPx())
            }
        }
    }
}

@Composable
private fun PassThroughBanner(
    targetName: String,
    onResumeAim: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = QueueSendColors.ReticleSend,
        shadowElevation = 8.dp,
        modifier = Modifier.padding(horizontal = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable { onResumeAim() }
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Icon(Icons.Rounded.GpsFixed, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Type 1 char in $targetName, then tap: Resume Aim",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OverlayCircleButton(
    color: Color,
    contentColor: Color,
    contentDescription: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = color,
        contentColor = contentColor,
        modifier = Modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

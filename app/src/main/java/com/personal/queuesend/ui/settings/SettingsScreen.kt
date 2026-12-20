package com.personal.queuesend.ui.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.personal.queuesend.BuildConfig
import com.personal.queuesend.data.profiles.TargetAppProfileRegistry
import com.personal.queuesend.domain.model.AppCalibration
import com.personal.queuesend.domain.model.PermissionHealth
import com.personal.queuesend.domain.model.ThemeMode
import com.personal.queuesend.domain.model.UserPreferences
import com.personal.queuesend.domain.repository.CalibrationRepository
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.engine.safety.PermissionInspector
import com.personal.queuesend.ui.onboarding.openAccessibilitySettings
import com.personal.queuesend.ui.onboarding.openAppNotificationSettings
import com.personal.queuesend.ui.onboarding.openOverlaySettings
import com.personal.queuesend.ui.onboarding.requestBatteryExemption
import com.personal.queuesend.ui.theme.QueueSendColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
    private val calibrationRepository: CalibrationRepository,
    private val permissionInspector: PermissionInspector,
    val profileRegistry: TargetAppProfileRegistry
) : ViewModel() {

    val prefs: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val calibrations: StateFlow<List<AppCalibration>> = calibrationRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val permissions: StateFlow<PermissionHealth> = permissionInspector.status

    fun refreshPermissions() = permissionInspector.refresh()

    fun updatePrefs(transform: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch { preferencesRepository.update(transform) }
    }

    fun deleteCalibration(packageName: String) {
        viewModelScope.launch { calibrationRepository.deleteByPackage(packageName) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenWizard: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val health by viewModel.permissions.collectAsStateWithLifecycle()
    val calibrations by viewModel.calibrations.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    var showLowDelayDialog by remember { mutableStateOf(false) }
    var showCalibDialog by remember { mutableStateOf(false) }
    var showOemGuide by remember { mutableStateOf(false) }

    val uniqueCalibratedPkgs = remember(calibrations) {
        calibrations.map { it.packageName }.distinct()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(title = { Text("Settings & Safety", fontWeight = FontWeight.Bold) })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeader("SYSTEM & PERMISSIONS")
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    PermissionRow("Accessibility Service", health.accessibilityEnabled) { openAccessibilitySettings(context) }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    PermissionRow("Floating Overlay", health.overlayGranted) { openOverlaySettings(context) }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    PermissionRow("Notifications", health.notificationsGranted) { openAppNotificationSettings(context) }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    PermissionRow("Battery Unrestricted", health.batteryOptimizationIgnored) { requestBatteryExemption(context) }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        TextButton(onClick = onOpenWizard) { Text("Re-run Setup Wizard →") }
                        TextButton(onClick = { showOemGuide = true }) {
                            Icon(Icons.Rounded.BatteryChargingFull, null)
                            Spacer(Modifier.width(4.dp))
                            Text("OEM Guide")
                        }
                    }
                }
            }

            SectionHeader("SAFETY & ANTI-BAN GUARDRAILS")
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Minimum External Delay Floor", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1000L, 1500L, 2000L, 3000L).forEach { floor ->
                            val label = if (floor == 1000L) "1.0s*" else "${floor / 1000f}s"
                            FilterChip(
                                selected = prefs.minDelayFloorMs == floor,
                                onClick = {
                                    if (floor == 1000L && !prefs.lowDelayWarningAccepted) {
                                        showLowDelayDialog = true
                                    } else {
                                        viewModel.updatePrefs { it.copy(minDelayFloorMs = floor) }
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("High-Count Confirm Threshold (${prefs.highCountConfirmThreshold} sends)", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 50, 100).forEach { n ->
                            FilterChip(
                                selected = prefs.highCountConfirmThreshold == n,
                                onClick = { viewModel.updatePrefs { it.copy(highCountConfirmThreshold = n) } },
                                label = { Text("$n") }
                            )
                        }
                    }

                    Text("Session Hard Cap (${prefs.sessionHardCap} sends max)", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(50, 100, 200, 500).forEach { cap ->
                            FilterChip(
                                selected = prefs.sessionHardCap == cap,
                                onClick = { viewModel.updatePrefs { it.copy(sessionHardCap = cap) } },
                                label = { Text("$cap") }
                            )
                        }
                    }

                    Text(
                        "Breather Cooldown: ${if (prefs.cooldownEveryN == 0) "Off" else "15s every ${prefs.cooldownEveryN} msgs"}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 15, 25, 40).forEach { every ->
                            FilterChip(
                                selected = prefs.cooldownEveryN == every,
                                onClick = { viewModel.updatePrefs { it.copy(cooldownEveryN = every) } },
                                label = { Text(if (every == 0) "Off" else "Every $every") }
                            )
                        }
                    }

                    ToggleRow("Auto-Pause on App Switch", prefs.pauseOnAppSwitch) { v ->
                        viewModel.updatePrefs { it.copy(pauseOnAppSwitch = v) }
                    }
                    ToggleRow("Auto-Pause on Screen Off", prefs.pauseOnScreenOff) { v ->
                        viewModel.updatePrefs { it.copy(pauseOnScreenOff = v) }
                    }
                    ToggleRow("Auto-Pause on Chat Title Change", prefs.pauseOnChatChange) { v ->
                        viewModel.updatePrefs { it.copy(pauseOnChatChange = v) }
                    }
                    ToggleRow("Volume-Down Emergency Stop", prefs.volumeDownEmergencyStop) { v ->
                        viewModel.updatePrefs { it.copy(volumeDownEmergencyStop = v) }
                    }
                    ToggleRow("Restore Clipboard After Paste Fallback", prefs.clipboardRestoreEnabled) { v ->
                        viewModel.updatePrefs { it.copy(clipboardRestoreEnabled = v) }
                    }
                }
            }

            SectionHeader("OVERLAY & APPEARANCE")
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Overlay Opacity (${(prefs.overlayOpacity * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = prefs.overlayOpacity,
                        onValueChange = { v -> viewModel.updatePrefs { it.copy(overlayOpacity = v.coerceIn(0.75f, 1.0f)) } },
                        valueRange = 0.75f..1.0f
                    )
                    ToggleRow("Snap Overlay to Screen Edges", prefs.snapOverlayToEdge) { v ->
                        viewModel.updatePrefs { it.copy(snapOverlayToEdge = v) }
                    }
                    ToggleRow("Haptic Feedback", prefs.hapticFeedback) { v ->
                        viewModel.updatePrefs { it.copy(hapticFeedback = v) }
                    }
                    Text("Theme", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.updatePrefs { it.copy(themeMode = mode) } },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    HorizontalDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCalibDialog = true }
                            .padding(vertical = 6.dp)
                    ) {
                        Text("Saved Manual Calibrations", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${uniqueCalibratedPkgs.size} apps →",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SectionHeader("RESPONSIBLE USE & PRIVACY")
            Card(
                colors = CardDefaults.cardColors(containerColor = QueueSendColors.WarningContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = QueueSendColors.Warning)
                        Spacer(Modifier.width(8.dp))
                        Text("Personal Automation & ToS Notice", fontWeight = FontWeight.Bold, color = QueueSendColors.Warning)
                    }
                    Text(
                        "Automated messaging may violate WhatsApp, Messenger, Instagram, or Telegram ToS and risk account bans. Keep delays ≥ 2s with jitter ON, use reasonable counts, and test in Sandbox first. QueueSend has NO INTERNET permission — 100% offline.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Version ${BuildConfig.VERSION_NAME} · Personal Sideload Build",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showLowDelayDialog) {
        AlertDialog(
            onDismissRequest = { showLowDelayDialog = false },
            title = { Text("Lower Delay Floor to 1.0s?") },
            text = { Text("Delays under 1.5s can cause dropped messages or temporary messaging bans on WhatsApp/Messenger/Telegram. Continue?") },
            confirmButton = {
                Button(
                    onClick = {
                        showLowDelayDialog = false
                        viewModel.updatePrefs {
                            it.copy(minDelayFloorMs = 1000L, lowDelayWarningAccepted = true)
                        }
                    }
                ) { Text("Unlock 1.0s") }
            },
            dismissButton = {
                TextButton(onClick = { showLowDelayDialog = false }) { Text("Keep 1.5s") }
            }
        )
    }

    if (showCalibDialog) {
        AlertDialog(
            onDismissRequest = { showCalibDialog = false },
            title = { Text("Saved Manual Calibrations") },
            text = {
                if (uniqueCalibratedPkgs.isEmpty()) {
                    Text("No apps calibrated yet. Open the floating pill inside any chat and tap \"Pick target\" if auto-detect ever fails.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uniqueCalibratedPkgs.forEach { pkg ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(viewModel.profileRegistry.displayNameFor(pkg), modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.deleteCalibration(pkg) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Reset calibration", tint = QueueSendColors.StopRed)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalibDialog = false }) { Text("Close") }
            }
        )
    }

    if (showOemGuide) {
        val mfg = remember { Build.MANUFACTURER.orEmpty() }
        val guideText = when {
            mfg.contains("xiaomi", true) || mfg.contains("redmi", true) || mfg.contains("poco", true) ->
                "Detected Xiaomi / Redmi / POCO ($mfg):\n• App Info → Battery → No restrictions\n• Enable Autostart\n• Other permissions → Display pop-up windows while running in background\n• Lock QueueSend in Recents\n• HyperOS Restricted Settings toggle may sit at the bottom of App Info."
            mfg.contains("samsung", true) ->
                "Detected Samsung ($mfg):\n• To sideload APK: temporarily disable Security & privacy → Auto Blocker\n• App Info → Battery → Unrestricted\n• Never auto sleeping apps → add QueueSend\n• Floating pill spawns upper-left to avoid Samsung Edge Panel."
            mfg.contains("oppo", true) || mfg.contains("realme", true) || mfg.contains("oneplus", true) ->
                "Detected Oppo / Realme / OnePlus ($mfg):\n• App Info → Battery usage → Allow background activity + Allow auto-launch\n• Disable App Quick Freeze / Pause app activity if unused\n• Lock QueueSend in Recents."
            mfg.contains("vivo", true) || mfg.contains("iqoo", true) ->
                "Detected Vivo / iQOO ($mfg):\n• App Info → Battery → Unrestricted / High background power consumption\n• iManager → App Manager → Autostart ON\n• Lock QueueSend in Recents."
            else ->
                "Detected $mfg:\n• Set Battery optimization to Unrestricted\n• Lock QueueSend in Recents\n• Allow Restricted Settings inside App Info before turning on Accessibility."
        }
        AlertDialog(
            onDismissRequest = { showOemGuide = false },
            title = { Text("OEM Background Survival Guide") },
            text = { Text(guideText, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                Button(onClick = {
                    showOemGuide = false
                    requestBatteryExemption(context)
                }) { Text("Open Battery Settings") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showOemGuide = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
    )
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (granted) QueueSendColors.SuccessContainer else QueueSendColors.WarningContainer
        ) {
            Text(
                text = if (granted) "● Active" else "⚠ Fix",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) QueueSendColors.Success else QueueSendColors.Warning,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

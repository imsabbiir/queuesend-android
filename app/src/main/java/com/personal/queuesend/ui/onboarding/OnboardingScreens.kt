package com.personal.queuesend.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.personal.queuesend.domain.model.PermissionHealth
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.engine.safety.PermissionInspector
import com.personal.queuesend.ui.theme.QueueSendColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val permissionInspector: PermissionInspector,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val permissionHealth: StateFlow<PermissionHealth> = permissionInspector.status

    fun refreshPermissions() {
        permissionInspector.refresh()
    }

    fun acceptTosConsent() {
        viewModelScope.launch {
            preferencesRepository.update { it.copy(tosRiskAcknowledged = true) }
        }
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch {
            preferencesRepository.update { it.copy(onboardingCompleted = true) }
        }
    }
}

@Composable
fun ConsentGateScreen(
    onAccepted: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    var checked by remember { mutableStateOf(false) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "Welcome to QueueSend",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Personal auto-messenger for single repeats and serial message queues — 100% offline on your phone.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = QueueSendColors.WarningContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = QueueSendColors.Warning)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Important Safety & ToS Notice",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = QueueSendColors.Warning
                        )
                    }
                    Text(
                        text = "• Automated or rapid repeated messaging may violate WhatsApp, Messenger, Instagram, or Telegram Terms of Service and can risk temporary or permanent account bans.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Keep delays ≥ 2s with random jitter ON, use reasonable counts, and test inside the safe in-app Test Chat Sandbox first.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• SMS messages containing Bengali/Unicode or emojis bill per 70 characters (vs 160 for GSM-7 English).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Privacy guarantee: QueueSend declares NO INTERNET permission. Nothing leaves your device.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(checked = checked, onCheckedChange = { checked = it })
                Text(
                    text = "I understand the risks and will use QueueSend responsibly for personal messaging.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = {
                    viewModel.acceptTosConsent()
                    onAccepted()
                },
                enabled = checked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Get Started", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingWizardScreen(
    onFinishedToSandbox: () -> Unit,
    onFinishedToPresets: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val health by viewModel.permissionHealth.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    var restrictedConfirmed by remember { mutableStateOf(false) }
    var expandAndroid14Tip by remember { mutableStateOf(false) }
    var showSummary by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissions() }

    val totalSteps = if (health.isAndroid13Plus) 5 else 4
    var currentStep by remember { mutableIntStateOf(if (health.showRestrictedSettingsGuide) 1 else 2) }

    val progress = if (showSummary) 1f else (currentStep.toFloat() / totalSteps.toFloat()).coerceIn(0.15f, 1f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (showSummary) "Setup Complete" else "Setup Wizard · Step ${if (health.isAndroid13Plus) currentStep else (currentStep - 1).coerceAtLeast(1)}/$totalSteps"
                    )
                },
                actions = {
                    TextButton(onClick = {
                        viewModel.markOnboardingCompleted()
                        onFinishedToSandbox()
                    }) {
                        Text("Skip")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )

            if (showSummary) {
                WizardSummaryCard(health)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.markOnboardingCompleted()
                        onFinishedToSandbox()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Try Safe Test Chat")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.markOnboardingCompleted()
                        onFinishedToPresets()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Open My Presets")
                }
            } else {
                when (currentStep) {
                    1 -> {
                        StepCard(
                            icon = Icons.Rounded.LockOpen,
                            title = "Unlock Restricted Settings",
                            badgeText = if (restrictedConfirmed || health.accessibilityEnabled) "Done" else "Android 13+ Sideload",
                            isGranted = restrictedConfirmed || health.accessibilityEnabled,
                            description = "Sideloaded APKs on Android 13–15 keep Accessibility greyed out until you unlock it once inside App Info."
                        ) {
                            Text("1. Tap \"Open App Info\" below", style = MaterialTheme.typography.bodyMedium)
                            Text("2. Tap the [⋮] menu (top-right) — on Android 15 / Xiaomi HyperOS, scroll down inside App Info", style = MaterialTheme.typography.bodyMedium)
                            Text("3. Tap \"Allow restricted settings\" and confirm PIN/biometric", style = MaterialTheme.typography.bodyMedium)
                            Text("4. Press Back to return here", style = MaterialTheme.typography.bodyMedium)

                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { openAppInfo(context) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open App Info")
                            }

                            TextButton(onClick = { expandAndroid14Tip = !expandAndroid14Tip }) {
                                Text(if (expandAndroid14Tip) "Hide tip" else "Don't see the ⋮ menu?")
                            }
                            AnimatedVisibility(visible = expandAndroid14Tip) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "On Android 14+, tap the greyed-out QueueSend entry inside Accessibility Settings ONCE first, then return to App Info to reveal the option.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FilledTonalButton(onClick = { openAccessibilitySettings(context) }) {
                                        Text("Jump to Accessibility first")
                                    }
                                }
                            }
                        }

                        WizardFooterButtons(
                            skipLabel = "Skip to Test Chat",
                            nextLabel = "I've Done It →",
                            onSkip = {
                                viewModel.markOnboardingCompleted()
                                onFinishedToSandbox()
                            },
                            onNext = {
                                restrictedConfirmed = true
                                currentStep = 2
                            }
                        )
                    }

                    2 -> {
                        StepCard(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = "Enable Accessibility Service",
                            badgeText = if (health.accessibilityEnabled) "Granted" else "Required",
                            isGranted = health.accessibilityEnabled,
                            description = "Privacy Disclosure: Used ONLY while you press Play to type your saved preset text and tap Send. Zero background logging and zero internet access."
                        ) {
                            Text("Path: Downloaded / Installed apps → QueueSend Auto-Messenger → Toggle ON → Allow", style = MaterialTheme.typography.bodyMedium)
                            if (!health.accessibilityEnabled && health.isAndroid13Plus) {
                                Surface(
                                    color = QueueSendColors.WarningContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.WarningAmber, null, tint = QueueSendColors.Warning, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Toggle greyed out? Go back to Step 1 to Allow Restricted Settings.",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { currentStep = 1 }) { Text("Step 1") }
                                    }
                                }
                            }
                            Button(
                                onClick = { openAccessibilitySettings(context) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (health.accessibilityEnabled) "Accessibility Active ✓" else "Open Accessibility Settings")
                            }
                        }
                        WizardFooterButtons(
                            skipLabel = "Back",
                            nextLabel = "Next →",
                            onSkip = { if (health.isAndroid13Plus) currentStep = 1 else onFinishedToSandbox() },
                            onNext = { currentStep = 3 }
                        )
                    }

                    3 -> {
                        StepCard(
                            icon = Icons.Rounded.Layers,
                            title = "Draw Over Other Apps",
                            badgeText = if (health.overlayGranted) "Granted" else "Required",
                            isGranted = health.overlayGranted,
                            description = "Shows the compact floating Play / Pause / STOP pill over WhatsApp, Messenger, Telegram, Instagram, or SMS."
                        ) {
                            Button(
                                onClick = { openOverlaySettings(context) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (health.overlayGranted) "Overlay Allowed ✓" else "Allow Display Over Apps")
                            }
                        }
                        WizardFooterButtons(
                            skipLabel = "Back",
                            nextLabel = "Next →",
                            onSkip = { currentStep = 2 },
                            onNext = { currentStep = if (health.isAndroid13Plus) 4 else 5 }
                        )
                    }

                    4 -> {
                        StepCard(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Allow Notifications",
                            badgeText = if (health.notificationsGranted) "Granted" else "Required (API 33+)",
                            isGranted = health.notificationsGranted,
                            description = "Keeps the controller reliable in the background and gives you an instant STOP button in your notification shade."
                        ) {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        openAppNotificationSettings(context)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (health.notificationsGranted) "Notifications Allowed ✓" else "Allow Notifications")
                            }
                            TextButton(onClick = { openAppNotificationSettings(context) }) {
                                Text("Open Notification Settings manually")
                            }
                        }
                        WizardFooterButtons(
                            skipLabel = "Back",
                            nextLabel = "Next →",
                            onSkip = { currentStep = 3 },
                            onNext = { currentStep = 5 }
                        )
                    }

                    else -> {
                        StepCard(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = "Battery Optimization Exemption",
                            badgeText = if (health.batteryOptimizationIgnored) "Unrestricted" else "Recommended",
                            isGranted = health.batteryOptimizationIgnored,
                            description = "Prevents Xiaomi HyperOS, Samsung OneUI, Realme, and Vivo from pausing QueueSend mid-run."
                        ) {
                            Button(
                                onClick = { requestBatteryExemption(context) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (health.batteryOptimizationIgnored) "Battery Unrestricted ✓" else "Set Unrestricted Battery")
                            }
                        }
                        WizardFooterButtons(
                            skipLabel = "Skip for now",
                            nextLabel = "Finish →",
                            onSkip = { showSummary = true },
                            onNext = { showSummary = true }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepCard(
    icon: ImageVector,
    title: String,
    badgeText: String,
    isGranted: Boolean,
    description: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isGranted) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (isGranted) QueueSendColors.Success else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isGranted) QueueSendColors.SuccessContainer else MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isGranted) QueueSendColors.Success else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    }
}

@Composable
private fun WizardFooterButtons(
    skipLabel: String,
    nextLabel: String,
    onSkip: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
            Text(skipLabel)
        }
        Button(onClick = onNext, modifier = Modifier.weight(1.2f)) {
            Text(nextLabel)
        }
    }
}

@Composable
private fun WizardSummaryCard(health: PermissionHealth) {
    Card(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "${health.grantedRequiredCount}/${health.totalRequiredCount} Required Permissions Ready",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (health.allRequiredReady) QueueSendColors.Success else QueueSendColors.Warning
            )
            SummaryRow("Accessibility Service", health.accessibilityEnabled)
            SummaryRow("Draw Over Other Apps", health.overlayGranted)
            if (health.isAndroid13Plus) {
                SummaryRow("Notifications", health.notificationsGranted)
            }
            SummaryRow("Battery Unrestricted (Optional)", health.batteryOptimizationIgnored)
        }
    }
}

@Composable
private fun SummaryRow(label: String, ok: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = if (ok) "✓ Ready" else "Missing",
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) QueueSendColors.Success else QueueSendColors.Warning,
            fontWeight = FontWeight.SemiBold
        )
    }
}

fun openAppInfo(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

fun openOverlaySettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
}

fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

fun requestBatteryExemption(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(direct) }.isFailure) {
        runCatching { context.startActivity(fallback) }
    }
}

package com.personal.queuesend.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.personal.queuesend.data.profiles.TargetAppProfileRegistry
import com.personal.queuesend.domain.model.AutomationRuntimeState
import com.personal.queuesend.domain.model.AutomationStatus
import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.PermissionHealth
import com.personal.queuesend.domain.model.UserPreferences
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.domain.repository.PresetRepository
import com.personal.queuesend.domain.usecase.RunValidationResult
import com.personal.queuesend.domain.usecase.ValidateRunConfigUseCase
import com.personal.queuesend.engine.orchestrator.AutomationOrchestrator
import com.personal.queuesend.engine.safety.PermissionInspector
import com.personal.queuesend.engine.service.AutomationForegroundService
import com.personal.queuesend.ui.theme.QueueSendColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val presetRepository: PresetRepository,
    private val preferencesRepository: PreferencesRepository,
    private val permissionInspector: PermissionInspector,
    private val orchestrator: AutomationOrchestrator,
    val profileRegistry: TargetAppProfileRegistry,
    val validateRunConfig: ValidateRunConfigUseCase
) : ViewModel() {

    val presets: StateFlow<List<MessagePreset>> = presetRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val prefs: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val permissions: StateFlow<PermissionHealth> = permissionInspector.status
    val runtimeState: StateFlow<AutomationRuntimeState> = orchestrator.state

    private var lastDeleted: MessagePreset? = null

    fun refreshPermissions() {
        permissionInspector.refresh()
    }

    fun duplicate(presetId: Long) {
        viewModelScope.launch { presetRepository.duplicate(presetId) }
    }

    fun delete(preset: MessagePreset) {
        lastDeleted = preset
        viewModelScope.launch { presetRepository.delete(preset.id) }
    }

    fun undoDelete() {
        val prev = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            presetRepository.save(prev.copy(id = 0L, messages = prev.messages.map { it.copy(id = 0L, presetId = 0L) }))
        }
    }

    fun seedStarters() {
        viewModelScope.launch {
            presetRepository.seedStarterPresetsIfEmpty(profileRegistry.sandboxPackageName)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onEditPreset: (Long) -> Unit,
    onCreatePreset: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenSandboxWithPreset: (Long) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val health by viewModel.permissions.collectAsStateWithLifecycle()
    val runtime by viewModel.runtimeState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    var selectedFilterPkg by remember { mutableStateOf<String?>(null) }
    var pendingConfirm by remember { mutableStateOf<Pair<MessagePreset, RunValidationResult>?>(null) }
    var showMissingPermDialog by remember { mutableStateOf(false) }

    val filteredPresets = remember(presets, selectedFilterPkg) {
        if (selectedFilterPkg == null) presets
        else presets.filter { it.targetPackage == selectedFilterPkg }
    }

    fun launchPreset(preset: MessagePreset) {
        val isSandbox = viewModel.profileRegistry.isSandbox(preset.targetPackage)
        if (!health.allRequiredReady) {
            showMissingPermDialog = true
            return
        }
        val isSms = viewModel.profileRegistry.isSmsApp(preset.targetPackage)
        val validation = viewModel.validateRunConfig(preset, prefs, isSmsTarget = isSms, isSandbox = isSandbox)
        if (!validation.isValid) return
        if (validation.requiresHighCountConfirm || validation.smsUnicodeSegmentWarning) {
            pendingConfirm = preset to validation
            return
        }
        if (isSandbox) {
            onOpenSandboxWithPreset(preset.id)
        } else {
            AutomationForegroundService.launchOverlay(
                context = context,
                presetId = preset.id,
                isSandbox = false,
                openTargetApp = !preset.targetPackage.isNullOrBlank()
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("QueueSend", fontWeight = FontWeight.Bold) },
                actions = {
                    TopStatusPill(
                        health = health,
                        runtime = runtime,
                        onClick = {
                            if (runtime.status == AutomationStatus.RUNNING) {
                                AutomationForegroundService.sendStop(context)
                            } else if (!health.allRequiredReady) {
                                onOpenWizard()
                            }
                        }
                    )
                    Spacer(Modifier.width(12.dp))
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreatePreset,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("New Preset") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!health.allRequiredReady) {
                Surface(
                    color = QueueSendColors.WarningContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = QueueSendColors.Warning)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (!health.accessibilityEnabled) "Accessibility Service is off" else "Finish setup permissions",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenWizard) {
                            Text("Fix")
                        }
                    }
                }
            }

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilterPkg == null,
                    onClick = { selectedFilterPkg = null },
                    label = { Text("All") }
                )
                viewModel.profileRegistry.selectableTargets.take(6).forEach { profile ->
                    FilterChip(
                        selected = selectedFilterPkg == profile.packageName,
                        onClick = {
                            selectedFilterPkg = if (selectedFilterPkg == profile.packageName) null else profile.packageName
                        },
                        label = { Text(profile.displayName) }
                    )
                }
            }

            if (filteredPresets.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text("No message presets yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Create a single repeat or a 2–4+ message serial queue.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onCreatePreset) { Text("Create Preset") }
                            OutlinedButton(onClick = { viewModel.seedStarters() }) { Text("Load Starters") }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredPresets, key = { it.id }) { preset ->
                        PresetCard(
                            preset = preset,
                            targetLabel = viewModel.profileRegistry.displayNameFor(preset.targetPackage),
                            onEdit = { onEditPreset(preset.id) },
                            onLaunch = { launchPreset(preset) },
                            onTestSandbox = { onOpenSandboxWithPreset(preset.id) },
                            onDuplicate = { viewModel.duplicate(preset.id) },
                            onDelete = {
                                viewModel.delete(preset)
                                scope.launch {
                                    val res = snackbarHostState.showSnackbar(
                                        message = "Preset deleted",
                                        actionLabel = "UNDO",
                                        duration = SnackbarDuration.Short
                                    )
                                    if (res == SnackbarResult.ActionPerformed) {
                                        viewModel.undoDelete()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    pendingConfirm?.let { (preset, validation) ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            icon = { Icon(Icons.Rounded.WarningAmber, null, tint = QueueSendColors.Warning) },
            title = { Text("Confirm Auto-Send Run") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Preset: ${preset.name}\nTarget: ${viewModel.profileRegistry.displayNameFor(preset.targetPackage)}\nTotal sends: ${validation.effectiveSendsAfterCap} messages (~${validation.estimatedDurationMs / 1000}s)"
                    )
                    if (validation.requiresHighCountConfirm) {
                        Text(
                            "High send volume (>${prefs.highCountConfirmThreshold}) can trigger spam filters or temporary bans on WhatsApp/Messenger/Telegram.",
                            color = QueueSendColors.Warning,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (validation.exceedsHardCap) {
                        Text(
                            "Capped at your session hard limit of ${prefs.sessionHardCap} sends.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (validation.smsUnicodeSegmentWarning) {
                        Text(
                            "SMS Warning: Bengali/Unicode or emoji text uses 70 chars per SMS segment (max ${validation.maxSmsSegments} segments/msg). Carrier charges may apply.",
                            color = QueueSendColors.StopRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirm = null
                        AutomationForegroundService.launchOverlay(
                            context = context,
                            presetId = preset.id,
                            isSandbox = viewModel.profileRegistry.isSandbox(preset.targetPackage),
                            openTargetApp = !preset.targetPackage.isNullOrBlank() && !viewModel.profileRegistry.isSandbox(preset.targetPackage)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = QueueSendColors.Warning)
                ) {
                    Text("I Understand, Launch")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) { Text("Cancel") }
            }
        )
    }

    if (showMissingPermDialog) {
        AlertDialog(
            onDismissRequest = { showMissingPermDialog = false },
            title = { Text("Setup Needed") },
            text = { Text("Enable Accessibility Service, Floating Overlay, and Notifications before launching the auto-sender pill.") },
            confirmButton = {
                Button(onClick = {
                    showMissingPermDialog = false
                    onOpenWizard()
                }) { Text("Open Setup Wizard") }
            },
            dismissButton = {
                TextButton(onClick = { showMissingPermDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TopStatusPill(
    health: PermissionHealth,
    runtime: AutomationRuntimeState,
    onClick: () -> Unit
) {
    val (bg, fg, label) = when {
        runtime.status == AutomationStatus.RUNNING -> Triple(QueueSendColors.StopRed, MaterialTheme.colorScheme.onError, "STOP ${runtime.sentCount}/${runtime.totalCount}")
        !health.allRequiredReady -> Triple(QueueSendColors.WarningContainer, QueueSendColors.Warning, "⚠ Setup")
        else -> Triple(QueueSendColors.SuccessContainer, QueueSendColors.Success, "● Ready")
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = bg
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            if (runtime.status == AutomationStatus.RUNNING) {
                Icon(Icons.Rounded.Stop, null, tint = fg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PresetCard(
    preset: MessagePreset,
    targetLabel: String,
    onEdit: () -> Unit,
    onLaunch: () -> Unit,
    onTestSandbox: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val msgCount = preset.messages.count { it.isEnabled && it.text.isNotBlank() }
    val totalSends = if (preset.loopMode == LoopMode.FULL_SEQUENCE) {
        msgCount * preset.repeatCount
    } else {
        preset.messages.filter { it.isEnabled && it.text.isNotBlank() }.sumOf { it.perMessageRepeat ?: preset.repeatCount }
    }
    val delayText = String.format(Locale.US, "%.1fs", preset.delayMs / 1000f)
    val preview = preset.messages.firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
    val loopDesc = when {
        msgCount <= 1 -> "Single · 1 msg · ${preset.repeatCount}×"
        preset.loopMode == LoopMode.FULL_SEQUENCE -> "Serial A→B→C · $msgCount msgs · ${preset.repeatCount}× ($totalSends sends)"
        else -> "Per-Msg A→A→B→B · $msgCount msgs · ${preset.repeatCount}× ($totalSends sends)"
    }

    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Preset options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menuExpanded = false; onEdit() })
                        DropdownMenuItem(text = { Text("Test in Sandbox") }, onClick = { menuExpanded = false; onTestSandbox() })
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menuExpanded = false; onDuplicate() })
                        DropdownMenuItem(text = { Text("Delete", color = QueueSendColors.StopRed) }, onClick = { menuExpanded = false; onDelete() })
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "$delayText${if (preset.jitterEnabled) " ±${preset.jitterPercent}%" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(loopDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (preview.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "\"$preview\"",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(onClick = onLaunch) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Launch")
                }
            }
        }
    }
}

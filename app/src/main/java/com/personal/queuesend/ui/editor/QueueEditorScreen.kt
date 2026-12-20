package com.personal.queuesend.ui.editor

import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.personal.queuesend.data.profiles.TargetAppProfileRegistry
import com.personal.queuesend.domain.model.AppCalibration
import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.QueueMessage
import com.personal.queuesend.domain.model.UserPreferences
import com.personal.queuesend.domain.repository.CalibrationRepository
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.domain.repository.PresetRepository
import com.personal.queuesend.domain.usecase.BuildExecutionScheduleUseCase
import com.personal.queuesend.domain.usecase.ComputeDelayUseCase
import com.personal.queuesend.domain.usecase.GraphemeCounter
import com.personal.queuesend.domain.usecase.ValidateRunConfigUseCase
import com.personal.queuesend.ui.theme.QueueSendColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class EditorUiState(
    val id: Long = 0L,
    val name: String = "",
    val targetPackage: String? = null,
    val messages: List<String> = listOf(""),
    val loopMode: LoopMode = LoopMode.FULL_SEQUENCE,
    val repeatCount: Int = 5,
    val delayMs: Long = 2500L,
    val jitterEnabled: Boolean = true,
    val jitterPercent: Int = 25,
    val createdAt: Long = System.currentTimeMillis(),
    val isLoaded: Boolean = false,
    val isDirty: Boolean = false,
    val errorText: String? = null
)

@HiltViewModel
class QueueEditorViewModel @Inject constructor(
    private val presetRepository: PresetRepository,
    private val calibrationRepository: CalibrationRepository,
    private val preferencesRepository: PreferencesRepository,
    val profileRegistry: TargetAppProfileRegistry,
    val computeDelay: ComputeDelayUseCase,
    val buildSchedule: BuildExecutionScheduleUseCase,
    val validateRunConfig: ValidateRunConfigUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    val prefs: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val calibrations: StateFlow<List<AppCalibration>> = calibrationRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun load(presetId: Long?) {
        if (_state.value.isLoaded) return
        if (presetId == null) {
            _state.value = EditorUiState(
                targetPackage = profileRegistry.sandboxPackageName,
                isLoaded = true
            )
            return
        }
        viewModelScope.launch {
            val p = presetRepository.getById(presetId)
            if (p != null) {
                _state.value = EditorUiState(
                    id = p.id,
                    name = p.name,
                    targetPackage = p.targetPackage,
                    messages = p.messages.sortedBy { it.orderIndex }.map { it.text }.ifEmpty { listOf("") },
                    loopMode = p.loopMode,
                    repeatCount = p.repeatCount,
                    delayMs = p.delayMs,
                    jitterEnabled = p.jitterEnabled,
                    jitterPercent = p.jitterPercent,
                    createdAt = p.createdAt,
                    isLoaded = true
                )
            } else {
                _state.value = EditorUiState(targetPackage = profileRegistry.sandboxPackageName, isLoaded = true)
            }
        }
    }

    fun update(transform: (EditorUiState) -> EditorUiState) {
        _state.value = transform(_state.value).copy(isDirty = true, errorText = null)
    }

    fun moveMessage(from: Int, to: Int) {
        val list = _state.value.messages.toMutableList()
        if (from !in list.indices || to !in list.indices) return
        val item = list.removeAt(from)
        list.add(to, item)
        update { it.copy(messages = list) }
    }

    fun resetCalibration(packageName: String) {
        viewModelScope.launch { calibrationRepository.deleteByPackage(packageName) }
    }

    fun saveAndReturn(onSaved: (Long) -> Unit) {
        val s = _state.value
        val nonBlank = s.messages.map { it.trimEnd() }.filter { it.isNotBlank() }
        if (nonBlank.isEmpty()) {
            _state.value = s.copy(errorText = "Add at least one non-empty message.")
            return
        }
        val finalName = s.name.trim().ifBlank { "Preset (${nonBlank.size} msg)" }
        viewModelScope.launch {
            val preset = MessagePreset(
                id = s.id,
                name = finalName,
                targetPackage = s.targetPackage,
                loopMode = s.loopMode,
                repeatCount = s.repeatCount.coerceAtLeast(1),
                delayMs = s.delayMs,
                jitterEnabled = s.jitterEnabled,
                jitterPercent = s.jitterPercent,
                messages = nonBlank.mapIndexed { idx, txt ->
                    QueueMessage(orderIndex = idx, text = txt)
                },
                createdAt = s.createdAt
            )
            val id = presetRepository.save(preset)
            _state.value = s.copy(id = id, isDirty = false)
            onSaved(id)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueEditorScreen(
    presetId: Long?,
    onBack: () -> Unit,
    onTestInSandbox: (Long) -> Unit,
    onSavedAndGo: () -> Unit,
    viewModel: QueueEditorViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val calibrations by viewModel.calibrations.collectAsStateWithLifecycle()
    var showDiscardDialog by remember { mutableStateOf(false) }

    LaunchedEffect(presetId) { viewModel.load(presetId) }

    BackHandler(enabled = state.isDirty) {
        showDiscardDialog = true
    }

    val isSandbox = viewModel.profileRegistry.isSandbox(state.targetPackage)
    val isSms = viewModel.profileRegistry.isSmsApp(state.targetPackage)
    val floorMs = viewModel.computeDelay.effectiveFloorMs(isSandbox, prefs.minDelayFloorMs)
    val effectiveDelayMs = state.delayMs.coerceAtLeast(floorMs)
    val delayRange = viewModel.computeDelay.computeDelayRangeMs(
        baseDelayMs = effectiveDelayMs,
        jitterEnabled = state.jitterEnabled,
        jitterPercent = state.jitterPercent,
        isSandbox = isSandbox,
        configuredFloorMs = prefs.minDelayFloorMs
    )

    val tempPreset = MessagePreset(
        id = state.id,
        name = state.name,
        targetPackage = state.targetPackage,
        loopMode = state.loopMode,
        repeatCount = state.repeatCount,
        delayMs = effectiveDelayMs,
        jitterEnabled = state.jitterEnabled,
        jitterPercent = state.jitterPercent,
        messages = state.messages.mapIndexed { idx, txt -> QueueMessage(orderIndex = idx, text = txt) }
    )
    val validation = viewModel.validateRunConfig(tempPreset, prefs, isSmsTarget = isSms, isSandbox = isSandbox)
    val previewSteps = remember(state.messages, state.loopMode, state.repeatCount, prefs.sessionHardCap) {
        viewModel.buildSchedule(tempPreset, sessionHardCap = minOf(prefs.sessionHardCap, 16))
    }
    val hasCalibForTarget = state.targetPackage != null && calibrations.any { it.packageName == state.targetPackage }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (presetId == null) "New Preset" else "Edit Preset") },
                navigationIcon = {
                    IconButton(onClick = { if (state.isDirty) showDiscardDialog = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.saveAndReturn { onSavedAndGo() } }) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        bottomBar = {
            Surface(shadowElevation = 6.dp) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.saveAndReturn { savedId -> onTestInSandbox(savedId) } },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test Sandbox", maxLines = 1)
                    }
                    Button(
                        onClick = { viewModel.saveAndReturn { onSavedAndGo() } },
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Save & Go")
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            state.errorText?.let { err ->
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp).fillMaxWidth()
                    )
                }
            }

            OutlinedTextField(
                value = state.name,
                onValueChange = { v -> viewModel.update { it.copy(name = v) } },
                label = { Text("Preset Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Target App selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Target App", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    viewModel.profileRegistry.selectableTargets.forEach { profile ->
                        FilterChip(
                            selected = state.targetPackage == profile.packageName,
                            onClick = { viewModel.update { it.copy(targetPackage = profile.packageName) } },
                            label = { Text(profile.displayName) }
                        )
                    }
                    FilterChip(
                        selected = state.targetPackage == null,
                        onClick = { viewModel.update { it.copy(targetPackage = null) } },
                        label = { Text("Any App") }
                    )
                }
                if (hasCalibForTarget && state.targetPackage != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = QueueSendColors.Success, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Manual target calibrated", style = MaterialTheme.typography.bodySmall, color = QueueSendColors.Success)
                        TextButton(onClick = { viewModel.resetCalibration(state.targetPackage!!) }) {
                            Text("Reset")
                        }
                    }
                }
            }

            // Messages list
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Messages (${state.messages.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(
                        onClick = { viewModel.update { it.copy(messages = it.messages + "") } }
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Msg")
                    }
                }

                state.messages.forEachIndexed { idx, msgText ->
                    val graphemeCount = GraphemeCounter.count(msgText)
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "#${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Row {
                                    IconButton(
                                        onClick = { viewModel.moveMessage(idx, idx - 1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(34.dp)
                                    ) { Icon(Icons.Rounded.ArrowUpward, "Move up", modifier = Modifier.size(18.dp)) }
                                    IconButton(
                                        onClick = { viewModel.moveMessage(idx, idx + 1) },
                                        enabled = idx < state.messages.lastIndex,
                                        modifier = Modifier.size(34.dp)
                                    ) { Icon(Icons.Rounded.ArrowDownward, "Move down", modifier = Modifier.size(18.dp)) }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                            if (!clipText.isNullOrEmpty()) {
                                                val updated = state.messages.toMutableList()
                                                updated[idx] = clipText
                                                viewModel.update { it.copy(messages = updated) }
                                            }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) { Icon(Icons.Rounded.ContentPaste, "Paste", modifier = Modifier.size(18.dp)) }
                                    if (state.messages.size > 1) {
                                        IconButton(
                                            onClick = {
                                                val updated = state.messages.toMutableList().apply { removeAt(idx) }
                                                viewModel.update { it.copy(messages = updated) }
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) { Icon(Icons.Rounded.Close, "Remove message", modifier = Modifier.size(18.dp)) }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = msgText,
                                onValueChange = { newVal ->
                                    val updated = state.messages.toMutableList()
                                    updated[idx] = newVal
                                    viewModel.update { it.copy(messages = updated) }
                                },
                                placeholder = { Text("Type English, Banglish, or বাংলা message...") },
                                minLines = 2,
                                maxLines = 5,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "$graphemeCount chars",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.End).padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            // Live Order Preview strip
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Order Preview · Total: ${validation.effectiveSendsAfterCap} sends (~${validation.estimatedDurationMs / 1000}s)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (previewSteps.isEmpty()) {
                        Text("Add message text to preview send order", style = MaterialTheme.typography.bodySmall)
                    } else {
                        val previewChain = previewSteps.joinToString(" → ") { "#${it.messageIndex + 1}" }
                        val suffix = if (validation.effectiveSendsAfterCap > previewSteps.size) " ..." else ""
                        Text(
                            text = previewChain + suffix,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (validation.smsUnicodeSegmentWarning) {
                        Text(
                            "⚠ SMS Unicode/Bengali: 70 chars per segment (up to ${validation.maxSmsSegments} segments/msg).",
                            style = MaterialTheme.typography.labelSmall,
                            color = QueueSendColors.Warning
                        )
                    }
                }
            }

            // Loop Mode Toggle (for 2+ messages)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Loop Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                if (validation.activeMessageCount >= 2) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = state.loopMode == LoopMode.FULL_SEQUENCE,
                            onClick = { viewModel.update { it.copy(loopMode = LoopMode.FULL_SEQUENCE) } },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text("Full Loop (A→B→C)")
                        }
                        SegmentedButton(
                            selected = state.loopMode == LoopMode.PER_MESSAGE,
                            onClick = { viewModel.update { it.copy(loopMode = LoopMode.PER_MESSAGE) } },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text("Per Msg (A→A→B→B)")
                        }
                    }
                } else {
                    Text(
                        "Add a 2nd message to enable serial loop modes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Repeat count
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Repeat Count", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = { viewModel.update { it.copy(repeatCount = (it.repeatCount - 1).coerceAtLeast(1)) } }) {
                        Icon(Icons.Rounded.Remove, null)
                    }
                    OutlinedTextField(
                        value = state.repeatCount.toString(),
                        onValueChange = { str ->
                            val n = str.filter { it.isDigit() }.toIntOrNull()
                            if (n != null) {
                                viewModel.update { it.copy(repeatCount = n.coerceIn(1, prefs.sessionHardCap)) }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(88.dp)
                    )
                    OutlinedButton(onClick = { viewModel.update { it.copy(repeatCount = (it.repeatCount + 1).coerceAtMost(prefs.sessionHardCap)) } }) {
                        Icon(Icons.Rounded.Add, null)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 5, 10, 20, 50).forEach { quick ->
                        FilterChip(
                            selected = state.repeatCount == quick,
                            onClick = { viewModel.update { it.copy(repeatCount = quick) } },
                            label = { Text("$quick") }
                        )
                    }
                }
            }

            // Delay & Jitter
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delay Between Messages", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        String.format(Locale.US, "%.1fs", effectiveDelayMs / 1000f),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = effectiveDelayMs.toFloat(),
                    onValueChange = { viewModel.update { st -> st.copy(delayMs = (it / 100f).toLong() * 100L) } },
                    valueRange = floorMs.toFloat()..30_000f
                )
                if (!isSandbox && effectiveDelayMs < 1500L) {
                    Text(
                        "⚠ Fast delays (<1.5s) increase spam/rate-limit risk.",
                        style = MaterialTheme.typography.labelSmall,
                        color = QueueSendColors.Warning
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Random human-like jitter (±${state.jitterPercent}%)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            String.format(
                                Locale.US,
                                "Effective window: %.1fs – %.1fs",
                                delayRange.first / 1000f,
                                delayRange.last / 1000f
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.jitterEnabled,
                        onCheckedChange = { v -> viewModel.update { it.copy(jitterEnabled = v) } }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved changes?") },
            text = { Text("You have unsaved edits in this preset.") },
            confirmButton = {
                Button(onClick = { viewModel.saveAndReturn { onSavedAndGo() } }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false; onBack() }) { Text("Discard") }
            }
        )
    }
}

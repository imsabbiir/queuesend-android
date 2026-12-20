package com.personal.queuesend.ui.sandbox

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.SandboxTestTags
import com.personal.queuesend.domain.repository.PresetRepository
import com.personal.queuesend.engine.safety.PermissionInspector
import com.personal.queuesend.engine.service.AutomationForegroundService
import com.personal.queuesend.ui.theme.QueueSendColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class SandboxMessage(
    val id: Long,
    val text: String,
    val timestampMs: Long,
    val deltaFromPrevMs: Long?
)

@HiltViewModel
class TestChatViewModel @Inject constructor(
    presetRepository: PresetRepository,
    val permissionInspector: PermissionInspector
) : ViewModel() {

    val presets: StateFlow<List<MessagePreset>> = presetRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _messages = MutableStateFlow<List<SandboxMessage>>(emptyList())
    val messages: StateFlow<List<SandboxMessage>> = _messages.asStateFlow()

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    private val _mimicHiddenSend = MutableStateFlow(true)
    val mimicHiddenSend: StateFlow<Boolean> = _mimicHiddenSend.asStateFlow()

    private var nextId = 1L

    fun onDraftChange(value: String) {
        _draft.value = value
    }

    fun toggleMimic(value: Boolean) {
        _mimicHiddenSend.value = value
    }

    fun sendCurrent() {
        val txt = _draft.value
        if (txt.isBlank()) return
        val now = System.currentTimeMillis()
        val prev = _messages.value.lastOrNull()?.timestampMs
        val delta = prev?.let { (now - it).coerceAtLeast(0L) }
        _messages.value = _messages.value + SandboxMessage(
            id = nextId++,
            text = txt,
            timestampMs = now,
            deltaFromPrevMs = delta
        )
        _draft.value = ""
    }

    fun clearHistory() {
        _messages.value = emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun TestChatScreen(
    preselectPresetId: Long?,
    onPreselectConsumed: () -> Unit,
    viewModel: TestChatViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val mimicHiddenSend by viewModel.mimicHiddenSend.collectAsStateWithLifecycle()
    val health by viewModel.permissionInspector.status.collectAsStateWithLifecycle()

    var selectedPresetId by remember { mutableStateOf<Long?>(null) }
    var presetDropdownOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    LaunchedEffect(preselectPresetId, presets) {
        if (preselectPresetId != null && presets.any { it.id == preselectPresetId }) {
            selectedPresetId = preselectPresetId
            onPreselectConsumed()
        } else if (selectedPresetId == null && presets.isNotEmpty()) {
            selectedPresetId = presets.first().id
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val activePreset = presets.firstOrNull { it.id == selectedPresetId } ?: presets.firstOrNull()
    val avgGapSec = remember(messages) {
        val deltas = messages.mapNotNull { it.deltaFromPrevMs }
        if (deltas.isEmpty()) null else deltas.average() / 1000.0
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Test Chat Sandbox", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "100% offline mock chat · Zero ban risk",
                            style = MaterialTheme.typography.labelSmall,
                            color = QueueSendColors.Success
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.clearHistory() }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear history")
                    }
                    FilledTonalButton(
                        onClick = {
                            val p = activePreset ?: return@FilledTonalButton
                            AutomationForegroundService.launchOverlay(
                                context = context,
                                presetId = p.id,
                                isSandbox = true,
                                openTargetApp = false
                            )
                        },
                        enabled = activePreset != null && health.overlayGranted
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Load Pill")
                    }
                    Spacer(Modifier.width(8.dp))
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Controls strip
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { presetDropdownOpen = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    activePreset?.name ?: "No presets yet",
                                    maxLines = 1
                                )
                            }
                            DropdownMenu(
                                expanded = presetDropdownOpen,
                                onDismissRequest = { presetDropdownOpen = false }
                            ) {
                                presets.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.name) },
                                        onClick = {
                                            selectedPresetId = p.id
                                            presetDropdownOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Mimic hidden Send icon (WhatsApp)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Switch(
                            checked = mimicHiddenSend,
                            onCheckedChange = { viewModel.toggleMimic(it) },
                            modifier = Modifier.testTag(SandboxTestTags.MIMIC_TOGGLE)
                        )
                    }
                    Text(
                        text = "Sent: ${messages.size} · Avg Gap: ${avgGapSec?.let { String.format(Locale.US, "%.2fs", it) } ?: "—"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Message feed
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag(SandboxTestTags.MESSAGE_LIST)
            ) {
                item {
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Text(
                            text = "Safe Sandbox! Tap \"Load Pill\" above, then press ▶ on the floating pill to verify serial order, Bengali Unicode text, delay/jitter, Pause, and emergency Stop.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                itemsIndexed(messages, key = { _, m -> m.id }) { idx, msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = "#${idx + 1}  ${msg.text}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(2.dp))
                                val deltaText = msg.deltaFromPrevMs?.let {
                                    String.format(Locale.US, "+%.2fs · ", it / 1000f)
                                }.orEmpty()
                                Text(
                                    text = "$deltaText${timeFormatter.format(Date(msg.timestampMs))}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }
                }
            }

            // Real accessible composer bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { viewModel.onDraftChange(it) },
                    placeholder = { Text("Type a test message...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(SandboxTestTags.INPUT)
                )

                val showMic = mimicHiddenSend && draft.isBlank()
                if (showMic) {
                    FilledIconButton(
                        onClick = { /* Mimic WhatsApp Mic — inert */ },
                        enabled = false,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier
                            .size(50.dp)
                            .semantics { contentDescription = "Voice message" }
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Voice message")
                    }
                } else {
                    FilledIconButton(
                        onClick = { viewModel.sendCurrent() },
                        enabled = draft.isNotBlank(),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag(SandboxTestTags.SEND_BTN)
                            .semantics { contentDescription = "Send" }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }
}

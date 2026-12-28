package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AssistantSettings
import com.example.data.ConversationMessageEntity
import com.example.tools.AssistantPhase
import com.example.tools.AttachedMedia
import com.example.tools.DeviceTelemetry
import com.example.tools.ExecutionStatus
import com.example.tools.MemorySuggestion
import com.example.tools.ToolExecutionResult
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.adaptiveBodyFont

@Composable
fun CoreScreen(
    settings: AssistantSettings,
    phase: AssistantPhase,
    statusLine: String,
    partialTranscript: String,
    amplitude: Float,
    isSpeaking: Boolean,
    errorText: String?,
    telemetry: DeviceTelemetry,
    accessibilityConnected: Boolean,
    foregroundServiceRunning: Boolean,
    messages: List<ConversationMessageEntity>,
    lastToolTrace: List<ToolExecutionResult>,
    pendingMemory: MemorySuggestion?,
    attachedMedia: AttachedMedia?,
    draftInput: String? = null,
    onConsumeDraft: () -> Unit = {},
    onEditMessage: (String) -> Unit = {},
    onToggleBgMic: () -> Unit = {},
    onOrbClick: () -> Unit,
    onStopSpeech: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onInspectScreen: () -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onLaunchDocPicker: () -> Unit,
    onClearAttachment: () -> Unit,
    onQuickTool: (String, Map<String, String>) -> Unit,
    onApproveMemory: () -> Unit,
    onDismissMemory: () -> Unit,
    onDismissError: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val previewMessages = remember(messages) { messages.takeLast(6) }

    LaunchedEffect(draftInput) {
        if (!draftInput.isNullOrBlank()) {
            inputText = draftInput
            onConsumeDraft()
        }
    }

    LaunchedEffect(previewMessages.size) {
        if (previewMessages.isNotEmpty()) {
            listState.animateScrollToItem(previewMessages.lastIndex)
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_jarvis_backdrop_1798450445344)
    } else {
        null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Atmospheric generated HUD backdrop
        AsyncImage(
            model = R.drawable.img_jarvis_backdrop_1798450445344,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alpha = 0.62f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            VoidBlack.copy(alpha = 0.35f),
                            VoidBlack.copy(alpha = 0.65f),
                            VoidBlack.copy(alpha = 0.94f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top HUD Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.assistantName.uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "WAKE: \"${settings.wakeWord}\" • ${settings.languageMode.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onToggleBgMic)
                            .testTag("toggle_bg_mic_pill"),
                        contentAlignment = Alignment.Center
                    ) {
                        StatusBadge(
                            label = if (foregroundServiceRunning) "BG MIC" else "BG OFF",
                            color = if (foregroundServiceRunning) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        label = phaseLabel(phase),
                        color = phaseAccentColor(phase)
                    )
                }
            }

            // Live Mini Telemetry Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    text = "${telemetry.batteryPercent}%",
                    tint = if (telemetry.batteryPercent <= 20) StatusCoral else StatusEmerald
                )
                TelemetryChip(
                    icon = Icons.Rounded.Wifi,
                    text = telemetry.networkType,
                    tint = ElectricCyan
                )
                TelemetryChip(
                    icon = Icons.Rounded.Memory,
                    text = "%.1f GB RAM".format(telemetry.availableRamGb),
                    tint = NeonViolet
                )
                TelemetryChip(
                    icon = Icons.Rounded.Visibility,
                    text = if (accessibilityConnected) "Screen Ready" else "Screen Off",
                    tint = if (accessibilityConnected) StatusEmerald else StatusAmber
                )
            }

            // Main scrollable response + orb stage
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item(key = "orb_stage") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        JarvisCoreOrb(
                            phase = phase,
                            amplitude = amplitude,
                            onClick = {
                                if (isSpeaking) onStopSpeech() else onOrbClick()
                            }
                        )
                        AudioWaveformVisualizer(
                            phase = phase,
                            amplitude = amplitude,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        val displayStatus = when {
                            partialTranscript.isNotBlank() -> partialTranscript
                            statusLine.isBlank() || statusLine.equals("Completed", ignoreCase = true) -> ""
                            phase == AssistantPhase.IDLE -> ""
                            else -> statusLine
                        }
                        if (displayStatus.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = displayStatus,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = adaptiveBodyFont(displayStatus)
                                ),
                                color = if (phase == AssistantPhase.ERROR) StatusCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Error banner (transparent error surfacing, never silent mock fallback!)
                if (!errorText.isNullOrBlank()) {
                    item(key = "error_banner") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = StatusCoral.copy(alpha = 0.65f),
                            containerColor = StatusCoral.copy(alpha = 0.12f),
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = errorText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusCoral,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissError,
                                    modifier = Modifier.testTag("dismiss_error_button")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = StatusCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Memory approval banner
                if (pendingMemory != null) {
                    item(key = "memory_banner") {
                        MemoryApprovalBanner(
                            suggestion = pendingMemory,
                            onApprove = onApproveMemory,
                            onDismiss = onDismissMemory
                        )
                    }
                }

                // Live tool execution trace chips
                if (lastToolTrace.isNotEmpty()) {
                    item(key = "tool_trace") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            lastToolTrace.forEach { trace ->
                                val tint = when (trace.status) {
                                    ExecutionStatus.SUCCESS -> StatusEmerald
                                    ExecutionStatus.OPENED -> ElectricCyan
                                    ExecutionStatus.NEEDS_PERMISSION -> StatusAmber
                                    else -> StatusCoral
                                }
                                StatusBadge(
                                    label = "${trace.toolName} • ${trace.status.name}",
                                    color = tint
                                )
                            }
                        }
                    }
                }

                // Quick real Android action chips
                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickCommandPill(Icons.Rounded.CameraAlt, "Camera") {
                            onQuickTool("open_camera", mapOf("mode" to "photo", "facing" to "rear"))
                        }
                        QuickCommandPill(Icons.Rounded.PhotoLibrary, "Gallery") {
                            onQuickTool("open_gallery", emptyMap())
                        }
                        QuickCommandPill(Icons.Rounded.PlayArrow, "YouTube") {
                            onQuickTool("search_youtube", mapOf("query" to "Bengali song"))
                        }
                        QuickCommandPill(Icons.Rounded.Settings, "Wi-Fi") {
                            onQuickTool("open_settings", mapOf("section" to "wifi"))
                        }
                        QuickCommandPill(Icons.Rounded.QrCodeScanner, "Screen AI") {
                            onInspectScreen()
                        }
                    }
                }

                if (previewMessages.isEmpty()) {
                    item(key = "empty_hints") {
                        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                            Text(
                                text = "Try speaking or typing in বাংলা or English:",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "• \"Open Facebook\" or \"ফেসবুক খোলো\"\n" +
                                    "• \"Find a Bengali song on YouTube\"\n" +
                                    "• \"Send my father a WhatsApp saying I'll be home soon\"\n" +
                                    "• \"Create an alarm for 7:00 AM\"\n" +
                                    "• \"Jarvis, look at my screen\"",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = adaptiveBodyFont("ফেসবুক")
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(previewMessages, key = { it.id }) { msg ->
                        ChatBubble(
                            message = msg,
                            onEditMessage = { text ->
                                inputText = text
                                onEditMessage(text)
                            }
                        )
                    }
                }
            }

            // Attached media pill
            AnimatedVisibility(visible = attachedMedia != null) {
                attachedMedia?.let { media ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = media.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearAttachment) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove attachment", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Floating Command Composer
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onLaunchPhotoPicker,
                        modifier = Modifier.testTag("attach_photo_button")
                    ) {
                        Icon(
                            Icons.Rounded.PhotoLibrary,
                            contentDescription = stringResource(R.string.action_attach),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onLaunchDocPicker,
                        modifier = Modifier.testTag("attach_doc_button")
                    ) {
                        Icon(
                            Icons.Rounded.AttachFile,
                            contentDescription = "Open PDF or document",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                stringResource(R.string.input_placeholder),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = adaptiveBodyFont("বাংলা")
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_text_input"),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = adaptiveBodyFont(inputText)
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (inputText.isNotBlank() || attachedMedia != null) {
                                onSubmitCommand(inputText)
                                inputText = ""
                            }
                        })
                    )
                    if (inputText.isNotBlank() || attachedMedia != null) {
                        IconButton(
                            onClick = {
                                onSubmitCommand(inputText)
                                inputText = ""
                            },
                            modifier = Modifier
                                .background(ElectricCyan, CircleShape)
                                .testTag("send_command_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.action_send),
                                tint = VoidBlack,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onOrbClick,
                            modifier = Modifier
                                .background(ElectricCyan.copy(alpha = 0.18f), CircleShape)
                                .testTag("mic_composer_button")
                        ) {
                            Icon(
                                Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.action_speak),
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(icon: ImageVector, text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun QuickCommandPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("quick_pill_${label.lowercase().replace(' ', '_')}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun ChatBubble(
    message: ConversationMessageEntity,
    onEditMessage: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val isUser = message.role == "user"
    val alignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val containerColor = when {
        isUser -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
        message.executionStatus == "FAILED" -> StatusCoral.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
    }
    val borderColor = when {
        isUser -> ElectricCyan.copy(alpha = 0.35f)
        message.executionStatus == "FAILED" -> StatusCoral.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 2.dp)) {
                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = adaptiveBodyFont(message.text)
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!message.executionStatus.isNullOrBlank()) {
                            val badgeColor = when (message.executionStatus) {
                                "SUCCESS" -> StatusEmerald
                                "OPENED" -> ElectricCyan
                                "FAILED" -> StatusCoral
                                "CANCELLED" -> StatusAmber
                                else -> NeonViolet
                            }
                            StatusBadge(label = message.executionStatus, color = badgeColor)
                        }
                        if (!message.toolSummary.isNullOrBlank()) {
                            Text(
                                text = message.toolSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isUser && onEditMessage != null) {
                            IconButton(
                                onClick = { onEditMessage(message.text) },
                                modifier = Modifier.testTag("edit_message_button_${message.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit and resend message",
                                    tint = ElectricCyan.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Jarvis message", message.text))
                                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("copy_message_button_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy message",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

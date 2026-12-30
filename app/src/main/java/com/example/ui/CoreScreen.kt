package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val ChatUserBubbleNavy = Color(0xFF0B1F56)
private val ChatComposerSurface = Color(0xFF1A1D24)
private val ChatPopoverSurface = Color(0xFF20242C)
private val ChatPopoverIconBg = Color(0xFF323741)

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
    handsFreeActive: Boolean = false,
    thinkHarder: Boolean = false,
    draftInput: String? = null,
    onConsumeDraft: () -> Unit = {},
    onEditMessage: (String) -> Unit = {},
    onToggleBgMic: () -> Unit = {},
    onToggleThinkHarder: () -> Unit = {},
    onSpeakMessage: (String, String) -> Unit = { _, _ -> },
    onRegenerateMessage: (String?) -> Unit = {},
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
    var showPlusMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(draftInput) {
        if (!draftInput.isNullOrBlank()) {
            inputText = draftInput
            onConsumeDraft()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val orbSize by animateDpAsState(
        targetValue = if (messages.isEmpty()) 176.dp else 102.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 260f),
        label = "orb_size"
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_jarvis_backdrop_1798450445344)
    } else {
        null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle deep dark ChatGPT-inspired backdrop with soft Jarvis glow
        AsyncImage(
            model = R.drawable.img_jarvis_backdrop_1798450445344,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alpha = 0.28f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF04060B).copy(alpha = 0.72f),
                            Color(0xFF030509).copy(alpha = 0.88f),
                            Color(0xFF020306).copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal ChatGPT-style Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.assistantName.uppercase(),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val s = LocalAppStrings.current
                    val subtitle = buildString {
                        append(settings.languageMode.label)
                        if (thinkHarder) append(" • ${s.thinkHarder}")
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (thinkHarder) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val sBadges = LocalAppStrings.current
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onToggleBgMic)
                            .testTag("toggle_bg_mic_pill"),
                        contentAlignment = Alignment.Center
                    ) {
                        StatusBadge(
                            label = if (foregroundServiceRunning) sBadges.bgMicOn else sBadges.bgMicOff,
                            color = if (foregroundServiceRunning) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        label = when {
                            handsFreeActive && phase == AssistantPhase.IDLE -> sBadges.micOn
                            else -> phaseLabel(phase)
                        },
                        color = if (handsFreeActive && phase == AssistantPhase.IDLE) StatusEmerald else phaseAccentColor(phase)
                    )
                }
            }

            // Pinned glowing orb stage so user can tap once for latched hands-free ON/OFF anytime
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (messages.isEmpty()) 8.dp else 0.dp, bottom = 2.dp)
            ) {
                JarvisCoreOrb(
                    phase = phase,
                    amplitude = amplitude,
                    sizeDp = orbSize,
                    handsFreeActive = handsFreeActive,
                    onClick = onOrbClick
                )
                AnimatedVisibility(
                    visible = phase == AssistantPhase.LISTENING || phase == AssistantPhase.SPEAKING || handsFreeActive
                ) {
                    AudioWaveformVisualizer(
                        phase = phase,
                        amplitude = amplitude,
                        modifier = Modifier
                            .padding(horizontal = 36.dp)
                            .height(22.dp)
                    )
                }
                val sLive = LocalAppStrings.current
                val liveLine = when {
                    partialTranscript.isNotBlank() -> partialTranscript
                    phase == AssistantPhase.THINKING -> statusLine
                    phase == AssistantPhase.EXECUTING -> statusLine
                    phase == AssistantPhase.ERROR -> statusLine
                    handsFreeActive && phase == AssistantPhase.IDLE -> sLive.homeHandsFreeOn
                    handsFreeActive && phase == AssistantPhase.LISTENING -> sLive.listeningNow
                    else -> ""
                }
                if (liveLine.isNotBlank() && !liveLine.equals("Completed", ignoreCase = true)) {
                    Text(
                        text = liveLine,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = adaptiveBodyFont(liveLine)
                        ),
                        color = when {
                            phase == AssistantPhase.ERROR -> StatusCoral
                            handsFreeActive -> ElectricCyan
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                    )
                }
            }

            // Error banner (transparent error display)
            if (!errorText.isNullOrBlank()) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    borderColor = StatusCoral.copy(alpha = 0.6f),
                    containerColor = StatusCoral.copy(alpha = 0.12f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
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
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = StatusCoral,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Memory suggestion approval banner
            if (pendingMemory != null) {
                Box(modifier = Modifier.padding(vertical = 4.dp)) {
                    MemoryApprovalBanner(
                        suggestion = pendingMemory,
                        onApprove = onApproveMemory,
                        onDismiss = onDismissMemory
                    )
                }
            }

            // Clean ChatGPT-style conversation stream
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (messages.isEmpty()) {
                    item(key = "empty_hints") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "বলুন বা লিখুন — বাংলা বা English",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = adaptiveBodyFont("বাংলা")
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "অরবে একবার চাপ দিলে মাইক চালু থাকবে—বন্ধ না করা পর্যন্ত ব্যাকগ্রাউন্ডেও শুনবে।",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = adaptiveBodyFont("অরবে")
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    itemsIndexed(messages, key = { _, msg -> msg.id }) { idx, msg ->
                        val precedingUserPrompt = if (msg.role != "user") {
                            messages.subList(0, idx).lastOrNull { it.role == "user" }?.text
                        } else null
                        ChatBubble(
                            message = msg,
                            onEditMessage = { text ->
                                inputText = text
                                onEditMessage(text)
                            },
                            onSpeakMessage = onSpeakMessage,
                            onRegenerate = if (msg.role != "user" && msg.executionStatus != "CANCELLED") {
                                { onRegenerateMessage(precedingUserPrompt) }
                            } else null
                        )
                    }
                }
            }

            // Subtle tool execution trace chips only right after a tool runs
            if (lastToolTrace.isNotEmpty() && phase != AssistantPhase.IDLE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lastToolTrace.forEach { trace ->
                        val tint = when (trace.status) {
                            ExecutionStatus.SUCCESS -> StatusEmerald
                            ExecutionStatus.OPENED -> ElectricCyan
                            ExecutionStatus.NEEDS_PERMISSION -> StatusAmber
                            else -> StatusCoral
                        }
                        StatusBadge(label = "${trace.toolName} • ${trace.status.name}", color = tint)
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
                        shape = RoundedCornerShape(16.dp),
                        color = ChatComposerSurface,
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

            // Floating ChatGPT-style Pill Composer ([ + ]  Ask Jarvis  [ Mic / Send ])
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = ChatComposerSurface,
                    border = BorderStroke(
                        1.dp,
                        when {
                            handsFreeActive -> ElectricCyan.copy(alpha = 0.65f)
                            thinkHarder -> NeonViolet.copy(alpha = 0.55f)
                            else -> Color.White.copy(alpha = 0.10f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            IconButton(
                                onClick = { showPlusMenu = true },
                                modifier = Modifier.testTag("plus_menu_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "More tools and attachments",
                                    tint = if (thinkHarder) ElectricCyan else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // ChatGPT-style floating attachment & tools menu
                            DropdownMenu(
                                expanded = showPlusMenu,
                                onDismissRequest = { showPlusMenu = false },
                                offset = DpOffset(x = 0.dp, y = (-8).dp),
                                shape = RoundedCornerShape(24.dp),
                                containerColor = ChatPopoverSurface
                            ) {
                                PopoverMenuItem(
                                    icon = Icons.Rounded.CameraAlt,
                                    label = "Camera",
                                    onClick = {
                                        showPlusMenu = false
                                        onQuickTool("open_camera", mapOf("mode" to "photo", "facing" to "rear"))
                                    }
                                )
                                PopoverMenuItem(
                                    icon = Icons.Rounded.PhotoLibrary,
                                    label = "Photos",
                                    onClick = {
                                        showPlusMenu = false
                                        onLaunchPhotoPicker()
                                    }
                                )
                                PopoverMenuItem(
                                    icon = Icons.Rounded.AttachFile,
                                    label = "Files",
                                    onClick = {
                                        showPlusMenu = false
                                        onLaunchDocPicker()
                                    }
                                )
                                PopoverMenuItem(
                                    icon = Icons.Rounded.Visibility,
                                    label = "Screen AI",
                                    onClick = {
                                        showPlusMenu = false
                                        onInspectScreen()
                                    }
                                )
                                PopoverMenuItem(
                                    icon = Icons.Rounded.Speed,
                                    label = "Think harder",
                                    highlighted = thinkHarder,
                                    trailingCheck = thinkHarder,
                                    onClick = {
                                        showPlusMenu = false
                                        onToggleThinkHarder()
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    text = if (thinkHarder) "Ask ${settings.assistantName} (Deep)…" else "Ask ${settings.assistantName}…",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = adaptiveBodyFont("বাংলা")
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    .background(Color.White, CircleShape)
                                    .testTag("send_command_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send command",
                                    tint = VoidBlack,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onOrbClick,
                                modifier = Modifier
                                    .background(
                                        if (handsFreeActive) ElectricCyan else Color.Transparent,
                                        CircleShape
                                    )
                                    .testTag("mic_composer_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Mic,
                                    contentDescription = if (handsFreeActive) "Stop hands-free listening" else "Start hands-free listening",
                                    tint = if (handsFreeActive) VoidBlack else Color.White,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopoverMenuItem(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    trailingCheck: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .widthIn(min = 210.dp)
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    if (highlighted) ElectricCyan.copy(alpha = 0.22f) else ChatPopoverIconBg,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) ElectricCyan else Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = if (highlighted) ElectricCyan else Color.White,
            modifier = Modifier.weight(1f)
        )
        if (trailingCheck) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Active",
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatBubble(
    message: ConversationMessageEntity,
    onEditMessage: ((String) -> Unit)? = null,
    onSpeakMessage: ((String, String) -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val isUser = message.role == "user"
    val isFailed = message.executionStatus == "FAILED"
    var showMenu by remember { mutableStateOf(false) }
    var showSelectDialog by remember { mutableStateOf(false) }

    val copyAction = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Jarvis message", message.text))
        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
    }
    val shareAction: () -> Unit = {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message.text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "Share message"))
        }
        Unit
    }

    if (isUser) {
        // ChatGPT-style compact right-aligned pill bubble with tap/long-press floating menu
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box {
                Surface(
                    modifier = Modifier
                        .widthIn(min = 52.dp, max = 300.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .combinedClickable(
                            onClick = { showMenu = true },
                            onLongClick = { showMenu = true }
                        )
                        .testTag("user_bubble_${message.id}"),
                    shape = RoundedCornerShape(22.dp),
                    color = ChatUserBubbleNavy
                ) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = adaptiveBodyFont(message.text)
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = ChatPopoverSurface
                ) {
                    Text(
                        text = formatMessageTimestamp(message.timestamp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    ChatContextMenuItem(Icons.Rounded.ContentCopy, "Copy") {
                        showMenu = false
                        copyAction()
                    }
                    ChatContextMenuItem(Icons.Rounded.Article, "Select text") {
                        showMenu = false
                        showSelectDialog = true
                    }
                    if (onEditMessage != null) {
                        ChatContextMenuItem(Icons.Rounded.Edit, "Edit message") {
                            showMenu = false
                            onEditMessage(message.text)
                        }
                    }
                    ChatContextMenuItem(Icons.Rounded.Share, "Share prompt") {
                        showMenu = false
                        shareAction()
                    }
                }
            }
        }
    } else {
        // ChatGPT-style clean borderless left-aligned assistant response + horizontal action bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 12.dp)
        ) {
            if (isFailed) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusCoral.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.5f))
                ) {
                    SelectionContainer {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = adaptiveBodyFont(message.text)
                            ),
                            color = StatusCoral,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = adaptiveBodyFont(message.text)
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (!message.toolSummary.isNullOrBlank() || (!message.executionStatus.isNullOrBlank() && message.executionStatus != "SUCCESS")) {
                Spacer(Modifier.height(6.dp))
                Row(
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
            }

            // Compact ChatGPT-style action row underneath assistant text (48.dp touch targets preserved)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                IconButton(
                    onClick = copyAction,
                    modifier = Modifier.testTag("copy_message_button_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy reply",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (onSpeakMessage != null && !isFailed) {
                    IconButton(
                        onClick = { onSpeakMessage(message.text, message.language) },
                        modifier = Modifier.testTag("speak_message_button_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Read aloud",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                IconButton(
                    onClick = shareAction,
                    modifier = Modifier.testTag("share_message_button_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share reply",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (onRegenerate != null) {
                    IconButton(
                        onClick = onRegenerate,
                        modifier = Modifier.testTag("regenerate_message_button_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Regenerate reply",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.testTag("more_message_button_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        shape = RoundedCornerShape(20.dp),
                        containerColor = ChatPopoverSurface
                    ) {
                        Text(
                            text = formatMessageTimestamp(message.timestamp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        ChatContextMenuItem(Icons.Rounded.ContentCopy, "Copy") {
                            showMenu = false
                            copyAction()
                        }
                        ChatContextMenuItem(Icons.Rounded.Article, "Select text") {
                            showMenu = false
                            showSelectDialog = true
                        }
                        if (onSpeakMessage != null && !isFailed) {
                            ChatContextMenuItem(Icons.AutoMirrored.Rounded.VolumeUp, "Read aloud") {
                                showMenu = false
                                onSpeakMessage(message.text, message.language)
                            }
                        }
                        ChatContextMenuItem(Icons.Rounded.Share, "Share") {
                            showMenu = false
                            shareAction()
                        }
                    }
                }
            }
        }
    }

    if (showSelectDialog) {
        AlertDialog(
            onDismissRequest = { showSelectDialog = false },
            containerColor = ChatPopoverSurface,
            title = { Text("Select text", color = Color.White) },
            text = {
                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = adaptiveBodyFont(message.text)
                        ),
                        color = Color.White
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        copyAction()
                        showSelectDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Copy all", color = ElectricCyan)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSelectDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun ChatContextMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .widthIn(min = 196.dp)
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White
        )
    }
}

private fun formatMessageTimestamp(timestampMs: Long): String {
    val cal = Calendar.getInstance()
    val nowDay = cal.get(Calendar.DAY_OF_YEAR)
    val nowYear = cal.get(Calendar.YEAR)
    cal.timeInMillis = timestampMs
    val msgDay = cal.get(Calendar.DAY_OF_YEAR)
    val msgYear = cal.get(Calendar.YEAR)
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMs))
    return if (msgYear == nowYear && msgDay == nowDay) {
        "Today, $timeFmt"
    } else {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timestampMs))
    }
}

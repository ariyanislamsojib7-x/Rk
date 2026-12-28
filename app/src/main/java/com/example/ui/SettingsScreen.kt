package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.getAppCheckDiagnostics
import com.example.ai.verifyAppCheckToken
import com.example.core.PermissionStatusItem
import com.example.data.AssistantSettings
import com.example.data.LanguageMode
import com.example.data.ListeningMode
import com.example.data.VoiceStyle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.adaptiveBodyFont
import com.example.voice.VoiceInfo

@Composable
fun SettingsScreen(
    settings: AssistantSettings,
    permissionStatuses: List<PermissionStatusItem>,
    foregroundServiceRunning: Boolean,
    bengaliVoiceAvailable: Boolean,
    availableVoices: List<VoiceInfo>,
    activeVoiceLabel: String,
    onUpdateName: (String) -> Unit,
    onUpdateWakeWord: (String) -> Unit,
    onUpdateLanguage: (LanguageMode) -> Unit,
    onUpdateVoiceStyle: (VoiceStyle) -> Unit,
    onUpdatePreferredVoice: (String) -> Unit,
    onUpdateListeningMode: (ListeningMode) -> Unit,
    onUpdatePersonality: (String) -> Unit,
    onUpdateRate: (Float) -> Unit,
    onUpdatePitch: (Float) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleConfirmSensitive: (Boolean) -> Unit,
    onToggleForegroundService: (Boolean) -> Unit,
    onTestVoice: () -> Unit,
    onRequestPermission: (PermissionStatusItem) -> Unit,
    onOpenSettingsSection: (String) -> Unit,
    onClearAllMemories: () -> Unit
) {
    val context = LocalContext.current
    val diagnostics = remember(context) { getAppCheckDiagnostics(context) }

    fun copyValue(label: String, value: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    var nameDraft by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var wakeDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var personalityDraft by remember(settings.personalityNote) { mutableStateOf(settings.personalityNote) }
    var tokenCheckStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var tokenCheckBusy by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("SETTINGS & SECURITY", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Customize identity, wake word, voice, and Android authorizations",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Phone-only Firebase App Check Setup Card (fixes GitHub Actions "Permission denied on the service.")
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = StatusAmber.copy(alpha = 0.55f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(18.dp))
                        Text("FIREBASE APP CHECK", style = MaterialTheme.typography.labelMedium, color = StatusAmber)
                    }
                    StatusBadge(
                        label = if (diagnostics.isDebugBuild) "DEBUG BUILD" else "RELEASE BUILD",
                        color = if (diagnostics.isDebugBuild) StatusAmber else StatusEmerald
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (diagnostics.isDebugBuild) {
                        "পিসি ছাড়াই ফিক্স করুন: নিচের Debug Token কপি করে Firebase Console → App Check → Apps → Manage debug tokens-এ যোগ করুন।"
                    } else {
                        "Release APK-এর জন্য নিচের SHA-1 ও SHA-256 কপি করে Firebase Project Settings → Android app-এ যোগ করুন।"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = adaptiveBodyFont("বাংলা")
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                DiagnosticCopyBox(
                    label = "Project ID",
                    value = diagnostics.projectId,
                    copyTag = "copy_project_id",
                    onCopy = { copyValue("Project ID", diagnostics.projectId) }
                )
                if (diagnostics.isDebugBuild) {
                    Spacer(Modifier.height(6.dp))
                    if (!diagnostics.debugToken.isNullOrBlank()) {
                        DiagnosticCopyBox(
                            label = "App Check Debug Token (${diagnostics.tokenSource})",
                            value = diagnostics.debugToken,
                            copyTag = "copy_debug_token_button",
                            onCopy = { copyValue("Debug Token", diagnostics.debugToken) }
                        )
                    } else {
                        Text(
                            text = "Debug Token unavailable: ${diagnostics.initError ?: "Check google-services.json or set FIREBASE_APPCHECK_DEBUG_TOKEN secret."}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusCoral
                        )
                    }
                }
                if (!diagnostics.initError.isNullOrBlank() && !diagnostics.debugToken.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Init note: ${diagnostics.initError}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusCoral
                    )
                }
                if (!diagnostics.sha1Fingerprint.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    DiagnosticCopyBox(
                        label = "APK SHA-1 Fingerprint",
                        value = diagnostics.sha1Fingerprint,
                        copyTag = "copy_sha1_button",
                        onCopy = { copyValue("SHA-1", diagnostics.sha1Fingerprint) }
                    )
                }
                if (!diagnostics.sha256Fingerprint.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    DiagnosticCopyBox(
                        label = "APK SHA-256 Fingerprint",
                        value = diagnostics.sha256Fingerprint,
                        copyTag = "copy_sha256_button",
                        onCopy = { copyValue("SHA-256", diagnostics.sha256Fingerprint) }
                    )
                }
                if (tokenCheckStatus != null) {
                    val (ok, msg) = tokenCheckStatus!!
                    Spacer(Modifier.height(6.dp))
                    SelectionContainer {
                        Text(
                            text = if (ok) "✓ $msg" else "✕ $msg",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) StatusEmerald else StatusCoral
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !tokenCheckBusy,
                        onClick = {
                            tokenCheckBusy = true
                            tokenCheckStatus = null
                            verifyAppCheckToken(context) { ok, msg ->
                                tokenCheckBusy = false
                                tokenCheckStatus = ok to msg
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("verify_appcheck_token_button")
                    ) {
                        Text(if (tokenCheckBusy) "Checking…" else "Verify Token")
                    }
                    Button(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(diagnostics.firebaseConsoleUrl)).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                Toast.makeText(context, "Could not open browser.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF040812)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_firebase_console_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Console")
                    }
                }
            }
        }

        // Identity & Wake Word
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("ASSISTANT IDENTITY & WAKE WORD", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Assistant Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("assistant_name_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = wakeDraft,
                    onValueChange = { wakeDraft = it },
                    label = { Text("Custom Wake Word") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wake_word_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = personalityDraft,
                    onValueChange = { personalityDraft = it },
                    label = { Text("Personality Instructions") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdateName(nameDraft)
                        onUpdateWakeWord(wakeDraft)
                        onUpdatePersonality(personalityDraft)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF040812)),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("save_identity_button")
                ) {
                    Text("Save Identity")
                }
            }
        }

        // Language & Voice Settings
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ElectricCyan)
                    Text("LANGUAGE & VOICE", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguageMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.languageMode == mode,
                            onClick = { onUpdateLanguage(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (bengaliVoiceAvailable) "Bengali (bn-BD/bn-IN) TTS voice pack detected." else "Install Google Speech Bengali voice in Android TTS settings for spoken বাংলা replies.",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bengaliVoiceAvailable) StatusEmerald else StatusAmber
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VoiceStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.voiceStyle == style,
                            onClick = { onUpdateVoiceStyle(style) },
                            label = {
                                Text(
                                    text = style.label,
                                    fontFamily = adaptiveBodyFont(style.label)
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("voice_style_${style.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Active voice: $activeVoiceLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
                if (availableVoices.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Installed Voices (optional override)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = settings.preferredVoiceName.isBlank(),
                            onClick = { onUpdatePreferredVoice("") },
                            label = { Text("Auto") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        availableVoices.forEach { voice ->
                            FilterChip(
                                selected = settings.preferredVoiceName == voice.name,
                                onClick = { onUpdatePreferredVoice(voice.name) },
                                label = { Text(voice.label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Speech Rate: %.2fx".format(settings.ttsRate), style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = settings.ttsRate,
                    onValueChange = onUpdateRate,
                    valueRange = 0.65f..1.45f
                )
                Text("Speech Pitch: %.2f".format(settings.ttsPitch), style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = settings.ttsPitch,
                    onValueChange = onUpdatePitch,
                    valueRange = 0.75f..1.35f
                )
                ToggleRow("Auto-speak responses", "Interruptible speech replies", settings.autoSpeakResponses, onToggleAutoSpeak)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onTestVoice,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("test_voice_button")
                    ) {
                        Text("Test Voice")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                Toast.makeText(context, "Could not open TTS settings.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("open_tts_settings_button")
                    ) {
                        Text("Voice Packs")
                    }
                }
            }
        }

        // Foreground Wake Word Service
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = if (foregroundServiceRunning) StatusEmerald else ElectricCyan)
                    Text("LISTENING MODE & FOREGROUND SERVICE", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                }
                Spacer(Modifier.height(8.dp))
                ListeningMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = settings.listeningMode == mode,
                            onClick = { onUpdateListeningMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = mode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                ToggleRow(
                    title = "Background Wake-Word Listening",
                    subtitle = "Shows a persistent microphone notification while active. Never records secretly.",
                    checked = foregroundServiceRunning,
                    onCheckedChange = onToggleForegroundService
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Android battery policies may pause background mic services on some OEM devices.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Permission & Security Dashboard
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricCyan)
                    Text("SECURITY & PERMISSIONS", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = "Confirm Sensitive Actions",
                    subtitle = "Always ask before calls, WhatsApp/SMS/email, taps, or saving memories.",
                    checked = settings.confirmSensitiveActions,
                    onCheckedChange = onToggleConfirmSensitive
                )
                Spacer(Modifier.height(10.dp))
                permissionStatuses.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        if (item.granted) {
                            StatusBadge(label = "GRANTED", color = StatusEmerald)
                        } else {
                            OutlinedButton(
                                onClick = { onRequestPermission(item) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (item.isSystemSetting) "Open" else "Allow")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onOpenSettingsSection("permissions") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("App Info")
                    }
                    OutlinedButton(
                        onClick = onClearAllMemories,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("wipe_memories_button")
                    ) {
                        Text("Wipe Memory", color = StatusCoral)
                    }
                }
            }
        }

        // Security Guarantees Notice
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Text("SECURITY & AI ENGINE", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "• Powered by Gemini via Firebase AI Logic with App Check.\n" +
                        "• No secret recording, no password/OTP harvesting, no auto-payments, no arbitrary shell execution.\n" +
                        "• Photos & PDFs use zero-permission Android Photo Picker and Storage Access Framework.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DiagnosticCopyBox(
    label: String,
    value: String,
    copyTag: String,
    onCopy: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                SelectionContainer {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag(copyTag)
            ) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

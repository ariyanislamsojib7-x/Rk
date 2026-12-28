package com.example.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.PermissionStatusItem
import com.example.data.AssistantSettings
import com.example.data.LanguageMode
import com.example.data.ListeningMode
import com.example.data.VoiceStyle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun SettingsScreen(
    settings: AssistantSettings,
    permissionStatuses: List<PermissionStatusItem>,
    foregroundServiceRunning: Boolean,
    bengaliVoiceAvailable: Boolean,
    onUpdateName: (String) -> Unit,
    onUpdateWakeWord: (String) -> Unit,
    onUpdateLanguage: (LanguageMode) -> Unit,
    onUpdateVoiceStyle: (VoiceStyle) -> Unit,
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
    var nameDraft by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var wakeDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var personalityDraft by remember(settings.personalityNote) { mutableStateOf(settings.personalityNote) }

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
                            label = { Text(style.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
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
                OutlinedButton(
                    onClick = onTestVoice,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("test_voice_button")
                ) {
                    Text("Test Assistant Voice")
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

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AssistantSettings
import com.example.data.VoiceProviderMode
import com.example.tools.DeviceTelemetry
import com.example.ui.theme.AppAppearanceMode
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

/**
 * Complete 21-category Settings Hub requested for TASFIA AI.
 */
@Composable
fun SettingsHubScreen(
    settings: AssistantSettings,
    telemetry: DeviceTelemetry,
    accessibilityConnected: Boolean,
    notificationConnected: Boolean,
    onSelectAppearance: (AppAppearanceMode) -> Unit,
    onNavigate: (TaspiyaScreen) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "All Settings",
            subtitle = "21 categories • TASFIA AI Control Center",
            onBack = onBack,
            testTagPrefix = "settings_hub"
        )

        // Quick Dark / Light / System appearance switcher
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Theme Appearance (Dark / Light)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppAppearanceMode.entries.forEach { mode ->
                    val selected = settings.appearanceMode == mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectAppearance(mode) }
                            .testTag("appearance_${mode.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                mode.label,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        val items: List<Triple<String, String, Pair<ImageVector, () -> Unit>>> = listOf(
            Triple("1. General Settings", "Assistant name, owner name & instructions", Icons.Rounded.Settings to { onNavigate(TaspiyaScreen.PROFILE) }),
            Triple("2. AI Configuration", "Model: ${settings.geminiModelId}", Icons.Rounded.AutoAwesome to { onNavigate(TaspiyaScreen.API_CONFIG) }),
            Triple("3. Gemini API Key", if (settings.customGeminiKey.isNotBlank() && settings.geminiKeyVerified) "Verified • ${settings.geminiModelId}" else "Paste valid key to activate voice & AI", Icons.Rounded.Key to { onNavigate(TaspiyaScreen.API_CONFIG) }),
            Triple("4. ElevenLabs API", if (settings.elevenLabsApiKey.isNotBlank()) "Key configured" else "Optional neural voice key", Icons.Rounded.RecordVoiceOver to { onNavigate(TaspiyaScreen.API_CONFIG) }),
            Triple("5. Voice Settings", "${settings.voiceProvider.label} • ${settings.voiceStyle.label}", Icons.Rounded.RecordVoiceOver to { onNavigate(TaspiyaScreen.SETTINGS) }),
            Triple("6. Wake Word Settings", "\"${settings.wakeWord}\" / \"${settings.sleepWord}\"", Icons.Rounded.WifiTethering to { onNavigate(TaspiyaScreen.SETTINGS) }),
            Triple("7. Character Settings", "8 poses, size, opacity & animation speed", Icons.Rounded.Face to { onNavigate(TaspiyaScreen.CHARACTER_CUSTOMIZE) }),
            Triple("8. Background Settings", settings.characterBackground.label, Icons.Rounded.Wallpaper to { onNavigate(TaspiyaScreen.CHARACTER_CUSTOMIZE) }),
            Triple("9. AI Memory", "Search, save & manage memories", Icons.Rounded.Memory to { onNavigate(TaspiyaScreen.HISTORY) }),
            Triple("10. Camera Settings", "Live CameraX Vision & OCR", Icons.Rounded.CameraAlt to { onNavigate(TaspiyaScreen.CAMERA_VISION) }),
            Triple("11. Phone Assistant", "Apps, routines, APK installer & controls", Icons.Rounded.PhoneAndroid to { onNavigate(TaspiyaScreen.TOOLS) }),
            Triple("12. Notification Settings", if (notificationConnected) "Listener Connected" else "Enable Access", Icons.Rounded.NotificationsActive to { onNavigate(TaspiyaScreen.MESSAGES_CALLS) }),
            Triple("13. Messaging Integration", "WhatsApp, Telegram, Messenger drafts", Icons.Rounded.NotificationsActive to { onNavigate(TaspiyaScreen.MESSAGES_CALLS) }),
            Triple("14. Reminder Settings", "Tasks, alarms & voice reminders", Icons.Rounded.BatteryChargingFull to { onNavigate(TaspiyaScreen.REMINDERS) }),
            Triple("15. Language Settings", settings.languageMode.label, Icons.Rounded.Language to { onNavigate(TaspiyaScreen.SETTINGS) }),
            Triple("16. Appearance Settings", "Colors, Aurora / Midnight / Rose / Emerald", Icons.Rounded.Palette to { onNavigate(TaspiyaScreen.THEMES) }),
            Triple("17. Privacy & Security", "Permissions, no secret recording policy", Icons.Rounded.Security to { onNavigate(TaspiyaScreen.PRIVACY) }),
            Triple("18. Performance Settings", "Instant local routing: ${if (settings.instantVoiceMode) "ON" else "OFF"}", Icons.Rounded.Speed to { onNavigate(TaspiyaScreen.SETTINGS) }),
            Triple("19. License Management", "Open-source & Android SDK notices", Icons.Rounded.VerifiedUser to { onNavigate(TaspiyaScreen.LICENSE) }),
            Triple("20. About TASFIA AI", "Version 6.0 • Animated Companion", Icons.Rounded.Info to { onNavigate(TaspiyaScreen.ABOUT) }),
            Triple("21. Application Diagnostics", "${telemetry.androidVersion} • ${if (accessibilityConnected) "A11y OK" else "A11y Off"}", Icons.Rounded.BugReport to { onNavigate(TaspiyaScreen.ABOUT) })
        )

        items.forEach { (title, subtitle, actionPair) ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = actionPair.second)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(actionPair.first, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun ApiConfigScreen(
    settings: AssistantSettings,
    testStatus: String,
    testError: String?,
    isTesting: Boolean = false,
    onSaveGeminiKey: (String) -> Unit,
    onSaveGroqKey: (String) -> Unit,
    onSaveElevenLabs: (apiKey: String, voiceId: String, modelId: String) -> Unit,
    onSelectVoiceProvider: (VoiceProviderMode) -> Unit,
    onSaveGeminiModel: (String) -> Unit,
    onSaveCustomInstructions: (String) -> Unit,
    onTestElevenLabs: (String) -> Unit,
    onTestGemini: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var geminiKey by remember(settings.customGeminiKey) { mutableStateOf(settings.customGeminiKey) }
    var showGeminiKey by remember { mutableStateOf(false) }
    var groqKey by remember(settings.customGroqKey) { mutableStateOf(settings.customGroqKey) }
    var elevenKey by remember(settings.elevenLabsApiKey) { mutableStateOf(settings.elevenLabsApiKey) }
    var elevenVoice by remember(settings.elevenLabsVoiceId) { mutableStateOf(settings.elevenLabsVoiceId) }
    var elevenModel by remember(settings.elevenLabsModelId) { mutableStateOf(settings.elevenLabsModelId) }
    var modelInput by remember(settings.geminiModelId) { mutableStateOf(settings.geminiModelId) }
    var instructions by remember(settings.customInstructions) { mutableStateOf(settings.customInstructions) }
    val isVerifiedOnline = settings.customGeminiKey.isNotBlank() && settings.geminiKeyVerified
    val hasFailedError = !testError.isNullOrBlank() && testError.startsWith("FAILED", ignoreCase = true)
    val detectedModels = remember(settings.detectedGeminiModels) {
        com.example.ai.GeminiService.deserializeModels(settings.detectedGeminiModels)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "API Key",
            subtitle = "Connect Gemini API directly (No Firebase)",
            onBack = onBack,
            testTagPrefix = "api_config"
        )

        // Primary Gemini API Key Card
        val cardColor = when {
            isVerifiedOnline -> StatusEmerald
            hasFailedError -> StatusCoral
            else -> com.example.ui.theme.StatusAmber
        }
        val badgeText = when {
            isTesting -> "CHECKING…"
            isVerifiedOnline -> "ONLINE"
            hasFailedError -> "FAILED"
            else -> "KEY NEEDED"
        }
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = cardColor.copy(alpha = 0.65f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Gemini API Key",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = cardColor
                )
                StatusBadge(
                    label = badgeText,
                    color = cardColor
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isVerifiedOnline) {
                    "Verified & connected with auto-detected model: ${settings.geminiModelId}. Female voice (${settings.selectedGeminiVoiceName}) is active by default."
                } else {
                    "Paste your valid Gemini API key. TASFIA AI auto-detects every model enabled for your key (Flash, Pro, Thinking, TTS) and rejects invalid keys."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = { Text("Paste Gemini API key (AIza...)") },
                visualTransformation = if (showGeminiKey) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    androidx.compose.material3.IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                        Text(if (showGeminiKey) "Hide" else "Show", style = MaterialTheme.typography.labelSmall)
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("api_gemini_key_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSaveGeminiKey(geminiKey) },
                    enabled = !isTesting,
                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("api_gemini_save_btn")
                ) {
                    Text(if (isTesting) "Verifying…" else "Save & Connect")
                }
                OutlinedButton(
                    onClick = { onTestGemini(geminiKey) },
                    enabled = !isTesting,
                    modifier = Modifier.weight(0.9f).heightIn(min = 48.dp)
                ) {
                    Text("Test Key")
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://aistudio.google.com/apikey")
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Get free Gemini API key (AI Studio)")
            }
        }

        if (testStatus.isNotBlank()) Text(testStatus, color = StatusEmerald, style = MaterialTheme.typography.bodySmall)
        if (!testError.isNullOrBlank()) Text(testError, color = StatusCoral, style = MaterialTheme.typography.bodySmall)

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Voice Engine Provider", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(8.dp))
            VoiceProviderMode.entries.forEach { mode ->
                val selected = settings.voiceProvider == mode
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectVoiceProvider(mode) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(mode.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(mode.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Gemini Model (Auto-Detected) & Groq Backup", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            if (detectedModels.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tap any model supported by your API key (${detectedModels.size} detected):",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusEmerald
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    detectedModels.take(8).forEach { m ->
                        val active = settings.geminiModelId.equals(m.id, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) StatusEmerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (active) StatusEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    modelInput = m.id
                                    onSaveGeminiModel(m.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.id, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                                    Text(m.displayName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (active) StatusBadge("ACTIVE", StatusEmerald)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                label = { Text("Active Gemini Model (auto-detected)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = groqKey,
                onValueChange = { groqKey = it },
                label = { Text("Optional Groq API Key (backup)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSaveGeminiModel(modelInput) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text("Save Model")
                }
                OutlinedButton(onClick = { onSaveGroqKey(groqKey) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text("Save Groq")
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("ElevenLabs API (Optional Neural Voice)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = elevenKey,
                onValueChange = { elevenKey = it },
                label = { Text("ElevenLabs API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("elevenlabs_key_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = elevenVoice,
                onValueChange = { elevenVoice = it },
                label = { Text("ElevenLabs Voice ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = elevenModel,
                onValueChange = { elevenModel = it },
                label = { Text("Model ID (default: eleven_v3)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSaveElevenLabs(elevenKey, elevenVoice, elevenModel) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Save Keys") }
                OutlinedButton(
                    onClick = { onTestElevenLabs(elevenKey) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Test Key") }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Custom AI Instructions", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = instructions,
                onValueChange = { instructions = it },
                label = { Text("Extra instructions for Tasfia (tone, rules, style)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onSaveCustomInstructions(instructions) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text("Save Instructions") }
        }

        if (testStatus.isNotBlank()) Text(testStatus, color = StatusEmerald, style = MaterialTheme.typography.bodySmall)
        if (!testError.isNullOrBlank()) Text(testError, color = StatusCoral, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun InfoPolicyScreen(
    title: String,
    subtitle: String,
    sections: List<Pair<String, String>>,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(title = title, subtitle = subtitle, onBack = onBack, testTagPrefix = "info_policy")
        sections.forEach { (heading, body) ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(heading, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

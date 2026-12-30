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
    val s = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = s.allSettingsTitle,
            subtitle = s.allSettingsSubtitle,
            onBack = onBack,
            testTagPrefix = "settings_hub"
        )

        // Quick Dark / Light / System appearance switcher
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(s.themeAppearanceTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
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
            Triple(s.hub1Title, s.hub1Sub, Icons.Rounded.Settings to { onNavigate(TaspiyaScreen.PROFILE) }),
            Triple(s.hub2Title, settings.geminiModelId, Icons.Rounded.AutoAwesome to { onNavigate(TaspiyaScreen.API_CONFIG) }),
            Triple(s.hub3Title, if (settings.customGeminiKey.isNotBlank() && settings.geminiKeyVerified) "${s.verified} • ${settings.geminiModelId}" else s.keyNeeded, Icons.Rounded.Key to { onNavigate(TaspiyaScreen.API_CONFIG) }),
            Triple(s.hub4Title, if (settings.elevenLabsApiKey.isNotBlank()) s.verified else s.addKeyInVoicePack, Icons.Rounded.RecordVoiceOver to { onNavigate(TaspiyaScreen.API_CONFIG) }),
            Triple(s.hub5Title, "${settings.voiceProvider.label} • ${settings.selectedGeminiVoiceName}", Icons.Rounded.RecordVoiceOver to { onNavigate(TaspiyaScreen.SETTINGS) }),
            Triple(s.hub6Title, "\"${settings.wakeWord}\" / \"${settings.sleepWord}\"", Icons.Rounded.WifiTethering to { onNavigate(TaspiyaScreen.SETTINGS) }),
            Triple(s.hub7Title, s.hub7Sub, Icons.Rounded.Face to { onNavigate(TaspiyaScreen.CHARACTER_CUSTOMIZE) }),
            Triple(s.hub8Title, settings.characterBackground.label, Icons.Rounded.Wallpaper to { onNavigate(TaspiyaScreen.CHARACTER_CUSTOMIZE) }),
            Triple(s.hub9Title, s.hub9Sub, Icons.Rounded.Memory to { onNavigate(TaspiyaScreen.HISTORY) }),
            Triple(s.hub10Title, s.hub10Sub, Icons.Rounded.CameraAlt to { onNavigate(TaspiyaScreen.CAMERA_VISION) }),
            Triple(s.hub11Title, s.hub11Sub, Icons.Rounded.PhoneAndroid to { onNavigate(TaspiyaScreen.TOOLS) }),
            Triple(s.hub12Title, if (notificationConnected) s.verified else s.allowNotifications, Icons.Rounded.NotificationsActive to { onNavigate(TaspiyaScreen.MESSAGES_CALLS) }),
            Triple(s.hub13Title, s.hub13Sub, Icons.Rounded.NotificationsActive to { onNavigate(TaspiyaScreen.MESSAGES_CALLS) }),
            Triple(s.hub14Title, s.hub14Sub, Icons.Rounded.BatteryChargingFull to { onNavigate(TaspiyaScreen.REMINDERS) }),
            Triple(s.hub15Title, settings.languageMode.label, Icons.Rounded.Language to { onNavigate(TaspiyaScreen.LANGUAGE) }),
            Triple(s.hub16Title, s.hub16Sub, Icons.Rounded.Palette to { onNavigate(TaspiyaScreen.THEMES) }),
            Triple(s.hub17Title, s.hub17Sub, Icons.Rounded.Security to { onNavigate(TaspiyaScreen.PRIVACY) }),
            Triple(s.hub18Title, if (settings.instantVoiceMode) s.active else s.offline, Icons.Rounded.Speed to { onNavigate(TaspiyaScreen.SETTINGS) }),
            Triple(s.hub19Title, s.hub19Sub, Icons.Rounded.VerifiedUser to { onNavigate(TaspiyaScreen.LICENSE) }),
            Triple(s.hub20Title, s.hub20Sub, Icons.Rounded.Info to { onNavigate(TaspiyaScreen.ABOUT) }),
            Triple(s.hub21Title, "${telemetry.androidVersion} • ${if (accessibilityConnected) s.online else s.offline}", Icons.Rounded.BugReport to { onNavigate(TaspiyaScreen.ABOUT) })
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
    val s = LocalAppStrings.current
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
            title = s.apiKeyTitle,
            subtitle = s.apiKeySubtitle,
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
            isTesting -> s.checking
            isVerifiedOnline -> s.online
            hasFailedError -> s.failed
            else -> s.keyNeeded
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
                    text = s.geminiApiKeyTitle,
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
                    "${s.apiKeyVerifiedDescPrefix} ${settings.geminiModelId} (${settings.selectedGeminiVoiceName})"
                } else {
                    s.apiKeyUnverifiedDesc
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = { Text(s.pasteApiKeyHint) },
                visualTransformation = if (showGeminiKey) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    androidx.compose.material3.IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                        Text(if (showGeminiKey) s.hide else s.show, style = MaterialTheme.typography.labelSmall)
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
                    Text(if (isTesting) s.verifying else s.saveAndConnect)
                }
                OutlinedButton(
                    onClick = { onTestGemini(geminiKey) },
                    enabled = !isTesting,
                    modifier = Modifier.weight(0.9f).heightIn(min = 48.dp)
                ) {
                    Text(s.testKey)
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
                Text(s.getFreeApiKey)
            }
        }

        if (testStatus.isNotBlank()) Text(testStatus, color = StatusEmerald, style = MaterialTheme.typography.bodySmall)
        if (!testError.isNullOrBlank()) Text(testError, color = StatusCoral, style = MaterialTheme.typography.bodySmall)

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(s.voiceEngineProvider, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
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
            Text(s.modelAndGroqTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            if (detectedModels.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${s.tapDetectedModelPrefix} (${detectedModels.size}):",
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
                                if (active) StatusBadge(s.active, StatusEmerald)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                label = { Text(s.activeGeminiModelHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = groqKey,
                onValueChange = { groqKey = it },
                label = { Text(s.optionalGroqKeyHint) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSaveGeminiModel(modelInput) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(s.saveModel)
                }
                OutlinedButton(onClick = { onSaveGroqKey(groqKey) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(s.saveGroq)
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(s.elevenLabsOptionalTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = elevenKey,
                onValueChange = { elevenKey = it },
                label = { Text(s.elevenLabsKeyHint) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("elevenlabs_key_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = elevenVoice,
                onValueChange = { elevenVoice = it },
                label = { Text(s.voiceIdHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = elevenModel,
                onValueChange = { elevenModel = it },
                label = { Text(s.modelIdHint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSaveElevenLabs(elevenKey, elevenVoice, elevenModel) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.saveKeys) }
                OutlinedButton(
                    onClick = { onTestElevenLabs(elevenKey) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.testKey) }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(s.customInstructionsTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = instructions,
                onValueChange = { instructions = it },
                label = { Text(s.customInstructionsHint) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onSaveCustomInstructions(instructions) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text(s.saveInstructions) }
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

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.ai.GeminiService
import com.example.data.AssistantSettings
import com.example.data.CharacterAvatar
import com.example.data.CharacterBackground
import com.example.data.GEMINI_PREBUILT_VOICES
import com.example.data.VoiceProviderMode
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun MissingApiKeyWarningDialog(
    message: String,
    onOpenApiKey: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = StatusAmber,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = s.apiKeyRequiredTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Text(
                text = if (message.startsWith("Paste your Gemini API key", ignoreCase = true)) s.apiKeyMissingWarning else message,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onOpenApiKey()
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_open_api_key_btn")
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.openApiKey)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(s.cancel)
            }
        }
    )
}

@Composable
fun SelectVoiceDialog(
    settings: AssistantSettings,
    onSelectGeminiVoice: () -> Unit,
    onSelectElevenLabs: () -> Unit,
    onOpenVoicePack: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = s.selectVoiceTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = ElectricCyan
                )

                val isGemini = settings.voiceProvider != VoiceProviderMode.ELEVENLABS
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isGemini) ElectricCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        if (isGemini) 1.5.dp else 1.dp,
                        if (isGemini) ElectricCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            onSelectGeminiVoice()
                            onDismiss()
                        }
                        .testTag("select_voice_gemini")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(ElectricCyan.copy(alpha = 0.16f), CircleShape)
                                .border(1.5.dp, ElectricCyan, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ElectricCyan)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.geminiVoiceLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isGemini) ElectricCyan else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${s.geminiVoiceFastest} • ${settings.selectedGeminiVoiceName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isGemini) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = ElectricCyan)
                        }
                    }
                }

                val isEleven = settings.voiceProvider == VoiceProviderMode.ELEVENLABS
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isEleven) NeonViolet.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        if (isEleven) 1.5.dp else 1.dp,
                        if (isEleven) NeonViolet else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            onSelectElevenLabs()
                            onDismiss()
                        }
                        .testTag("select_voice_elevenlabs")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(NeonViolet.copy(alpha = 0.16f), CircleShape)
                                .border(1.5.dp, NeonViolet, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = NeonViolet)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.elevenLabsVoiceLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isEleven) NeonViolet else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (settings.elevenLabsApiKey.isNotBlank()) "${s.verified} • ${settings.elevenLabsModelId}" else s.addKeyInVoicePack,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isEleven) {
                            Icon(Icons.Rounded.Check, contentDescription = s.active, tint = NeonViolet)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = {
                        onDismiss()
                        onOpenVoicePack()
                    }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(s.voicePackSettings)
                    }
                }
            }
        }
    }
}

@Composable
fun SelectModelDialog(
    selectedModelId: String,
    detectedModelsSerialized: String = "",
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val models = remember(detectedModelsSerialized) {
        val detected = GeminiService.deserializeModels(detectedModelsSerialized)
        if (detected.isNotEmpty()) {
            detected.take(10).map { Triple(it.id, it.displayName, it.description.ifBlank { it.id }) }
        } else {
            listOf(
                Triple("gemini-3.8-flash", "Gemini 3.8 Flash", "Default. Latest fast multimodal model"),
                Triple("gemini-2.5-flash", "Gemini 2.5 Flash", "Balanced speed & smart replies"),
                Triple("gemini-2.5-flash-lite", "Gemini 2.5 Flash Lite", "Ultra-fast lightweight voice mode")
            )
        }
    }
    val accents = listOf(ElectricCyan, NeonViolet, StatusEmerald)
    val icons = listOf(Icons.Rounded.Bolt, Icons.Rounded.GraphicEq, Icons.Rounded.Psychology)

    val s = LocalAppStrings.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = s.selectModelTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = ElectricCyan
                )
                Text(
                    text = if (detectedModelsSerialized.isNotBlank()) s.autoDetectedModelsHint else s.connectKeyForModelsHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                models.forEachIndexed { idx, (modelId, label, desc) ->
                    val active = GeminiService.normalizeModelId(selectedModelId).equals(modelId, ignoreCase = true)
                    val accent = accents[idx % accents.size]
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (active) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            if (active) 1.5.dp else 1.dp,
                            if (active) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                onSelectModel(modelId)
                                onDismiss()
                            }
                            .testTag("select_model_${idx}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(accent.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                                    .border(1.dp, accent, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icons[idx % icons.size], contentDescription = null, tint = accent)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (active) {
                                Text(
                                    text = s.active,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accent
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
fun ChooseCharacterDialog(
    settings: AssistantSettings,
    onSelectAvatar: (CharacterAvatar) -> Unit,
    onSelectBackground: (CharacterBackground) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val options = listOf(
        Triple(s.charMain, CharacterAvatar.MAIN_HERO, R.drawable.taspiya_home_hero),
        Triple(s.charGamerGirl, CharacterAvatar.GAMER_GIRL, R.drawable.tasfiya_char_gamer_girl),
        Triple(s.charGamingLove, CharacterAvatar.GAMING_LOVE, R.drawable.tasfiya_char_gaming_love),
        Triple(s.charGamingZone, CharacterAvatar.GAMING_ZONE, R.drawable.tasfiya_char_gaming_zone)
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = s.chooseCharacterTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = ElectricCyan
                )
                options.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { (title, avatar, resId) ->
                            val active = settings.characterAvatar == avatar
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(
                                    if (active) 2.dp else 1.dp,
                                    if (active) ElectricCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectAvatar(avatar) }
                                    .testTag("choose_char_${avatar.name.lowercase()}")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(
                                        painter = painterResource(resId),
                                        contentDescription = title,
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(126.dp)
                                    )
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (active) ElectricCyan else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = s.roomBackground,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CharacterBackground.entries.forEach { bg ->
                        val active = settings.characterBackground == bg
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) NeonViolet.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (active) NeonViolet else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectBackground(bg) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = bg.label.replace(" Balcony", "").replace(" Studio", ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) ElectricCyan else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(s.done)
                }
            }
        }
    }
}

@Composable
fun VoicePackScreen(
    settings: AssistantSettings,
    onSelectVoiceProvider: (VoiceProviderMode) -> Unit,
    onSelectGeminiVoice: (String) -> Unit,
    onUpdatePitch: (Float) -> Unit,
    onSaveElevenLabs: (apiKey: String, voiceId: String, modelId: String) -> Unit,
    onTestVoice: () -> Unit,
    onOpenApiKey: () -> Unit,
    onBack: () -> Unit
) {
    val s = LocalAppStrings.current
    var elevenKey by remember(settings.elevenLabsApiKey) { mutableStateOf(settings.elevenLabsApiKey) }
    var elevenVoiceId by remember(settings.elevenLabsVoiceId) { mutableStateOf(settings.elevenLabsVoiceId) }
    var elevenModel by remember(settings.elevenLabsModelId) { mutableStateOf(settings.elevenLabsModelId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = s.voicePackTitle,
            subtitle = s.voicePackSubtitle,
            onBack = onBack,
            testTagPrefix = "voice_pack"
        )

        if (settings.customGeminiKey.isBlank() || !settings.geminiKeyVerified) {
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = StatusAmber.copy(alpha = 0.65f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusAmber)
                    Text(
                        text = s.apiKeyMissingWarning,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = StatusAmber,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenApiKey, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(s.addKey)
                    }
                }
            }
        }

        // Engine selector
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(s.voiceEngine, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = ElectricCyan)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(VoiceProviderMode.GEMINI_VOICE, VoiceProviderMode.ELEVENLABS).forEach { mode ->
                    val active = settings.voiceProvider == mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.5.dp, if (active) ElectricCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectVoiceProvider(mode) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text(
                                text = if (mode == VoiceProviderMode.GEMINI_VOICE) s.geminiVoiceLabel else s.elevenLabsVoiceLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (active) ElectricCyan else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onTestVoice,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("voice_pack_test_btn")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(s.testActiveVoice)
            }
        }

        // Pitch slider with Lower / Reset / Higher
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(s.voicePitch, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text("${"%.2f".format(settings.ttsPitch)}x", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
            }
            Slider(
                value = settings.ttsPitch,
                onValueChange = onUpdatePitch,
                valueRange = 0.7f..1.4f
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onUpdatePitch((settings.ttsPitch - 0.1f).coerceAtLeast(0.7f)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.lower) }
                OutlinedButton(
                    onClick = { onUpdatePitch(1.0f) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.reset) }
                OutlinedButton(
                    onClick = { onUpdatePitch((settings.ttsPitch + 0.1f).coerceAtMost(1.4f)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.higher) }
            }
        }

        // Gemini Prebuilt Female Voices
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                Text(s.geminiVoicesFemale, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = ElectricCyan)
            }
            Spacer(Modifier.height(6.dp))
            GEMINI_PREBUILT_VOICES.forEach { (voiceName, desc) ->
                val active = settings.selectedGeminiVoiceName.equals(voiceName, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectGeminiVoice(voiceName) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = active, onClick = { onSelectGeminiVoice(voiceName) })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(voiceName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (active) StatusBadge(s.active, StatusEmerald)
                }
            }
        }

        // ElevenLabs Settings
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(s.elevenLabsSettingsTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = NeonViolet)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = elevenKey,
                onValueChange = { elevenKey = it },
                label = { Text(s.elevenLabsKeyHint) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = elevenVoiceId,
                onValueChange = { elevenVoiceId = it },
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
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { onSaveElevenLabs(elevenKey, elevenVoiceId, elevenModel) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(s.saveElevenLabsConfig)
            }
        }

        Spacer(Modifier.height(18.dp))
    }
}

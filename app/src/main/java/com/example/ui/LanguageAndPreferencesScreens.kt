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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AssistantSettings
import com.example.data.LanguageMode
import com.example.data.PersonalityMode
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun LanguageScreen(
    selectedLanguage: LanguageMode,
    onSelectLanguage: (LanguageMode) -> Unit,
    onBack: () -> Unit
) {
    val items = listOf(
        Triple(LanguageMode.BENGALI, "বাংলা", "Bengali"),
        Triple(LanguageMode.ENGLISH, "English", "English"),
        Triple(LanguageMode.ARABIC, "العربية", "Arabic"),
        Triple(LanguageMode.HINDI, "हिन्दी", "Hindi"),
        Triple(LanguageMode.NEPALI, "नेपाली", "Nepali"),
        Triple(LanguageMode.AUTO, "Auto Detect", "বাংলা + EN + हिन्दी")
    )

    val s = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenTopHeader(
            title = s.languageTitle,
            subtitle = s.languageSubtitle,
            onBack = onBack,
            testTagPrefix = "language"
        )
        Text(
            text = s.languageAppliedHint,
            style = MaterialTheme.typography.bodySmall,
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        items.forEach { (mode, nativeTitle, engLabel) ->
            val selected = selectedLanguage == mode
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (selected) ElectricCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    if (selected) ElectricCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSelectLanguage(mode) }
                    .testTag("lang_option_${mode.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = { onSelectLanguage(mode) })
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nativeTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = engLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun PreferencesScreen(
    settings: AssistantSettings,
    savedMemoryKb: Double,
    onClearMemory: () -> Unit,
    onSelectPersonality: (PersonalityMode) -> Unit,
    onSelectReplyDelay: (Int) -> Unit,
    onSelectReplyLimit: (Int) -> Unit,
    onSaveCountryCode: (String) -> Unit,
    onToggleWakeSleep: (Boolean) -> Unit,
    onOpenMessagesCalls: () -> Unit,
    onBack: () -> Unit
) {
    val s = LocalAppStrings.current
    var countryCodeInput by remember(settings.defaultCountryCode) { mutableStateOf(settings.defaultCountryCode) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = s.prefsTitle,
            subtitle = s.prefsSubtitle,
            onBack = onBack,
            testTagPrefix = "preferences"
        )

        // Memory card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = ElectricCyan)
                Text(s.savedMemoryTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = ElectricCyan)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${s.savedMemoryUsagePrefix} ${"%.1f".format(savedMemoryKb)} ${s.savedMemoryUsageSuffix}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onClearMemory,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCoral),
                modifier = Modifier.heightIn(min = 48.dp).testTag("prefs_clear_memory_btn")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.clearMemory)
            }
        }

        // Personality mode selector
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = NeonViolet)
                Text(s.personalityMode, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = NeonViolet)
            }
            Spacer(Modifier.height(8.dp))
            PersonalityMode.entries.forEach { mode ->
                val selected = settings.personalityMode == mode
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) NeonViolet.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (selected) NeonViolet else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectPersonality(mode) }
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selected, onClick = { onSelectPersonality(mode) })
                        Column {
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                            Text(mode.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Reply Delay & Reply Limit
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(s.replyDelay, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "0s", 15 to "15s", 30 to "30s").forEach { (sec, label) ->
                    val selected = settings.replyDelaySeconds == sec
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) ElectricCyan.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (selected) ElectricCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectReplyDelay(sec) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(s.replyLimit, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to s.unlimited, 20 to "20", 50 to "50").forEach { (limit, label) ->
                    val selected = settings.replyLimit == limit
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) StatusEmerald.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (selected) StatusEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectReplyLimit(limit) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) StatusEmerald else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // Country Code & Wake/Sleep
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(s.defaultCountryCode, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = countryCodeInput,
                    onValueChange = { countryCodeInput = it },
                    label = { Text(s.countryCodeHint) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onSaveCountryCode(countryCodeInput) },
                    modifier = Modifier.heightIn(min = 52.dp)
                ) { Text(s.save) }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(s.wakeSleepMode, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text("\"${settings.wakeWord}\" / \"${settings.sleepWord}\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.wakeSleepEnabled, onCheckedChange = onToggleWakeSleep)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenMessagesCalls,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.whatsappMessengerAnnouncer)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

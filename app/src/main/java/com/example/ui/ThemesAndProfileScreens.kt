package com.example.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AiProviderMode
import com.example.data.AssistantSettings
import com.example.ui.theme.AppThemeId
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import java.io.File

@Composable
internal fun ScreenTopHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("${testTagPrefix}_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ThemesScreen(
    selectedTheme: AppThemeId,
    onSelectTheme: (AppThemeId) -> Unit,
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
            title = "Themes",
            subtitle = "Pick a live look for the whole app",
            onBack = onBack,
            testTagPrefix = "themes"
        )

        AppThemeId.entries.forEach { theme ->
            val active = theme == selectedTheme
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onSelectTheme(theme) }
                    .testTag("theme_card_${theme.name.lowercase()}"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = if (active) 2.dp else 1.dp,
                    color = if (active) theme.primaryColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Mini phone color preview swatch matching screenshot 015909
                    Box(
                        modifier = Modifier
                            .size(width = 58.dp, height = 84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        theme.bgColor,
                                        theme.surfaceColor,
                                        theme.tertiaryColor.copy(alpha = 0.45f)
                                    )
                                )
                            )
                            .border(1.dp, theme.borderColor, RoundedCornerShape(14.dp))
                            .padding(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .background(theme.elevatedColor, RoundedCornerShape(4.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .background(
                                        Brush.linearGradient(listOf(theme.primaryColor, theme.secondaryColor)),
                                        CircleShape
                                    )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .background(theme.primaryColor.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .background(theme.tertiaryColor.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = theme.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = theme.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(theme.primaryColor, theme.secondaryColor, theme.tertiaryColor).forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .background(c, CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                )
                            }
                        }
                    }

                    if (active) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Active theme",
                                tint = theme.primaryColor,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "In use",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = theme.primaryColor
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun ProfileScreen(
    settings: AssistantSettings,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onSaveNames: (ownerName: String, assistantName: String, dashboardTitle: String) -> Unit,
    onBack: () -> Unit
) {
    var ownerName by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var assistantName by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var dashboardTitle by remember(settings.dashboardTitle) { mutableStateOf(settings.dashboardTitle) }
    var savedBanner by remember { mutableStateOf(false) }

    val photoFile = settings.profilePhotoPath.takeIf { it.isNotBlank() }?.let { File(it) }
    val hasCustomPhoto = photoFile != null && photoFile.exists()
    val avatarModel: Any = if (hasCustomPhoto && photoFile != null) {
        Uri.fromFile(photoFile)
    } else {
        avatarDrawableRes(settings.characterAvatar)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ScreenTopHeader(
            title = "Profile",
            subtitle = "Customize how Tasfiya Ai greets you",
            onBack = onBack,
            testTagPrefix = "profile"
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1A0A3A))
                        .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable(onClick = onPickPhoto)
                        .testTag("profile_avatar_preview")
                ) {
                    AsyncImage(
                        model = avatarModel,
                        contentDescription = "Profile photo",
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickPhoto,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("profile_pick_photo_btn"),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Choose from gallery")
                    }
                    if (hasCustomPhoto) {
                        OutlinedButton(
                            onClick = onRemovePhoto,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("profile_remove_photo_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove photo", tint = StatusCoral)
                        }
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Personal Identity",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = ownerName,
                onValueChange = { ownerName = it; savedBanner = false },
                label = { Text("Your Name (how Taspiya addresses you)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_owner_name_input")
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = assistantName,
                onValueChange = { assistantName = it; savedBanner = false },
                label = { Text("AI Assistant Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_assistant_name_input")
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = dashboardTitle,
                onValueChange = { dashboardTitle = it; savedBanner = false },
                label = { Text("Home Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_dashboard_title_input")
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    onSaveNames(ownerName, assistantName, dashboardTitle)
                    savedBanner = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_save_btn")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save Profile")
            }
            if (savedBanner) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Profile saved!",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusEmerald
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun AiEngineScreen(
    settings: AssistantSettings,
    onSelectProvider: (AiProviderMode) -> Unit,
    onToggleFailover: (Boolean) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSaveGroqKey: (String) -> Unit,
    onBack: () -> Unit
) {
    var geminiKey by remember(settings.customGeminiKey) { mutableStateOf(settings.customGeminiKey) }
    var groqKey by remember(settings.customGroqKey) { mutableStateOf(settings.customGroqKey) }
    var showGemini by remember { mutableStateOf(false) }
    var showGroq by remember { mutableStateOf(false) }
    var keysSaved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "AI Model & Backup Keys",
            subtitle = "Zero-key built-in Gemini + optional private backups",
            onBack = onBack,
            testTagPrefix = "ai_keys"
        )

        // Built-in Firebase Gemini Provider Card
        AiProviderMode.entries.forEach { mode ->
            val selected = settings.aiProvider == mode
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onSelectProvider(mode) }
                    .testTag("ai_provider_${mode.name.lowercase()}"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (mode == AiProviderMode.FIREBASE_GEMINI) Icons.Rounded.AutoAwesome else Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        StatusBadge(label = "ACTIVE", color = StatusEmerald)
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Auto-failover backup",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "Automatically switch if the active model is temporarily busy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.autoFailoverProvider,
                    onCheckedChange = onToggleFailover,
                    modifier = Modifier.testTag("ai_failover_switch")
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Optional Private Backup Keys",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Tasfiya Ai already runs built-in Gemini with zero API key. Enter custom keys only if you want private backup storage on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it; keysSaved = false },
                label = { Text("Custom Gemini API Key (optional)") },
                singleLine = true,
                visualTransformation = if (showGemini) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGemini = !showGemini }) {
                        Icon(
                            if (showGemini) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("custom_gemini_key_input")
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = groqKey,
                onValueChange = { groqKey = it; keysSaved = false },
                label = { Text("Custom Groq API Key (optional)") },
                singleLine = true,
                visualTransformation = if (showGroq) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGroq = !showGroq }) {
                        Icon(
                            if (showGroq) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("custom_groq_key_input")
            )
            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    onSaveGeminiKey(geminiKey)
                    onSaveGroqKey(groqKey)
                    keysSaved = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_keys_save_btn")
            ) {
                Text("Save Keys Locally")
            }
            if (keysSaved) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Saved securely inside local app storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusEmerald
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

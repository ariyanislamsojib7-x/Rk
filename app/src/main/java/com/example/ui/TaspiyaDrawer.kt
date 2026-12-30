package com.example.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AssistantSettings
import java.io.File

enum class TaspiyaScreen {
    HOME,
    FEATURE_HUB,
    CHAT,
    CHARACTER_SHOWCASE,
    CHARACTER_CUSTOMIZE,
    VOICE_STUDIO,
    CAMERA_VISION,
    QR_STUDIO,
    SECURITY_LAB,
    UTILITIES_HUB,
    MSG_SCHEDULER_HUB,
    BUILDER,
    TERMUX,
    HISTORY,
    TOOLS,
    PROFILE,
    THEMES,
    AI_KEYS,
    API_CONFIG,
    MESSAGES_CALLS,
    BATTERY,
    PERMISSIONS,
    AUTOMATION,
    REMINDERS,
    EXPENSES,
    GITHUB,
    SETTINGS,
    SETTINGS_HUB,
    PRIVACY,
    LICENSE,
    ABOUT,
    SAVED_PEOPLE,
    VOICE_PACK,
    LANGUAGE,
    PREFERENCES
}

@Composable
fun TaspiyaDrawerContent(
    settings: AssistantSettings,
    currentScreen: TaspiyaScreen,
    onNavigate: (TaspiyaScreen) -> Unit,
    onOpenSelectVoice: () -> Unit = {},
    onOpenSelectModel: () -> Unit = {},
    onOpenChooseCharacter: () -> Unit = {},
    onOpenCamera: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    ModalDrawerSheet(
        modifier = Modifier.width(316.dp),
        drawerContainerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
        ) {
            // Gradient Header matching Screenshot 015838
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                tertiary.copy(alpha = 0.55f),
                                secondary.copy(alpha = 0.25f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val photoFile = settings.profilePhotoPath.takeIf { it.isNotBlank() }?.let { File(it) }
                    val avatarModel: Any = if (photoFile != null && photoFile.exists()) {
                        Uri.fromFile(photoFile)
                    } else {
                        avatarDrawableRes(settings.characterAvatar)
                    }
                    AsyncImage(
                        model = avatarModel,
                        contentDescription = "Profile photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .clickable { onNavigate(TaspiyaScreen.PROFILE) }
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.dashboardTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "YOUR AI COMPANION",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        val isOnline = settings.customGeminiKey.isNotBlank() && settings.geminiKeyVerified
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isOnline) Color(0xFF10B981).copy(alpha = 0.22f) else Color(0xFFF59E0B).copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, if (isOnline) Color(0xFF10B981) else Color(0xFFF59E0B))
                        ) {
                            Text(
                                text = if (isOnline) "● ONLINE • ${settings.geminiModelId.take(16)}" else "● OFFLINE • API KEY",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isOnline) Color(0xFF34D399) else Color(0xFFFBBF24),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DrawerSection("ACCOUNT") {
                    DrawerItem(Icons.Rounded.Person, Color(0xFF7C3AED), "Profile", currentScreen == TaspiyaScreen.PROFILE) {
                        onNavigate(TaspiyaScreen.PROFILE)
                    }
                    DrawerItem(Icons.Rounded.Group, Color(0xFF8B5CF6), "Saved People", currentScreen == TaspiyaScreen.SAVED_PEOPLE) {
                        onNavigate(TaspiyaScreen.SAVED_PEOPLE)
                    }
                    DrawerItem(Icons.Rounded.Group, Color(0xFF6366F1), "Conversation & Memory", currentScreen == TaspiyaScreen.HISTORY) {
                        onNavigate(TaspiyaScreen.HISTORY)
                    }
                }

                DrawerSection("ASSISTANT") {
                    DrawerItem(Icons.Rounded.Home, Color(0xFF38BDF8), "Companion Home", currentScreen == TaspiyaScreen.HOME) {
                        onNavigate(TaspiyaScreen.HOME)
                    }
                    DrawerItem(Icons.Rounded.Apps, Color(0xFF06B6D4), "All-in-One Hub (Search)", currentScreen == TaspiyaScreen.FEATURE_HUB) {
                        onNavigate(TaspiyaScreen.FEATURE_HUB)
                    }
                    DrawerItem(Icons.AutoMirrored.Rounded.Chat, Color(0xFF0EA5E9), "Chat", currentScreen == TaspiyaScreen.CHAT) {
                        onNavigate(TaspiyaScreen.CHAT)
                    }
                    DrawerItem(Icons.Rounded.RecordVoiceOver, Color(0xFFA855F7), "Voice Studio", currentScreen == TaspiyaScreen.VOICE_STUDIO) {
                        onNavigate(TaspiyaScreen.VOICE_STUDIO)
                    }
                    DrawerItem(Icons.Rounded.Person, Color(0xFFF472B6), "Choose your character", currentScreen == TaspiyaScreen.CHARACTER_CUSTOMIZE) {
                        onOpenChooseCharacter()
                    }
                    DrawerItem(Icons.Rounded.Person, Color(0xFFEC4899), "Character Studio (8 Poses)", currentScreen == TaspiyaScreen.CHARACTER_CUSTOMIZE) {
                        onNavigate(TaspiyaScreen.CHARACTER_CUSTOMIZE)
                    }
                    DrawerItem(Icons.Rounded.CameraAlt, Color(0xFF6366F1), "Camera Vision (Live AI)", currentScreen == TaspiyaScreen.CAMERA_VISION) {
                        onNavigate(TaspiyaScreen.CAMERA_VISION)
                    }
                    DrawerItem(Icons.Rounded.QrCodeScanner, Color(0xFF06B6D4), "QR & Document PDF Studio", currentScreen == TaspiyaScreen.QR_STUDIO) {
                        onNavigate(TaspiyaScreen.QR_STUDIO)
                    }
                    DrawerItem(Icons.Rounded.Shield, Color(0xFFF59E0B), "Ethical Security Lab", currentScreen == TaspiyaScreen.SECURITY_LAB) {
                        onNavigate(TaspiyaScreen.SECURITY_LAB)
                    }
                    DrawerItem(Icons.Rounded.Build, Color(0xFF38BDF8), "Power Utilities (Speed/Loans)", currentScreen == TaspiyaScreen.UTILITIES_HUB) {
                        onNavigate(TaspiyaScreen.UTILITIES_HUB)
                    }
                    DrawerItem(Icons.Rounded.Schedule, Color(0xFFEAB308), "Scheduler & WhatsApp Hub", currentScreen == TaspiyaScreen.MSG_SCHEDULER_HUB) {
                        onNavigate(TaspiyaScreen.MSG_SCHEDULER_HUB)
                    }
                    DrawerItem(Icons.Rounded.Code, Color(0xFF10B981), "Code & Project Builder", currentScreen == TaspiyaScreen.BUILDER) {
                        onNavigate(TaspiyaScreen.BUILDER)
                    }
                    DrawerItem(Icons.Rounded.Terminal, Color(0xFF14B8A6), "Termux & Shell Lab", currentScreen == TaspiyaScreen.TERMUX) {
                        onNavigate(TaspiyaScreen.TERMUX)
                    }
                    DrawerItem(Icons.Rounded.Code, Color(0xFF38BDF8), "GitHub Connect & Push", currentScreen == TaspiyaScreen.GITHUB) {
                        onNavigate(TaspiyaScreen.GITHUB)
                    }
                    DrawerItem(Icons.Rounded.NotificationsActive, Color(0xFFF59E0B), "Reminders & Daily Routine", currentScreen == TaspiyaScreen.REMINDERS) {
                        onNavigate(TaspiyaScreen.REMINDERS)
                    }
                    DrawerItem(Icons.Rounded.AccountBalanceWallet, Color(0xFFEC4899), "Mess Expenses", currentScreen == TaspiyaScreen.EXPENSES) {
                        onNavigate(TaspiyaScreen.EXPENSES)
                    }
                }

                DrawerSection("AI & VOICE") {
                    DrawerItem(Icons.Rounded.Key, Color(0xFFF59E0B), "API Key", currentScreen == TaspiyaScreen.API_CONFIG) {
                        onNavigate(TaspiyaScreen.API_CONFIG)
                    }
                    DrawerItem(Icons.Rounded.RecordVoiceOver, Color(0xFF38BDF8), "Select Voice", false) {
                        onOpenSelectVoice()
                    }
                    DrawerItem(Icons.Rounded.Bolt, Color(0xFFA855F7), "Select Model", false) {
                        onOpenSelectModel()
                    }
                    DrawerItem(Icons.Rounded.AutoAwesome, Color(0xFF8B5CF6), "Voice Pack", currentScreen == TaspiyaScreen.VOICE_PACK) {
                        onNavigate(TaspiyaScreen.VOICE_PACK)
                    }
                    DrawerItem(Icons.Rounded.Language, Color(0xFF06B6D4), "Language", currentScreen == TaspiyaScreen.LANGUAGE) {
                        onNavigate(TaspiyaScreen.LANGUAGE)
                    }
                    DrawerItem(Icons.Rounded.Settings, Color(0xFF6366F1), "Preferences", currentScreen == TaspiyaScreen.PREFERENCES) {
                        onNavigate(TaspiyaScreen.PREFERENCES)
                    }
                }

                DrawerSection("APPEARANCE & SETTINGS") {
                    DrawerItem(Icons.Rounded.Settings, Color(0xFF38BDF8), "All Settings (21 Sections)", currentScreen == TaspiyaScreen.SETTINGS_HUB) {
                        onNavigate(TaspiyaScreen.SETTINGS_HUB)
                    }
                    DrawerItem(Icons.Rounded.Palette, Color(0xFFF472B6), "Themes", currentScreen == TaspiyaScreen.THEMES) {
                        onNavigate(TaspiyaScreen.THEMES)
                    }
                    DrawerItem(Icons.Rounded.Settings, Color(0xFF64748B), "Phone Controls", currentScreen == TaspiyaScreen.TOOLS) {
                        onNavigate(TaspiyaScreen.TOOLS)
                    }
                    DrawerItem(Icons.Rounded.BatteryChargingFull, Color(0xFF22C55E), "Battery & Charger", currentScreen == TaspiyaScreen.BATTERY) {
                        onNavigate(TaspiyaScreen.BATTERY)
                    }
                    DrawerItem(Icons.Rounded.PhoneInTalk, Color(0xFF8B5CF6), "Messages & Calls", currentScreen == TaspiyaScreen.MESSAGES_CALLS) {
                        onNavigate(TaspiyaScreen.MESSAGES_CALLS)
                    }
                }

                DrawerSection("CONTROL & SECURITY") {
                    DrawerItem(Icons.Rounded.Security, Color(0xFF06B6D4), "Permissions", currentScreen == TaspiyaScreen.PERMISSIONS) {
                        onNavigate(TaspiyaScreen.PERMISSIONS)
                    }
                    DrawerItem(Icons.Rounded.Bolt, Color(0xFFEAB308), "Automation", currentScreen == TaspiyaScreen.AUTOMATION) {
                        onNavigate(TaspiyaScreen.AUTOMATION)
                    }
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun DrawerSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 2.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun DrawerItem(
    icon: ImageVector,
    badgeColor: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("drawer_item_${label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(badgeColor.copy(alpha = 0.22f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

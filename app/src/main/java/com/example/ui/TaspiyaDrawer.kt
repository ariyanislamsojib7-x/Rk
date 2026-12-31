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
    overlayRunning: Boolean = false,
    onToggleOverlay: () -> Unit = {},
    onNavigate: (TaspiyaScreen) -> Unit,
    onOpenSelectVoice: () -> Unit = {},
    onOpenSelectModel: () -> Unit = {},
    onOpenChooseCharacter: () -> Unit = {},
    onOpenCamera: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val s = LocalAppStrings.current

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
                        R.drawable.tasfiya_logo
                    }
                    val isCustomPhoto = photoFile != null && photoFile.exists()
                    AsyncImage(
                        model = avatarModel,
                        contentDescription = "Tasfiya Ai logo",
                        contentScale = if (isCustomPhoto) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF010100))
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
                            text = s.drawerSubtitle,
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
                                text = if (isOnline) "● ${s.online} • ${settings.geminiModelId.take(16)}" else s.drawerOfflinePill,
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
                DrawerSection(s.sectionAccount) {
                    DrawerItem(Icons.Rounded.Person, Color(0xFF7C3AED), s.itemProfile, currentScreen == TaspiyaScreen.PROFILE, tagKey = "profile") {
                        onNavigate(TaspiyaScreen.PROFILE)
                    }
                    DrawerItem(Icons.Rounded.Group, Color(0xFF8B5CF6), s.itemSavedPeople, currentScreen == TaspiyaScreen.SAVED_PEOPLE, tagKey = "saved_people") {
                        onNavigate(TaspiyaScreen.SAVED_PEOPLE)
                    }
                    DrawerItem(Icons.Rounded.Group, Color(0xFF6366F1), s.itemConversationMemory, currentScreen == TaspiyaScreen.HISTORY, tagKey = "conversation_memory") {
                        onNavigate(TaspiyaScreen.HISTORY)
                    }
                }

                DrawerSection(s.sectionAssistant) {
                    DrawerItem(Icons.Rounded.Home, Color(0xFF38BDF8), s.itemCompanionHome, currentScreen == TaspiyaScreen.HOME, tagKey = "companion_home") {
                        onNavigate(TaspiyaScreen.HOME)
                    }
                    DrawerItem(Icons.Rounded.Apps, Color(0xFF06B6D4), s.itemAllInOneHub, currentScreen == TaspiyaScreen.FEATURE_HUB, tagKey = "all_in_one_hub_search_") {
                        onNavigate(TaspiyaScreen.FEATURE_HUB)
                    }
                    DrawerItem(Icons.AutoMirrored.Rounded.Chat, Color(0xFF0EA5E9), s.itemChat, currentScreen == TaspiyaScreen.CHAT, tagKey = "chat") {
                        onNavigate(TaspiyaScreen.CHAT)
                    }
                    DrawerItem(Icons.Rounded.RecordVoiceOver, Color(0xFFA855F7), s.itemVoiceStudio, currentScreen == TaspiyaScreen.VOICE_STUDIO, tagKey = "voice_studio") {
                        onNavigate(TaspiyaScreen.VOICE_STUDIO)
                    }
                    DrawerItem(Icons.Rounded.Person, Color(0xFFF472B6), s.itemChooseCharacter, currentScreen == TaspiyaScreen.CHARACTER_CUSTOMIZE, tagKey = "choose_your_character") {
                        onOpenChooseCharacter()
                    }
                    DrawerItem(Icons.Rounded.Person, Color(0xFFEC4899), s.itemCharacterStudio, currentScreen == TaspiyaScreen.CHARACTER_CUSTOMIZE, tagKey = "character_studio") {
                        onNavigate(TaspiyaScreen.CHARACTER_CUSTOMIZE)
                    }
                    DrawerItem(Icons.Rounded.CameraAlt, Color(0xFF6366F1), s.itemCameraVision, currentScreen == TaspiyaScreen.CAMERA_VISION, tagKey = "camera_vision") {
                        onNavigate(TaspiyaScreen.CAMERA_VISION)
                    }
                    DrawerItem(Icons.Rounded.QrCodeScanner, Color(0xFF06B6D4), s.itemQrStudio, currentScreen == TaspiyaScreen.QR_STUDIO, tagKey = "qr_studio") {
                        onNavigate(TaspiyaScreen.QR_STUDIO)
                    }
                    DrawerItem(Icons.Rounded.Shield, Color(0xFFF59E0B), s.itemSecurityLab, currentScreen == TaspiyaScreen.SECURITY_LAB, tagKey = "security_lab") {
                        onNavigate(TaspiyaScreen.SECURITY_LAB)
                    }
                    DrawerItem(Icons.Rounded.Build, Color(0xFF38BDF8), s.itemPowerUtilities, currentScreen == TaspiyaScreen.UTILITIES_HUB, tagKey = "power_utilities") {
                        onNavigate(TaspiyaScreen.UTILITIES_HUB)
                    }
                    DrawerItem(Icons.Rounded.Schedule, Color(0xFFEAB308), s.itemSchedulerHub, currentScreen == TaspiyaScreen.MSG_SCHEDULER_HUB, tagKey = "scheduler_hub") {
                        onNavigate(TaspiyaScreen.MSG_SCHEDULER_HUB)
                    }
                    DrawerItem(Icons.Rounded.Code, Color(0xFF10B981), s.itemCodeBuilder, currentScreen == TaspiyaScreen.BUILDER, tagKey = "code_builder") {
                        onNavigate(TaspiyaScreen.BUILDER)
                    }
                    DrawerItem(Icons.Rounded.Terminal, Color(0xFF14B8A6), s.itemTermuxLab, currentScreen == TaspiyaScreen.TERMUX, tagKey = "termux_lab") {
                        onNavigate(TaspiyaScreen.TERMUX)
                    }
                    DrawerItem(Icons.Rounded.Code, Color(0xFF38BDF8), s.itemGithubConnect, currentScreen == TaspiyaScreen.GITHUB, tagKey = "github_connect") {
                        onNavigate(TaspiyaScreen.GITHUB)
                    }
                    DrawerItem(Icons.Rounded.NotificationsActive, Color(0xFFF59E0B), s.itemRemindersRoutine, currentScreen == TaspiyaScreen.REMINDERS, tagKey = "reminders_routine") {
                        onNavigate(TaspiyaScreen.REMINDERS)
                    }
                    DrawerItem(Icons.Rounded.AccountBalanceWallet, Color(0xFFEC4899), s.itemMessExpenses, currentScreen == TaspiyaScreen.EXPENSES, tagKey = "mess_expenses") {
                        onNavigate(TaspiyaScreen.EXPENSES)
                    }
                }

                DrawerSection(s.sectionAiVoice) {
                    DrawerItem(Icons.Rounded.Key, Color(0xFFF59E0B), s.itemApiKey, currentScreen == TaspiyaScreen.API_CONFIG, tagKey = "api_key") {
                        onNavigate(TaspiyaScreen.API_CONFIG)
                    }
                    DrawerItem(Icons.Rounded.RecordVoiceOver, Color(0xFF38BDF8), s.itemSelectVoice, false, tagKey = "select_voice") {
                        onOpenSelectVoice()
                    }
                    DrawerItem(Icons.Rounded.Bolt, Color(0xFFA855F7), s.itemSelectModel, false, tagKey = "select_model") {
                        onOpenSelectModel()
                    }
                    DrawerItem(Icons.Rounded.AutoAwesome, Color(0xFF8B5CF6), s.itemVoicePack, currentScreen == TaspiyaScreen.VOICE_PACK, tagKey = "voice_pack") {
                        onNavigate(TaspiyaScreen.VOICE_PACK)
                    }
                    DrawerItem(Icons.Rounded.Language, Color(0xFF06B6D4), s.itemLanguage, currentScreen == TaspiyaScreen.LANGUAGE, tagKey = "language") {
                        onNavigate(TaspiyaScreen.LANGUAGE)
                    }
                    DrawerItem(Icons.Rounded.Settings, Color(0xFF6366F1), s.itemPreferences, currentScreen == TaspiyaScreen.PREFERENCES, tagKey = "preferences") {
                        onNavigate(TaspiyaScreen.PREFERENCES)
                    }
                }

                DrawerSection(s.sectionAppearance) {
                    DrawerItem(Icons.Rounded.Settings, Color(0xFF38BDF8), s.itemAllSettings, currentScreen == TaspiyaScreen.SETTINGS_HUB, tagKey = "all_settings") {
                        onNavigate(TaspiyaScreen.SETTINGS_HUB)
                    }
                    DrawerItem(Icons.Rounded.Palette, Color(0xFFF472B6), s.itemThemes, currentScreen == TaspiyaScreen.THEMES, tagKey = "themes") {
                        onNavigate(TaspiyaScreen.THEMES)
                    }
                    DrawerItem(Icons.Rounded.Settings, Color(0xFF64748B), s.itemPhoneControls, currentScreen == TaspiyaScreen.TOOLS, tagKey = "phone_controls") {
                        onNavigate(TaspiyaScreen.TOOLS)
                    }
                    DrawerItem(Icons.Rounded.BatteryChargingFull, Color(0xFF22C55E), s.itemBatteryCharger, currentScreen == TaspiyaScreen.BATTERY, tagKey = "battery_charger") {
                        onNavigate(TaspiyaScreen.BATTERY)
                    }
                    DrawerItem(Icons.Rounded.PhoneInTalk, Color(0xFF8B5CF6), s.itemMessagesCalls, currentScreen == TaspiyaScreen.MESSAGES_CALLS, tagKey = "messages_calls") {
                        onNavigate(TaspiyaScreen.MESSAGES_CALLS)
                    }
                }

                DrawerSection(s.sectionControlSecurity) {
                    DrawerItem(
                        icon = Icons.Rounded.AutoAwesome,
                        badgeColor = if (overlayRunning) Color(0xFF10B981) else Color(0xFF38BDF8),
                        label = if (overlayRunning) "Floating Bubble (ON)" else "Floating Bubble Overlay",
                        selected = overlayRunning,
                        tagKey = "floating_bubble_overlay"
                    ) {
                        onToggleOverlay()
                    }
                    DrawerItem(Icons.Rounded.Security, Color(0xFF06B6D4), s.itemPermissions, currentScreen == TaspiyaScreen.PERMISSIONS, tagKey = "permissions") {
                        onNavigate(TaspiyaScreen.PERMISSIONS)
                    }
                    DrawerItem(Icons.Rounded.Bolt, Color(0xFFEAB308), s.itemAutomation, currentScreen == TaspiyaScreen.AUTOMATION, tagKey = "automation") {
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
    tagKey: String = label,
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
            .testTag("drawer_item_${tagKey.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"),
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

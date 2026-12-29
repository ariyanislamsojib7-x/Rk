package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private data class FeatureCardEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val icon: ImageVector,
    val accent: Color,
    val keywords: String,
    val onOpen: () -> Unit
)

@Composable
fun FeatureDirectoryScreen(
    onNavigate: (TaspiyaScreen) -> Unit,
    onOpenUtilityTab: (Int) -> Unit,
    onOpenMsgSchedulerTab: (Int) -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val features = remember {
        listOf(
            FeatureCardEntry("chat", "AI Chat (Smart Talk)", "স্মার্ট চ্যাট ও বাংলা/ইংরেজি AI", "AI & Voice", Icons.AutoMirrored.Rounded.Chat, Color(0xFF38BDF8), "chat gemini ai talk bangla english hindi") { onNavigate(TaspiyaScreen.CHAT) },
            FeatureCardEntry("voice", "Voice Studio (Hands-Free)", "নিরবচ্ছিন্ন ভয়েস ও ওয়েক ওয়ার্ড", "AI & Voice", Icons.Rounded.RecordVoiceOver, Color(0xFFA855F7), "voice mic live handsfree aoede elevenlabs") { onNavigate(TaspiyaScreen.VOICE_STUDIO) },
            FeatureCardEntry("character", "Character Studio (8 Poses)", "৮টি পোজ ও ব্যাকগ্রাউন্ড", "AI & Voice", Icons.Rounded.Face, Color(0xFFF472B6), "anime avatar pose studio background") { onNavigate(TaspiyaScreen.CHARACTER_CUSTOMIZE) },
            FeatureCardEntry("vision", "Camera Vision (Live AI)", "লাইভ ক্যামেরা, অবজেক্ট ও OCR", "Camera & QR", Icons.Rounded.CameraAlt, Color(0xFF6366F1), "camera ocr vision describe object photo") { onNavigate(TaspiyaScreen.CAMERA_VISION) },
            FeatureCardEntry("qr", "QR Scanner & Generator", "QR স্ক্যান, তৈরি ও PDF স্ক্যান", "Camera & QR", Icons.Rounded.QrCodeScanner, Color(0xFF06B6D4), "qr barcode scan generator document pdf") { onNavigate(TaspiyaScreen.QR_STUDIO) },
            FeatureCardEntry("docs", "Document Scanner (PDF)", "ছবি থেকে পরিষ্কার PDF", "Camera & QR", Icons.Rounded.DocumentScanner, Color(0xFF14B8A6), "doc scan pdf receipt contrast") { onNavigate(TaspiyaScreen.QR_STUDIO) },
            FeatureCardEntry("tools", "Phone Controls & Apps", "ওয়াইফাই, ব্লুটুথ, অ্যাপ লঞ্চার", "Device", Icons.Rounded.PhoneAndroid, Color(0xFF38BDF8), "wifi bluetooth brightness volume app launcher permissions") { onNavigate(TaspiyaScreen.TOOLS) },
            FeatureCardEntry("battery", "Battery Announcer", "চার্জার ও লো-ব্যাটারি ভয়েস", "Device", Icons.Rounded.BatteryChargingFull, Color(0xFF22C55E), "battery charge alert plug unplug") { onNavigate(TaspiyaScreen.BATTERY) },
            FeatureCardEntry("perms", "Permissions Hub", "সব অনুমতি ও সিস্টেম সেটিংস", "Device", Icons.Rounded.Security, Color(0xFF0EA5E9), "permission accessibility overlay dnd") { onNavigate(TaspiyaScreen.PERMISSIONS) },
            FeatureCardEntry("security", "Ethical Security Lab", "পাসওয়ার্ড, IP, হেডার, পোর্ট ও গাইড", "Security", Icons.Rounded.Shield, Color(0xFFF59E0B), "security password ip wifi dns header port scan ethical hacking") { onNavigate(TaspiyaScreen.SECURITY_LAB) },
            FeatureCardEntry("builder", "Code & App Builder", "ওয়েবসাইট ও Android প্রজেক্ট বিল্ডার", "Termux & Code", Icons.Rounded.Code, Color(0xFF10B981), "code website android project zip apk builder") { onNavigate(TaspiyaScreen.BUILDER) },
            FeatureCardEntry("termux", "Termux & Shell Lab", "লিনাক্স ও পাইথন কমান্ড প্ল্যানার", "Termux & Code", Icons.Rounded.Terminal, Color(0xFF14B8A6), "termux linux python script terminal shell") { onNavigate(TaspiyaScreen.TERMUX) },
            FeatureCardEntry("github", "GitHub Connect & APK", "রিপো পুশ ও APK বিল্ড", "Termux & Code", Icons.Rounded.Code, Color(0xFF60A5FA), "github repo workflow actions apk push") { onNavigate(TaspiyaScreen.GITHUB) },
            FeatureCardEntry("scheduler", "Task Scheduler (WorkManager)", "শিডিউল্ড নোটিফিকেশন ও অটোমেশন", "Automation", Icons.Rounded.Schedule, Color(0xFFEAB308), "schedule task workmanager automation timer notification") { onOpenMsgSchedulerTab(0) },
            FeatureCardEntry("whatsapp", "WhatsApp & Messenger", "টেমপ্লেট ও নিশ্চিত মেসেজ কম্পোজার", "Automation", Icons.Rounded.Chat, Color(0xFF22C55E), "whatsapp messenger template reply message") { onOpenMsgSchedulerTab(1) },
            FeatureCardEntry("notif_history", "Notification History", "গুরুত্বপূর্ণ ও OTP-সুরক্ষিত লগ", "Automation", Icons.Rounded.History, Color(0xFF8B5CF6), "notification history log reader alert") { onOpenMsgSchedulerTab(2) },
            FeatureCardEntry("auto", "Automation Master", "ব্যাকগ্রাউন্ড ও অটো কন্ট্রোল", "Automation", Icons.Rounded.Bolt, Color(0xFFF97316), "automation master pause stop background mic") { onNavigate(TaspiyaScreen.AUTOMATION) },
            FeatureCardEntry("speed", "Internet Speed Test", "লাইভ পিং ও Mbps স্পিড টেস্ট", "Utilities", Icons.Rounded.Speed, Color(0xFF06B6D4), "speed test mbps ping internet") { onOpenUtilityTab(0) },
            FeatureCardEntry("recorder", "Voice Recorder", "অডিও রেকর্ড, প্লে ও শেয়ার", "Utilities", Icons.Rounded.Mic, Color(0xFFEF4444), "recorder audio mic m4a") { onOpenUtilityTab(1) },
            FeatureCardEntry("clipboard", "Clipboard Manager", "কপি হিস্ট্রি ও পিন স্নিপেট", "Utilities", Icons.Rounded.ContentPaste, Color(0xFFA855F7), "clipboard copy paste history pin") { onOpenUtilityTab(2) },
            FeatureCardEntry("loans", "Loan Tracker", "দেনা-পাওনা ও রিমাইন্ডার", "Utilities", Icons.Rounded.AccountBalance, Color(0xFF10B981), "loan lend borrow tracker money payment") { onOpenUtilityTab(3) },
            FeatureCardEntry("specs", "Storage & Device Info", "স্টোরেজ, RAM ও ব্যাটারি হেলথ", "Utilities", Icons.Rounded.Storage, Color(0xFF38BDF8), "storage ram cpu battery health specs device info") { onOpenUtilityTab(4) },
            FeatureCardEntry("expenses", "Mess Expenses", "মেস ও দৈনন্দিন খরচ হিসাব", "Utilities", Icons.Rounded.AccountBalanceWallet, Color(0xFFEC4899), "expense budget mess taka") { onNavigate(TaspiyaScreen.EXPENSES) },
            FeatureCardEntry("reminders", "Reminders & Tasks", "দ্রুত টাস্ক ও চেকলিস্ট", "Utilities", Icons.Rounded.NotificationsActive, Color(0xFFF59E0B), "reminder todo task checklist") { onNavigate(TaspiyaScreen.REMINDERS) },
            FeatureCardEntry("api", "API & ElevenLabs Config", "Gemini মডেল ও ভয়েস কী", "Settings", Icons.Rounded.AutoAwesome, Color(0xFFA855F7), "api key gemini elevenlabs model instructions") { onNavigate(TaspiyaScreen.API_CONFIG) },
            FeatureCardEntry("themes", "Neon Themes & Dark/Light", "রঙ, ডার্ক/লাইট/সিস্টেম মোড", "Settings", Icons.Rounded.Palette, Color(0xFFF472B6), "theme dark light system neon purple cyan") { onNavigate(TaspiyaScreen.THEMES) },
            FeatureCardEntry("settings_hub", "All Settings (21 Sections)", "সম্পূর্ণ কন্ট্রোল ও ডায়াগনস্টিকস", "Settings", Icons.Rounded.Settings, Color(0xFF94A3B8), "settings privacy license diagnostics about") { onNavigate(TaspiyaScreen.SETTINGS_HUB) }
        )
    }

    val categories = listOf("All", "AI & Voice", "Camera & QR", "Security", "Termux & Code", "Automation", "Device", "Utilities", "Settings")

    val filtered = remember(query, selectedCategory, features) {
        features.filter { f ->
            val catOk = selectedCategory == "All" || f.category == selectedCategory
            val q = query.trim().lowercase()
            val qOk = q.isEmpty() || f.title.lowercase().contains(q) || f.subtitle.lowercase().contains(q) || f.keywords.contains(q)
            catOk && qOk
        }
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
            title = "All-in-One Hub",
            subtitle = "${features.size} functional modules • বাংলা & English",
            onBack = onBack,
            testTagPrefix = "feature_hub"
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search features (e.g., QR, Speed, Security, Loan…)") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("feature_hub_search")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        filtered.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, item.accent.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 108.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = item.onOpen)
                            .testTag("hub_card_${item.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(item.accent.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(item.icon, contentDescription = item.title, tint = item.accent, modifier = Modifier.size(21.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                item.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        if (filtered.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("No matching features for \"$query\".", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

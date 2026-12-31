package com.example.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.PermissionStatusItem
import com.example.data.AssistantSettings
import com.example.tools.DeviceTelemetry
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.adaptiveBodyFont
import kotlin.math.roundToInt

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun TemplateEditorBlock(
    label: String,
    value: String,
    defaultTemplate: String,
    onSave: (String) -> Unit,
    onPreview: (String) -> Unit
) {
    var draft by remember(value) { mutableStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = {
                draft = it
                onSave(it)
            },
            label = { Text(label) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = adaptiveBodyFont(draft)),
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onPreview(draft) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("শুনুন")
            }
            OutlinedButton(
                onClick = {
                    draft = defaultTemplate
                    onSave(defaultTemplate)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("ডিফল্ট কথা")
            }
        }
    }
}

@Composable
fun MessagesCallsScreen(
    settings: AssistantSettings,
    notificationAccessConnected: Boolean,
    onOpenNotifSettings: () -> Unit,
    onToggleWhatsApp: (Boolean) -> Unit,
    onToggleTelegram: (Boolean) -> Unit,
    onToggleMessenger: (Boolean) -> Unit,
    onToggleInstagram: (Boolean) -> Unit,
    onToggleReadBody: (Boolean) -> Unit,
    onToggleCallAnnounce: (Boolean) -> Unit,
    onUpdateCallTemplate: (String) -> Unit,
    onPreviewTemplate: (String) -> Unit,
    onBack: () -> Unit
) {
    val defaults = remember { AssistantSettings() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "Messages & Calls",
            subtitle = "Voice announcements for incoming chats & calls",
            onBack = onBack,
            testTagPrefix = "msg_calls"
        )

        if (!notificationAccessConnected) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = StatusAmber.copy(alpha = 0.6f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusAmber)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notification Access Needed", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "Enable Notification Access so Taspiya Ai can announce messages (OTP codes stay hidden).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onOpenNotifSettings,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Open Notification Access Settings")
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "App Message Announcements",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            ToggleRow("WhatsApp", "Announce incoming WhatsApp chats", settings.msgAnnounceWhatsApp, onToggleWhatsApp, "msg_wa_switch")
            ToggleRow("Telegram", "Announce incoming Telegram messages", settings.msgAnnounceTelegram, onToggleTelegram, "msg_tg_switch")
            ToggleRow("Messenger", "Announce Facebook Messenger alerts", settings.msgAnnounceMessenger, onToggleMessenger, "msg_msgr_switch")
            ToggleRow("Instagram", "Announce Instagram DM alerts", settings.msgAnnounceInstagram, onToggleInstagram, "msg_ig_switch")
            ToggleRow("Read message body", "Speak short preview (OTP always redacted)", settings.msgReadBody, onToggleReadBody, "msg_body_switch")
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Incoming Call Announcer",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            ToggleRow(
                title = "Announce incoming calls",
                subtitle = "Use {call} for your name and {who} for caller name",
                checked = settings.callAnnounceEnabled,
                onCheckedChange = onToggleCallAnnounce,
                testTag = "call_announce_switch"
            )
            Spacer(Modifier.height(8.dp))
            TemplateEditorBlock(
                label = "Call announcement (বাংলা / English)",
                value = settings.callAnnounceTemplate,
                defaultTemplate = defaults.callAnnounceTemplate,
                onSave = onUpdateCallTemplate,
                onPreview = onPreviewTemplate
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun BatteryAnnouncerScreen(
    settings: AssistantSettings,
    telemetry: DeviceTelemetry,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePlug: (Boolean) -> Unit,
    onToggleUnplug: (Boolean) -> Unit,
    onToggleLow: (Boolean) -> Unit,
    onUpdateLowPercent: (Int) -> Unit,
    onToggleFull: (Boolean) -> Unit,
    onUpdateFullPercent: (Int) -> Unit,
    onUpdatePlugTemplate: (String) -> Unit,
    onUpdateUnplugTemplate: (String) -> Unit,
    onUpdateLowTemplate: (String) -> Unit,
    onUpdateFullTemplate: (String) -> Unit,
    onPreviewTemplate: (String) -> Unit,
    onBack: () -> Unit
) {
    val defaults = remember { AssistantSettings() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "Battery & Charger",
            subtitle = "Live Bengali voice alerts when charging changes",
            onBack = onBack,
            testTagPrefix = "battery"
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(StatusEmerald.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(30.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${telemetry.batteryPercent}% • ${if (telemetry.isCharging) "Charging" else "On Battery"}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Auto-detected live • {level} = ${telemetry.batteryPercent}%, {call} = ${settings.ownerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            ToggleRow("Enable Battery Announcer", "Master switch for all battery voice alerts", settings.batteryAnnounceEnabled, onToggleEnabled, "bat_master_switch")
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            ToggleRow("Charger plugged in", null, settings.batteryPlugEnabled, onTogglePlug, "bat_plug_switch")
            TemplateEditorBlock("Plugged-in speech", settings.batteryPlugTemplate, defaults.batteryPlugTemplate, onUpdatePlugTemplate, onPreviewTemplate)
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            ToggleRow("Charger unplugged", null, settings.batteryUnplugEnabled, onToggleUnplug, "bat_unplug_switch")
            TemplateEditorBlock("Unplugged speech", settings.batteryUnplugTemplate, defaults.batteryUnplugTemplate, onUpdateUnplugTemplate, onPreviewTemplate)
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            ToggleRow("Low battery alert (${settings.batteryLowPercent}%)", null, settings.batteryLowEnabled, onToggleLow, "bat_low_switch")
            Slider(
                value = settings.batteryLowPercent.toFloat(),
                onValueChange = { onUpdateLowPercent(it.roundToInt()) },
                valueRange = 5f..45f
            )
            TemplateEditorBlock("Low battery speech", settings.batteryLowTemplate, defaults.batteryLowTemplate, onUpdateLowTemplate, onPreviewTemplate)
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            ToggleRow("Full battery alert (${settings.batteryFullPercent}%)", null, settings.batteryFullEnabled, onToggleFull, "bat_full_switch")
            Slider(
                value = settings.batteryFullPercent.toFloat(),
                onValueChange = { onUpdateFullPercent(it.roundToInt()) },
                valueRange = 70f..100f
            )
            TemplateEditorBlock("Full battery speech", settings.batteryFullTemplate, defaults.batteryFullTemplate, onUpdateFullTemplate, onPreviewTemplate)
        }

        Spacer(Modifier.height(16.dp))
    }
}

private data class SpecialPermissionEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val granted: Boolean,
    val intentAction: String,
    val usesPackageUri: Boolean = false
)

@Composable
fun PermissionsHubScreen(
    permissionStatuses: List<PermissionStatusItem>,
    onRequestPermission: (PermissionStatusItem) -> Unit,
    onRunGuidedSetup: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val specialItems = remember(context, permissionStatuses) {
        val canOverlay = Settings.canDrawOverlays(context)
        val canWrite = Settings.System.canWrite(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dndGranted = nm.isNotificationPolicyAccessGranted
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)

        listOf(
            SpecialPermissionEntry(
                id = "overlay",
                title = "Display Over Other Apps",
                subtitle = "Optional floating companion controls",
                granted = canOverlay,
                intentAction = Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                usesPackageUri = true
            ),
            SpecialPermissionEntry(
                id = "write_settings",
                title = "Modify System Settings",
                subtitle = "Adjust screen brightness by voice",
                granted = canWrite,
                intentAction = Settings.ACTION_MANAGE_WRITE_SETTINGS,
                usesPackageUri = true
            ),
            SpecialPermissionEntry(
                id = "dnd",
                title = "Do Not Disturb Access",
                subtitle = "Toggle silent / DND mode hands-free",
                granted = dndGranted,
                intentAction = Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            ),
            SpecialPermissionEntry(
                id = "battery_opt",
                title = "Ignore Battery Optimization",
                subtitle = "Keep background voice listening reliable",
                granted = batteryIgnored,
                intentAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                } else Settings.ACTION_SETTINGS,
                usesPackageUri = true
            )
        )
    }

    val totalCount = permissionStatuses.size + specialItems.size
    val grantedCount = permissionStatuses.count { it.granted } + specialItems.count { it.granted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenTopHeader(
            title = "Permissions",
            subtitle = "$grantedCount of $totalCount permissions enabled",
            onBack = onBack,
            testTagPrefix = "permissions"
        )

        Button(
            onClick = onRunGuidedSetup,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_guided_perm_setup_btn")
        ) {
            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Run Guided Setup (1/2 & 2/2)")
        }

        permissionStatuses.forEach { item ->
            PermissionCardRow(
                title = item.title,
                subtitle = item.subtitle,
                granted = item.granted,
                onClick = { onRequestPermission(item) },
                testTag = "perm_item_${item.id}"
            )
        }

        Text(
            text = "ADVANCED ANDROID CONTROLS",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
        )

        specialItems.forEach { sp ->
            PermissionCardRow(
                title = sp.title,
                subtitle = sp.subtitle,
                granted = sp.granted,
                onClick = {
                    runCatching {
                        val intent = Intent(sp.intentAction).apply {
                            if (sp.usesPackageUri) {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                },
                testTag = "perm_special_${sp.id}"
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PermissionCardRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) StatusEmerald.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                contentDescription = null,
                tint = if (granted) StatusEmerald else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusBadge(
                label = if (granted) "ALLOWED" else "TAP TO GRANT",
                color = if (granted) StatusEmerald else StatusAmber
            )
        }
    }
}

@Composable
fun AutomationScreen(
    settings: AssistantSettings,
    foregroundServiceRunning: Boolean,
    notificationAccessConnected: Boolean,
    termuxInstalled: Boolean,
    pendingRemindersCount: Int,
    onToggleMaster: (Boolean) -> Unit,
    onTogglePause: (Boolean) -> Unit,
    onStopAll: () -> Unit,
    onToggleBgMic: (Boolean) -> Unit,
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
            title = "Automation",
            subtitle = "Live background services & quick safety controls",
            onBack = onBack,
            testTagPrefix = "automation"
        )

        // Status tiles grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AutomationStatCard(
                title = "Floating Bubble",
                value = if (foregroundServiceRunning) "Active (BG)" else "Off",
                color = if (foregroundServiceRunning) StatusEmerald else StatusAmber,
                icon = Icons.Rounded.Bolt,
                modifier = Modifier.weight(1f)
            )
            AutomationStatCard(
                title = "Notifications",
                value = if (notificationAccessConnected) "Connected" else "Off",
                color = if (notificationAccessConnected) StatusEmerald else StatusCoral,
                icon = Icons.Rounded.NotificationsActive,
                modifier = Modifier.weight(1f)
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AutomationStatCard(
                title = "Termux",
                value = if (termuxInstalled) "Ready" else "Not found",
                color = if (termuxInstalled) StatusEmerald else StatusAmber,
                icon = Icons.Rounded.Terminal,
                modifier = Modifier.weight(1f)
            )
            AutomationStatCard(
                title = "Reminders",
                value = "$pendingRemindersCount pending",
                color = MaterialTheme.colorScheme.primary,
                icon = Icons.Rounded.NotificationsActive,
                modifier = Modifier.weight(1f)
            )
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Master Controls",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            ToggleRow(
                title = "Automation Enabled",
                subtitle = if (settings.automationPaused) "Currently paused" else "Battery, call & notification automation active",
                checked = settings.automationEnabled,
                onCheckedChange = onToggleMaster,
                testTag = "auto_master_switch"
            )
            ToggleRow(
                title = "Floating Bubble Overlay (Background Mode)",
                subtitle = "Background listening runs ONLY while the floating bubble is ON",
                checked = foregroundServiceRunning,
                onCheckedChange = onToggleBgMic,
                testTag = "auto_bg_mic_switch"
            )

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onTogglePause(!settings.automationPaused) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("auto_pause_btn")
                ) {
                    Icon(
                        if (settings.automationPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (settings.automationPaused) "Resume" else "Pause")
                }
                Button(
                    onClick = onStopAll,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCoral, contentColor = Color.White),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("auto_stop_all_btn")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop All")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AutomationStatCard(
    title: String,
    value: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(8.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = color)
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

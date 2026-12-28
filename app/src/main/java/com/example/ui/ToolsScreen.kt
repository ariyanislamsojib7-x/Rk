package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.services.NotificationDigest
import com.example.tools.ContactCandidate
import com.example.tools.DeviceTelemetry
import com.example.tools.InstalledAppInfo
import com.example.tools.JarvisTool
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun ToolsScreen(
    telemetry: DeviceTelemetry,
    installedApps: List<InstalledAppInfo>,
    registeredTools: List<JarvisTool>,
    contacts: List<ContactCandidate>,
    notifications: List<NotificationDigest>,
    accessibilityConnected: Boolean,
    notificationAccessConnected: Boolean,
    onRefresh: () -> Unit,
    onQuickTool: (String, Map<String, String>) -> Unit,
    onSearchContacts: (String) -> Unit,
    onLaunchApp: (String) -> Unit
) {
    var appQuery by remember { mutableStateOf("") }
    var contactQuery by remember { mutableStateOf("") }
    val filteredApps = remember(installedApps, appQuery) {
        if (appQuery.isBlank()) installedApps.take(12)
        else installedApps.filter {
            it.label.contains(appQuery, ignoreCase = true) ||
                it.packageName.contains(appQuery, ignoreCase = true)
        }.take(16)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("DEVICE CONTROLS", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "${telemetry.androidVersion} • ${telemetry.installedAppCount} apps visible",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_telemetry_button")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh device telemetry", tint = ElectricCyan)
                }
            }
        }

        // Live Telemetry Panel
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("LIVE TELEMETRY", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricBlock("Battery", "${telemetry.batteryPercent}%", if (telemetry.isCharging) "Charging" else "${telemetry.batteryTempC}°C")
                    MetricBlock("Network", telemetry.networkType, if (telemetry.mediaActive) "Audio Active" else "Idle")
                    MetricBlock("Storage", "%.1f GB".format(telemetry.availableStorageGb), "of %.0f GB".format(telemetry.totalStorageGb))
                    MetricBlock("RAM", "%.1f GB".format(telemetry.availableRamGb), "free")
                }
            }
        }

        // Device Settings & Utility Grid
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("SYSTEM ACTIONS", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(Modifier.height(10.dp))
                val actions = listOf(
                    Triple(Icons.Rounded.Wifi, "Wi-Fi") { onQuickTool("open_settings", mapOf("section" to "wifi")) },
                    Triple(Icons.Rounded.Bluetooth, "Bluetooth") { onQuickTool("open_settings", mapOf("section" to "bluetooth")) },
                    Triple(Icons.Rounded.DisplaySettings, "Display") { onQuickTool("open_settings", mapOf("section" to "display")) },
                    Triple(Icons.Rounded.VolumeUp, "Sound") { onQuickTool("open_settings", mapOf("section" to "sound")) },
                    Triple(Icons.Rounded.CameraAlt, "Camera") { onQuickTool("open_camera", mapOf("mode" to "photo")) },
                    Triple(Icons.Rounded.Alarm, "Alarm") { onQuickTool("create_alarm", mapOf("hour" to "7", "minute" to "0", "label" to "Morning Alarm")) },
                    Triple(Icons.Rounded.Calculate, "Calc") { onQuickTool("open_calculator", emptyMap()) },
                    Triple(Icons.Rounded.FolderOpen, "Files/PDF") { onQuickTool("open_file_picker", mapOf("mime_type" to "application/pdf")) }
                )
                actions.chunked(4).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { (icon, label, action) ->
                            ControlTile(
                                icon = icon,
                                label = label,
                                onClick = action,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onQuickTool("open_settings", mapOf("section" to "accessibility")) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (accessibilityConnected) "A11y Active" else "Enable A11y", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onQuickTool("open_settings", mapOf("section" to "notifications")) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (notificationAccessConnected) "Notif On" else "Notif Access", maxLines = 1)
                    }
                }
            }
        }

        // Safe Contact Search & WhatsApp/Call workflow
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("SAFE COMMUNICATION", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = contactQuery,
                        onValueChange = { contactQuery = it },
                        placeholder = { Text("Search name or বাবা / Father") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("contact_search_input")
                    )
                    OutlinedButton(
                        onClick = { onSearchContacts(contactQuery) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("contact_search_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search contacts")
                    }
                }
                if (contacts.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    contacts.take(5).forEach { contact ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.titleSmall)
                                Text(contact.phoneNumber, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = {
                                    onQuickTool("call_phone", mapOf("recipient" to contact.name, "phone" to contact.phoneNumber))
                                }
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = "Call ${contact.name}", tint = StatusEmerald)
                            }
                            IconButton(
                                onClick = {
                                    onQuickTool(
                                        "prepare_whatsapp",
                                        mapOf(
                                            "recipient" to contact.name,
                                            "phone" to contact.phoneNumber,
                                            "message" to "Hello ${contact.name}"
                                        )
                                    )
                                }
                            ) {
                                Icon(Icons.Rounded.Chat, contentDescription = "WhatsApp ${contact.name}", tint = ElectricCyan)
                            }
                        }
                    }
                }
            }
        }

        // Optional Notification Digest
        if (notificationAccessConnected && notifications.isNotEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("ACTIVE NOTIFICATIONS (OTP REDACTED)", style = MaterialTheme.typography.labelMedium, color = StatusAmber)
                    Spacer(Modifier.height(8.dp))
                    notifications.take(4).forEach { n ->
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text("${n.appPackage} • ${n.title}", style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                            Text(n.preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                }
            }
        }

        // Installed App Launcher
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text("APP LAUNCHER", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = appQuery,
                    onValueChange = { appQuery = it },
                    placeholder = { Text("Search installed apps…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("app_search_input")
                )
                Spacer(Modifier.height(8.dp))
                filteredApps.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { app ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onLaunchApp(app.packageName) },
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Extensible Tool Registry Explorer
        item {
            Text(
                text = "EXTENSIBLE TOOL REGISTRY (${registeredTools.size})",
                style = MaterialTheme.typography.labelMedium,
                color = NeonViolet,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        items(registeredTools, key = { it.name }) { tool ->
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(tool.name, style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                    StatusBadge(
                        label = if (tool.isSensitive) "${tool.category.label} • CONFIRM" else tool.category.label,
                        color = if (tool.isSensitive) StatusAmber else NeonViolet
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MetricBlock(label: String, value: String, sub: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(sub, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
    }
}

@Composable
private fun ControlTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("control_tile_${label.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = ElectricCyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

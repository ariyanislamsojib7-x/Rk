package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.NotificationLogEntity
import com.example.data.ScheduledTaskEntity
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessageAndSchedulerHubScreen(
    initialTab: Int = 0,
    scheduledTasks: List<ScheduledTaskEntity>,
    notificationLogs: List<NotificationLogEntity>,
    notificationAccessConnected: Boolean,
    onOpenNotifSettings: () -> Unit,
    onScheduleTask: (title: String, message: String, delayMinutes: Long) -> Unit,
    onCancelTask: (ScheduledTaskEntity) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearNotificationLogs: () -> Unit,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("Task Scheduler", "WhatsApp / Messenger", "Notif History")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "Automation & Messaging",
            subtitle = "WorkManager scheduler, confirmed chats & history",
            onBack = onBack,
            testTagPrefix = "msg_scheduler_hub"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                FilterChip(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("msg_hub_tab_$idx")
                )
            }
        }

        when (tab) {
            0 -> SchedulerTab(scheduledTasks, onScheduleTask, onCancelTask, onDeleteTask)
            1 -> MessagingTemplatesTab()
            2 -> NotificationHistoryTab(notificationLogs, notificationAccessConnected, onOpenNotifSettings, onClearNotificationLogs)
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SchedulerTab(
    tasks: List<ScheduledTaskEntity>,
    onScheduleTask: (String, String, Long) -> Unit,
    onCancelTask: (ScheduledTaskEntity) -> Unit,
    onDeleteTask: (Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var delayMin by remember { mutableStateOf("15") }
    val fmt = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.US) }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Schedule Notification (WorkManager)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Notification message / reminder") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = delayMin,
                onValueChange = { delayMin = it.filter(Char::isDigit) },
                label = { Text("Minutes from now") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            listOf(5, 30, 60).forEach { preset ->
                OutlinedButton(onClick = { delayMin = preset.toString() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("${preset}m")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val mins = delayMin.toLongOrNull()?.coerceAtLeast(1L) ?: 15L
                if (title.isNotBlank()) {
                    onScheduleTask(title.trim(), message.trim(), mins)
                    title = ""; message = ""
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("schedule_task_btn")
        ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Schedule Task")
        }
    }

    tasks.forEach { task ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                    if (task.message.isNotBlank()) {
                        Text(task.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "${if (task.isCancelled) "Cancelled" else "Scheduled"} • ${fmt.format(Date(task.triggerAtMillis))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (task.isCancelled) StatusCoral else StatusEmerald
                    )
                }
                if (!task.isCancelled) {
                    IconButton(onClick = { onCancelTask(task) }) {
                        Icon(Icons.Rounded.Cancel, contentDescription = "Cancel scheduled task", tint = StatusAmber)
                    }
                }
                IconButton(onClick = { onDeleteTask(task.id) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete task", tint = StatusCoral)
                }
            }
        }
    }
}

@Composable
private fun MessagingTemplatesTab() {
    val context = LocalContext.current
    var phone by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val templates = listOf(
        "আমি এখন ব্যস্ত আছি, একটু পরে কল করব।" to "Busy (BN)",
        "I'm on my way, reaching in 15 minutes!" to "On my way",
        "Assalamu Alaikum, how are you?" to "Greeting",
        "Please send me the details on WhatsApp." to "Request Info",
        "ধন্যবাদ, পরে কথা হবে!" to "Thanks (BN)"
    )

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Chat, contentDescription = null, tint = StatusEmerald)
            Text("WhatsApp & Messenger Composer", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(4.dp))
        Text("Opens the official app with your drafted message so you always confirm before sending.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone with country code (e.g., 8801XXXXXXXXX)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            label = { Text("Message draft") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val encoded = URLEncoder.encode(message, "UTF-8")
                    val digits = phone.filter(Char::isDigit)
                    val uri = if (digits.isNotBlank()) {
                        Uri.parse("https://wa.me/$digits?text=$encoded")
                    } else {
                        Uri.parse("https://wa.me/?text=$encoded")
                    }
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure {
                        Toast.makeText(context, "WhatsApp not available.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("WhatsApp")
            }
            OutlinedButton(
                onClick = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, message)
                            `package` = "com.facebook.orca"
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }.onFailure {
                        val fallback = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, message)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(fallback, "Share Message").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Messenger") }
        }
    }

    Text("Quick Reply Templates", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    templates.forEach { (body, badge) ->
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { message = body }
        ) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(body, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                StatusBadge(label = badge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun NotificationHistoryTab(
    logs: List<NotificationLogEntity>,
    connected: Boolean,
    onOpenSettings: () -> Unit,
    onClearAll: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.US) }

    if (!connected) {
        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = StatusAmber.copy(alpha = 0.55f)) {
            Text("Notification Access Required", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text("Enable Notification Access so Tasfiya Ai can keep your private searchable notification log (OTPs are always redacted).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Open Notification Settings")
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text("Saved History (${logs.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        if (logs.isNotEmpty()) {
            TextButton(onClick = onClearAll, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Clear All", color = StatusCoral)
            }
        }
    }

    if (logs.isEmpty()) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("No notifications logged yet. Incoming alerts will appear here once Notification Access is enabled.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        logs.forEach { log ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (log.isImportant) StatusAmber.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (log.isImportant) Icon(Icons.Rounded.Star, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(14.dp))
                            Text("${log.appName} • ${log.title}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                        Text(fmt.format(Date(log.timestamp)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (log.preview.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(log.preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                    }
                }
            }
        }
    }
}

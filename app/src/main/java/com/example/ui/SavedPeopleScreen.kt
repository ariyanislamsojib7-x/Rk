package com.example.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.SavedPersonEntity
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

private data class ContactAppChannel(
    val label: String,
    val hint: String,
    val color: Color,
    val icon: ImageVector
)

private val CONTACT_CHANNELS = listOf(
    ContactAppChannel("SMS", "Phone number with country code.", Color(0xFF3B82F6), Icons.Rounded.Sms),
    ContactAppChannel("WhatsApp", "WhatsApp number with country code. Leave empty to use phone number.", Color(0xFF22C55E), Icons.Rounded.Chat),
    ContactAppChannel("WA Business", "WhatsApp Business number with country code.", Color(0xFF10B981), Icons.Rounded.Business),
    ContactAppChannel("Telegram", "Telegram @username or phone number.", Color(0xFF38BDF8), Icons.Rounded.Send),
    ContactAppChannel("Messenger", "Messenger profile name or username.", Color(0xFF6366F1), Icons.Rounded.Chat),
    ContactAppChannel("Instagram", "Instagram @username.", Color(0xFFEC4899), Icons.Rounded.CameraAlt)
)

@Composable
fun SavedPeopleScreen(
    people: List<SavedPersonEntity>,
    onAddPerson: (SavedPersonEntity) -> Unit,
    onDeletePerson: (Long) -> Unit,
    onBack: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopHeader(
            title = "Saved People",
            subtitle = "Contacts Tasfia finds first",
            onBack = onBack,
            testTagPrefix = "saved_people"
        )

        Button(
            onClick = { showAddDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("add_saved_person_btn")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add a person")
        }

        Spacer(Modifier.height(12.dp))

        if (people.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(ElectricCyan.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, tint = ElectricCyan)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No saved people yet",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Add close friends or family with SMS, WhatsApp, Telegram, Messenger, or Instagram handles so Tasfia finds them instantly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(people, key = { it.id }) { person ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(ElectricCyan.copy(alpha = 0.18f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = person.name.firstOrNull()?.uppercase() ?: "?",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = ElectricCyan
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(person.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                if (person.aliases.isNotBlank()) {
                                    Text("Also: ${person.aliases}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                val summary = listOfNotNull(
                                    person.smsNumber.takeIf { it.isNotBlank() }?.let { "SMS: $it" },
                                    person.whatsappNumber.takeIf { it.isNotBlank() }?.let { "WA: $it" },
                                    person.whatsappBusinessNumber.takeIf { it.isNotBlank() }?.let { "WAB: $it" },
                                    person.telegramHandle.takeIf { it.isNotBlank() }?.let { "TG: $it" },
                                    person.messengerHandle.takeIf { it.isNotBlank() }?.let { "MSG: $it" },
                                    person.instagramHandle.takeIf { it.isNotBlank() }?.let { "IG: $it" }
                                ).joinToString(" • ")
                                if (summary.isNotBlank()) {
                                    Text(summary, style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                                }
                            }
                            IconButton(onClick = { onDeletePerson(person.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete person", tint = StatusCoral)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddSavedPersonDialog(
            onSave = {
                onAddPerson(it)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun AddSavedPersonDialog(
    onSave: (SavedPersonEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var aliases by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableIntStateOf(1) } // Default WhatsApp
    var sms by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf("") }
    var waBiz by remember { mutableStateOf("") }
    var telegram by remember { mutableStateOf("") }
    var messenger by remember { mutableStateOf("") }
    var instagram by remember { mutableStateOf("") }

    val activeValue = when (selectedChannel) {
        0 -> sms
        1 -> whatsapp
        2 -> waBiz
        3 -> telegram
        4 -> messenger
        else -> instagram
    }
    val channel = CONTACT_CHANNELS[selectedChannel]

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add a person",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = ElectricCyan
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (the way you say it)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("person_name_input")
                )
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text("Also called (separated by commas)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Tap an app, then write the number or username for it:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CONTACT_CHANNELS.forEachIndexed { idx, ch ->
                        val active = idx == selectedChannel
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(ch.color.copy(alpha = if (active) 0.30f else 0.14f))
                                .border(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) ch.color else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .clickable { selectedChannel = idx },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ch.icon,
                                contentDescription = ch.label,
                                tint = ch.color,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Text(
                    text = channel.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = channel.color
                )
                OutlinedTextField(
                    value = activeValue,
                    onValueChange = { v ->
                        when (selectedChannel) {
                            0 -> sms = v
                            1 -> whatsapp = v
                            2 -> waBiz = v
                            3 -> telegram = v
                            4 -> messenger = v
                            else -> instagram = v
                        }
                    },
                    label = { Text(channel.hint) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onSave(
                                    SavedPersonEntity(
                                        name = name.trim(),
                                        aliases = aliases.trim(),
                                        smsNumber = sms.trim(),
                                        whatsappNumber = whatsapp.trim(),
                                        whatsappBusinessNumber = waBiz.trim(),
                                        telegramHandle = telegram.trim(),
                                        messengerHandle = messenger.trim(),
                                        instagramHandle = instagram.trim()
                                    )
                                )
                            }
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_person_btn")
                    ) {
                        Text("Save")
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

package com.example.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ConversationMessageEntity
import com.example.data.MemoryEntity
import com.example.data.NoteEntity
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.adaptiveBodyFont

@Composable
fun HistoryScreen(
    messages: List<ConversationMessageEntity>,
    memories: List<MemoryEntity>,
    notes: List<NoteEntity>,
    onClearHistory: () -> Unit,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearMemories: () -> Unit,
    onAddNote: (String, String) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onEditMessage: (String) -> Unit = {},
    onSpeakMessage: (String, String) -> Unit = { _, _ -> }
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                val memoryKb = remember(messages, memories, notes) {
                    val chars = messages.sumOf { it.text.length } +
                        memories.sumOf { it.content.length + it.category.length } +
                        notes.sumOf { it.title.length + it.body.length }
                    chars / 1024.0
                }
                Text("CONVERSATION & MEMORY", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Saved memory: ${"%.1f".format(memoryKb)} KB of 20 MB",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
            if (selectedTab == 0 && messages.isNotEmpty()) {
                IconButton(onClick = onClearHistory, modifier = Modifier.testTag("clear_history_button")) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear history", tint = StatusCoral)
                }
            } else if (selectedTab == 1) {
                Row {
                    IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_memory_button")) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add memory", tint = ElectricCyan)
                    }
                    if (memories.isNotEmpty()) {
                        IconButton(onClick = onClearMemories, modifier = Modifier.testTag("clear_memories_button")) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear all memories", tint = StatusCoral)
                        }
                    }
                }
            } else if (selectedTab == 2) {
                IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_note_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add note", tint = ElectricCyan)
                }
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = ElectricCyan
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("History (${messages.size})") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Memory (${memories.size})") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Notes (${notes.size})") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        when (selectedTab) {
            0 -> {
                if (messages.isEmpty()) {
                    EmptyVaultCard(
                        icon = Icons.Rounded.History,
                        title = "No commands yet",
                        subtitle = "Speak or type a command in the Core tab to build your history."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages.reversed(), key = { it.id }) { msg ->
                            ChatBubble(
                                message = msg,
                                onEditMessage = onEditMessage,
                                onSpeakMessage = onSpeakMessage
                            )
                        }
                    }
                }
            }
            1 -> {
                if (memories.isEmpty()) {
                    EmptyVaultCard(
                        icon = Icons.Rounded.Psychology,
                        title = "Memory vault is empty",
                        subtitle = "Jarvis only saves preferences and contact aliases when you explicitly approve them."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(memories, key = { it.id }) { mem ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        StatusBadge(label = mem.category, color = NeonViolet)
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = mem.content,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = adaptiveBodyFont(mem.content)
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = StatusCoral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                if (notes.isEmpty()) {
                    EmptyVaultCard(
                        icon = Icons.Rounded.NoteAlt,
                        title = "No saved notes",
                        subtitle = "Ask Jarvis to take a note or tap + to write one."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(notes, key = { it.id }) { note ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = note.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ElectricCyan
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = note.body,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = adaptiveBodyFont(note.body)
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    IconButton(onClick = { onDeleteNote(note.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = StatusCoral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var fieldA by remember { mutableStateOf(if (selectedTab == 1) "Preference" else "") }
        var fieldB by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(if (selectedTab == 1) "Add Memory" else "New Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fieldA,
                        onValueChange = { fieldA = it },
                        label = { Text(if (selectedTab == 1) "Category" else "Title") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = fieldB,
                        onValueChange = { fieldB = it },
                        label = { Text(if (selectedTab == 1) "Preference / Alias" else "Note text") },
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (fieldB.isNotBlank()) {
                            if (selectedTab == 1) onAddMemory(fieldA, fieldB) else onAddNote(fieldA, fieldB)
                            showAddDialog = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EmptyVaultCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(38.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

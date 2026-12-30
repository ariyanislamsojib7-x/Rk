package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.ExpenseEntity
import com.example.data.ReminderEntity
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun RemindersScreen(
    reminders: List<ReminderEntity>,
    notificationsAllowed: Boolean = true,
    breakfastEnabled: Boolean = false,
    lunchEnabled: Boolean = false,
    dinnerEnabled: Boolean = false,
    lateNightEnabled: Boolean = false,
    onAllowNotifications: () -> Unit = {},
    onToggleRoutine: (String, Boolean) -> Unit = { _, _ -> },
    onAdd: (title: String, timeText: String) -> Unit,
    onToggleDone: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var timeText by remember { mutableStateOf("") }
    val quickChips = listOf(
        "In 10 min", "In 30 min", "In 1 hour", "In 3 hours", "Tonight 9 PM", "Tomorrow 8 AM"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ScreenTopHeader(
                title = "Reminders",
                subtitle = "${reminders.count { !it.isDone }} pending tasks",
                onBack = onBack,
                testTagPrefix = "reminders"
            )
        }

        if (!notificationsAllowed) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = com.example.ui.theme.StatusAmber.copy(alpha = 0.7f)) {
                    Text(
                        "Notifications are turned off. Allow notifications so Tasfia can alert you on time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = com.example.ui.theme.StatusAmber
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onAllowNotifications, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Allow notifications")
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reminder_title_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("When (e.g., 8:30 PM)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("reminder_time_input")
                    )
                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                onAdd(title, timeText)
                                title = ""
                                timeText = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 52.dp).testTag("reminder_add_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add reminder")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Quick Add", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickChips.take(3).forEach { chip ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            onClick = { timeText = chip },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Text(chip, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickChips.drop(3).forEach { chip ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            onClick = { timeText = chip },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Text(chip, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Daily Routine (দৈনিক রুটিন)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                listOf(
                    Triple("breakfast", "Morning Breakfast • 8:00 AM", breakfastEnabled),
                    Triple("lunch", "Lunch • 2:00 PM", lunchEnabled),
                    Triple("dinner", "Dinner • 8:00 PM", dinnerEnabled),
                    Triple("late_night", "Late Night • 12:00 AM", lateNightEnabled)
                ).forEach { (slot, label, checked) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        androidx.compose.material3.Switch(
                            checked = checked,
                            onCheckedChange = { onToggleRoutine(slot, it) }
                        )
                    }
                }
            }
        }

        if (reminders.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "No reminders yet. Add one above or turn on a Daily Routine.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(reminders, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.isDone,
                            onCheckedChange = { onToggleDone(item.id, it) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { onDelete(item.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder", tint = StatusCoral)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessExpensesScreen(
    expenses: List<ExpenseEntity>,
    onAdd: (title: String, amount: Double, category: String, personName: String) -> Unit,
    onDelete: (Long) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit
) {
    var itemTitle by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var personName by remember { mutableStateOf("") }
    val total = remember(expenses) { expenses.sumOf { it.amount } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        ScreenTopHeader(
            title = "Mess Expenses",
            subtitle = "Track daily bazar & shared costs",
            onBack = onBack,
            testTagPrefix = "expenses"
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(28.dp))
                    Column {
                        Text("Total Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "৳ ${"%.0f".format(total)}",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = StatusEmerald
                        )
                    }
                }
                if (expenses.isNotEmpty()) {
                    TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Clear All", color = StatusCoral)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = itemTitle,
                    onValueChange = { itemTitle = it },
                    label = { Text("Item (e.g., Rice, Chicken)") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f).testTag("expense_title_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("৳ Amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("expense_amount_input")
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it },
                    label = { Text("Person (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("expense_person_input")
                )
                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        if (itemTitle.isNotBlank() && amt > 0.0) {
                            onAdd(itemTitle, amt, "Mess", personName)
                            itemTitle = ""
                            amountText = ""
                            personName = ""
                        }
                    },
                    modifier = Modifier.heightIn(min = 52.dp).testTag("expense_add_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (expenses.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No expenses logged yet. Add your first bazar entry above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(expenses, key = { it.id }) { exp ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exp.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                                if (exp.personName.isNotBlank()) {
                                    Text(exp.personName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(
                                text = "৳ ${"%.0f".format(exp.amount)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { onDelete(exp.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete expense", tint = StatusCoral)
                            }
                        }
                    }
                }
            }
        }
    }
}

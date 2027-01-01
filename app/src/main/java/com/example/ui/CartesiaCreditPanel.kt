package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.CartesiaApiKeyPreset
import com.example.data.CartesiaCreditEvent
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.voice.CartesiaAiClient
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CartesiaMultiKeyCreditSection(
    savedKeys: List<CartesiaApiKeyPreset>,
    activeKeyId: String,
    creditLogs: List<CartesiaCreditEvent>,
    onAddOrUpdateKey: (preset: CartesiaApiKeyPreset, setActive: Boolean, delta: Long, logNote: String?) -> Unit,
    onSelectKey: (keyId: String) -> Unit,
    onRemoveKey: (keyId: String) -> Unit,
    onAdjustCredits: (keyId: String, amount: Long, isAddAmount: Boolean, newAdminKey: String?) -> Unit,
    onApplyLiveBalance: (keyId: String, remainingCredits: Long, agentCents: Long, errorText: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }

    var showAddForm by remember(savedKeys.isEmpty()) { mutableStateOf(savedKeys.isEmpty()) }
    var showLog by remember { mutableStateOf(false) }
    var keyLabelDraft by remember { mutableStateOf("") }
    var apiKeyDraft by remember { mutableStateOf("") }
    var adminKeyDraft by remember { mutableStateOf("") }
    var startCreditsDraft by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var showAdminKey by remember { mutableStateOf(false) }
    var busyAdding by remember { mutableStateOf(false) }
    var syncingKeyId by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    // Edit credits dialog state
    var editingKey by remember { mutableStateOf<CartesiaApiKeyPreset?>(null) }
    var editIsAddMode by remember { mutableStateOf(true) }
    var editAmountDraft by remember { mutableStateOf("") }
    var editAdminKeyDraft by remember { mutableStateOf("") }

    val totalKnownRemaining = remember(savedKeys) {
        val known = savedKeys.filter { it.remainingCredits >= 0L }
        if (known.isEmpty()) -1L else known.sumOf { it.remainingCredits }
    }
    val totalUsed = remember(savedKeys) { savedKeys.sumOf { it.usedCredits } }
    val activeKey = remember(savedKeys, activeKeyId) {
        savedKeys.firstOrNull { it.id == activeKeyId } ?: savedKeys.firstOrNull()
    }
    val lastDeducted = activeKey?.lastDeducted ?: savedKeys.firstOrNull { it.lastDeducted > 0L }?.lastDeducted ?: 0L

    // Adjust credits / update Admin key dialog
    editingKey?.let { target ->
        AlertDialog(
            onDismissRequest = { editingKey = null },
            title = { Text("Update Credits • ${target.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (target.remainingCredits >= 0L) {
                            "বর্তমান ব্যালেন্স: ${numFmt.format(target.remainingCredits)} credits"
                        } else {
                            "এখনও ব্যালেন্স সেট করা হয়নি। যোগ বা সেট করুন:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = editIsAddMode,
                            onClick = { editIsAddMode = true },
                            label = { Text("+ Add Credits") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = !editIsAddMode,
                            onClick = { editIsAddMode = false },
                            label = { Text("= Set Balance") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
                    OutlinedTextField(
                        value = editAmountDraft,
                        onValueChange = { editAmountDraft = it.filter { c -> c.isDigit() } },
                        label = { Text(if (editIsAddMode) "Credits to add (e.g. 10000)" else "Current exact credits") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cartesia_credit_amount_input")
                    )
                    OutlinedTextField(
                        value = editAdminKeyDraft,
                        onValueChange = { editAdminKeyDraft = it },
                        label = { Text("Admin API Key (optional, sk_car_admin_…)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Cartesia-র লাইভ ব্যালেন্স (GET /balance) দেখতে Admin Key লাগে। সাধারণ কী-তে প্রতি অক্ষরে ~1 ক্রেডিট হিসাব হয়।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = editAmountDraft.toLongOrNull()
                        val updatedAdmin = editAdminKeyDraft.trim()
                        if (amt != null && amt >= 0L) {
                            onAdjustCredits(target.id, amt, editIsAddMode, updatedAdmin)
                            infoMsg = if (editIsAddMode) {
                                "${target.label}: +${numFmt.format(amt)} credits যোগ হয়েছে।"
                            } else {
                                "${target.label}: ব্যালেন্স আপডেট করে ${numFmt.format(amt)} করা হয়েছে।"
                            }
                            errMsg = null
                        } else if (updatedAdmin != target.adminKey) {
                            onAddOrUpdateKey(target.copy(adminKey = updatedAdmin), false, 0L, null)
                            infoMsg = "${target.label}: Admin Key আপডেট হয়েছে।"
                            errMsg = null
                        }
                        editingKey = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingKey = null }) { Text("Cancel") }
            }
        )
    }

    // Credit Overview Card
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        "API Keys & Credits (${savedKeys.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (activeKey != null) {
                    Surface(shape = RoundedCornerShape(999.dp), color = StatusEmerald.copy(alpha = 0.14f)) {
                        Text(
                            activeKey.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = StatusEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CreditMetricTile(
                    label = "Remaining",
                    value = if (totalKnownRemaining >= 0L) numFmt.format(totalKnownRemaining) else "—",
                    valueColor = StatusEmerald,
                    modifier = Modifier.weight(1f)
                )
                CreditMetricTile(
                    label = "Total Used",
                    value = numFmt.format(totalUsed),
                    valueColor = StatusAmber,
                    modifier = Modifier.weight(1f)
                )
                CreditMetricTile(
                    label = "Last Gen",
                    value = if (lastDeducted > 0L) "-${numFmt.format(lastDeducted)}" else "0",
                    valueColor = if (lastDeducted > 0L) StatusCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            // Toggle Add Key button
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showAddForm = !showAddForm; errMsg = null },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cartesia_toggle_add_key_btn")
                ) {
                    Icon(
                        if (showAddForm) Icons.Rounded.ExpandLess else Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (showAddForm) "Hide Key Form" else "Add API Key")
                }
                if (savedKeys.isNotEmpty()) {
                    OutlinedButton(
                        enabled = syncingKeyId == null,
                        onClick = {
                            scope.launch {
                                var syncedCount = 0
                                var needsAdminCount = 0
                                var lastSyncErr: String? = null
                                savedKeys.forEach { preset ->
                                    syncingKeyId = preset.id
                                    val checkKey = preset.adminKey.ifBlank { preset.apiKey }
                                    val res = CartesiaAiClient.fetchBalance(checkKey)
                                    if (res.ok) {
                                        onApplyLiveBalance(preset.id, res.remainingCredits, res.remainingAgentCents, "")
                                        syncedCount++
                                    } else {
                                        if (res.requiresAdminKey) needsAdminCount++
                                        lastSyncErr = res.errorMessage
                                        onApplyLiveBalance(preset.id, -1L, -1L, res.errorMessage.orEmpty())
                                    }
                                }
                                syncingKeyId = null
                                if (syncedCount > 0) {
                                    infoMsg = "$syncedCount টি কী-এর লাইভ ব্যালেন্স আপডেট হয়েছে।"
                                    errMsg = if (needsAdminCount > 0) "$needsAdminCount টি কী-তে Admin Key নেই, তাই লোকাল হিসাব চালু আছে।" else null
                                } else if (needsAdminCount > 0) {
                                    errMsg = "লাইভ ক্রেডিট দেখতে Admin Key (sk_car_admin_…) দিন; সাধারণ কী-তে + Add Credits দিয়ে ব্যালেন্স সেট করলে প্রতি জেনারেশনে কত কমছে দেখাবে।"
                                    infoMsg = null
                                } else {
                                    errMsg = lastSyncErr ?: "Balance sync failed."
                                    infoMsg = null
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("cartesia_sync_all_btn")
                    ) {
                        if (syncingKeyId != null) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Sync all balances", modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Sync")
                    }
                }
            }

            AnimatedVisibility(visible = showAddForm) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Spacer(Modifier.height(2.dp))
                    OutlinedTextField(
                        value = keyLabelDraft,
                        onValueChange = { keyLabelDraft = it },
                        label = { Text("API Key Label (e.g. Account 1 / Free)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cartesia_key_label_input")
                    )
                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it; errMsg = null },
                        label = { Text("Cartesia API Key (sk_car_…)") },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle API key visibility"
                                )
                            }
                        },
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cartesia_api_key_input")
                    )
                    OutlinedTextField(
                        value = adminKeyDraft,
                        onValueChange = { adminKeyDraft = it; errMsg = null },
                        label = { Text("Optional: Admin API Key (live /balance)") },
                        leadingIcon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { showAdminKey = !showAdminKey }) {
                                Icon(
                                    if (showAdminKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle Admin key visibility"
                                )
                            }
                        },
                        visualTransformation = if (showAdminKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cartesia_admin_key_input")
                    )
                    OutlinedTextField(
                        value = startCreditsDraft,
                        onValueChange = { startCreditsDraft = it.filter { c -> c.isDigit() } },
                        label = { Text("Optional: Starting / Added Credits (e.g. 10000)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cartesia_start_credits_input")
                    )
                    Button(
                        enabled = !busyAdding && apiKeyDraft.isNotBlank(),
                        onClick = {
                            scope.launch {
                                busyAdding = true
                                errMsg = null
                                infoMsg = null
                                val cleanKey = apiKeyDraft.trim()
                                val cleanAdmin = adminKeyDraft.trim()
                                val label = keyLabelDraft.trim().ifBlank { "Key ${savedKeys.size + 1}" }
                                val manualStart = startCreditsDraft.toLongOrNull() ?: -1L
                                var liveCredits = -1L
                                var agentCents = -1L
                                var isLive = false
                                var syncNote: String? = null

                                val balanceKey = cleanAdmin.ifBlank { if (cleanKey.startsWith("sk_car_admin_")) cleanKey else "" }
                                if (balanceKey.isNotBlank()) {
                                    val bal = CartesiaAiClient.fetchBalance(balanceKey)
                                    if (bal.ok) {
                                        liveCredits = bal.remainingCredits
                                        agentCents = bal.remainingAgentCents
                                        isLive = true
                                        syncNote = "Live synced"
                                    } else {
                                        syncNote = bal.errorMessage
                                    }
                                }

                                val finalInitial = when {
                                    isLive -> liveCredits
                                    manualStart >= 0L -> manualStart
                                    else -> -1L
                                }
                                val preset = CartesiaApiKeyPreset(
                                    id = "ck_${System.currentTimeMillis().toString(36)}",
                                    label = label,
                                    apiKey = cleanKey,
                                    adminKey = cleanAdmin,
                                    initialCredits = finalInitial,
                                    remainingCredits = finalInitial,
                                    remainingAgentCents = agentCents,
                                    isLiveSynced = isLive,
                                    lastSyncedAt = System.currentTimeMillis()
                                )
                                onAddOrUpdateKey(
                                    preset,
                                    true,
                                    if (finalInitial >= 0L) finalInitial else 0L,
                                    if (isLive) "Added key (live balance)" else if (finalInitial >= 0L) "Added key (+${numFmt.format(finalInitial)})" else "Added key"
                                )
                                infoMsg = when {
                                    isLive -> "$label যোগ হয়েছে • লাইভ ক্রেডিট: ${numFmt.format(liveCredits)}"
                                    finalInitial >= 0L -> "$label যোগ হয়েছে • ক্রেডিট: ${numFmt.format(finalInitial)}"
                                    else -> "$label যোগ হয়েছে • জেনারেট করলে ~1 credit/char হিসাব হবে।"
                                }
                                if (!isLive && !syncNote.isNullOrBlank()) {
                                    errMsg = syncNote
                                }
                                keyLabelDraft = ""
                                apiKeyDraft = ""
                                adminKeyDraft = ""
                                startCreditsDraft = ""
                                showAddForm = false
                                busyAdding = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cartesia_add_key_save_btn")
                    ) {
                        if (busyAdding) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save API Key & Track Credits")
                        }
                    }
                }
            }

            infoMsg?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = StatusEmerald)
            }
            errMsg?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCoral)
            }

            // Saved API Keys List
            if (savedKeys.isNotEmpty()) {
                savedKeys.forEach { preset ->
                    val isActive = activeKey?.id == preset.id
                    val isSyncingThis = syncingKeyId == preset.id
                    val masked = if (preset.apiKey.length > 14) {
                        "${preset.apiKey.take(9)}…${preset.apiKey.takeLast(4)}"
                    } else {
                        preset.apiKey.take(4) + "…"
                    }
                    Surface(
                        onClick = {
                            onSelectKey(preset.id)
                            infoMsg = "Active API key: ${preset.label}"
                            errMsg = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("cartesia_key_card_${preset.id}")
                    ) {
                        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isActive) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Active key", tint = StatusEmerald, modifier = Modifier.size(15.dp))
                                        }
                                        Text(
                                            preset.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (preset.isLiveSynced) StatusEmerald.copy(alpha = 0.16f) else StatusAmber.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                if (preset.isLiveSynced) "Live" else "Tracked",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (preset.isLiveSynced) StatusEmerald else StatusAmber,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        masked + (if (preset.adminKey.isNotBlank() || preset.apiKey.startsWith("sk_car_admin_")) " • Admin ✓" else ""),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    enabled = !isSyncingThis,
                                    onClick = {
                                        scope.launch {
                                            syncingKeyId = preset.id
                                            val res = CartesiaAiClient.fetchBalance(preset.adminKey.ifBlank { preset.apiKey })
                                            if (res.ok) {
                                                onApplyLiveBalance(preset.id, res.remainingCredits, res.remainingAgentCents, "")
                                                infoMsg = "${preset.label}: লাইভ ব্যালেন্স ${numFmt.format(res.remainingCredits)} credits।"
                                                errMsg = null
                                            } else {
                                                onApplyLiveBalance(preset.id, -1L, -1L, res.errorMessage.orEmpty())
                                                errMsg = res.errorMessage ?: "Sync failed."
                                            }
                                            syncingKeyId = null
                                        }
                                    }
                                ) {
                                    if (isSyncingThis) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Sync, contentDescription = "Sync key balance", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editingKey = preset
                                        editIsAddMode = true
                                        editAmountDraft = ""
                                        editAdminKeyDraft = preset.adminKey
                                    }
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Add or edit credits", tint = StatusEmerald)
                                }
                                IconButton(
                                    onClick = { onRemoveKey(preset.id) }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete API key", tint = StatusCoral)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val remText = if (preset.remainingCredits >= 0L) "${numFmt.format(preset.remainingCredits)} left" else "Tap Edit to set"
                                Text(
                                    "$remText • Used: ${numFmt.format(preset.usedCredits)}" +
                                        (if (preset.lastDeducted > 0L) " • Last: -${numFmt.format(preset.lastDeducted)}" else ""),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (preset.lastSyncedAt > 0L) {
                                    Text(
                                        timeFmt.format(Date(preset.lastSyncedAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (preset.remainingAgentCents >= 0L) {
                                Text(
                                    "Agent balance: $${"%.2f".format(preset.remainingAgentCents / 100.0)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusEmerald
                                )
                            }
                        }
                    }
                }
            }

            // Credit Activity History
            if (creditLogs.isNotEmpty()) {
                Surface(
                    onClick = { showLog = !showLog },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().testTag("cartesia_credit_log_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Credit Updates Log (${creditLogs.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Icon(
                            if (showLog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle credit log",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                AnimatedVisibility(visible = showLog) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        creditLogs.take(10).forEach { ev ->
                            val deltaText = when {
                                ev.delta > 0L -> "+${numFmt.format(ev.delta)}"
                                ev.delta < 0L -> numFmt.format(ev.delta)
                                else -> "0"
                            }
                            val deltaColor = when {
                                ev.delta > 0L -> StatusEmerald
                                ev.delta < 0L -> StatusCoral
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${ev.keyLabel} • ${ev.note}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1
                                    )
                                    Text(
                                        timeFmt.format(Date(ev.timestampMs)) +
                                            (if (ev.balanceAfter >= 0L) " • Left: ${numFmt.format(ev.balanceAfter)}" else ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "$deltaText cr",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = deltaColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditMetricTile(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                ),
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

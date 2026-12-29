package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.security.DevicePostureItem
import com.example.security.HeaderCheckResult
import com.example.security.NetworkSnapshot
import com.example.security.PortCheckEntry
import com.example.security.SecurityToolsEngine
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SecuritySuiteScreen(
    accessibilityConnected: Boolean,
    notificationAccessConnected: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Password", "Network & IP", "Web Headers", "Port Check", "Device Scan", "Learn")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "Ethical Security Lab",
            subtitle = "Defensive checks, authorized diagnostics & education",
            onBack = onBack,
            testTagPrefix = "security_suite"
        )

        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = StatusAmber.copy(alpha = 0.5f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(20.dp))
                Text(
                    "Defensive & authorized use only. Never scan or test systems without explicit permission.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("security_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> PasswordGeneratorCard(context)
            1 -> NetworkInspectorCard(context, scope)
            2 -> WebHeaderCheckerCard(scope)
            3 -> AuthorizedPortCheckCard(scope)
            4 -> DevicePostureCard(context, accessibilityConnected, notificationAccessConnected)
            5 -> EthicalGuidesCard()
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PasswordGeneratorCard(context: Context) {
    var length by remember { mutableFloatStateOf(20f) }
    var useUpper by remember { mutableStateOf(true) }
    var useLower by remember { mutableStateOf(true) }
    var useDigits by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var entropy by remember { mutableStateOf(0.0) }

    fun regenerate() {
        val (pw, bits) = SecurityToolsEngine.generatePassword(length.roundToInt(), useUpper, useLower, useDigits, useSymbols)
        password = pw
        entropy = bits
    }

    LaunchedEffect(Unit) { regenerate() }

    val strengthLabel = when {
        entropy >= 90 -> "Fortress"
        entropy >= 70 -> "Very Strong"
        entropy >= 50 -> "Good"
        else -> "Weak"
    }
    val strengthColor = when {
        entropy >= 70 -> StatusEmerald
        entropy >= 50 -> StatusAmber
        else -> StatusCoral
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Password, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Cryptographic Password Generator", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = password,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("Password", password))
                        Toast.makeText(context, "Password copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("copy_password_btn")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy password", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Strength: $strengthLabel", color = strengthColor, style = MaterialTheme.typography.labelMedium)
            Text("${entropy.roundToInt()} bits entropy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (entropy / 120.0).toFloat().coerceIn(0.05f, 1f) },
            color = strengthColor,
            modifier = Modifier.fillMaxWidth().height(6.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text("Length: ${length.roundToInt()} characters", style = MaterialTheme.typography.bodySmall)
        Slider(value = length, onValueChange = { length = it; regenerate() }, valueRange = 8f..48f)
        SecToggleRow("Uppercase (A–Z)", useUpper) { useUpper = it; regenerate() }
        SecToggleRow("Lowercase (a–z)", useLower) { useLower = it; regenerate() }
        SecToggleRow("Digits (0–9)", useDigits) { useDigits = it; regenerate() }
        SecToggleRow("Symbols (!@#\$…)", useSymbols) { useSymbols = it; regenerate() }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { regenerate() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("gen_password_btn")) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Generate New Password")
        }
    }
}

@Composable
private fun NetworkInspectorCard(context: Context, scope: kotlinx.coroutines.CoroutineScope) {
    var snapshot by remember { mutableStateOf<NetworkSnapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    var dnsHost by remember { mutableStateOf("google.com") }
    var dnsResult by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            snapshot = SecurityToolsEngine.inspectNetwork(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Wi-Fi & Public IP Analysis", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            IconButton(onClick = { refresh() }, modifier = Modifier.testTag("refresh_network_sec_btn")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh network info")
            }
        }
        Spacer(Modifier.height(8.dp))
        if (loading && snapshot == null) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        } else snapshot?.let { net ->
            InfoLine("Transport", net.transport)
            InfoLine("Public IP", net.publicIp)
            InfoLine("Local IP(s)", net.localAddresses.joinToString().ifBlank { "None" })
            InfoLine("DNS Servers", net.dnsServers.joinToString().ifBlank { "Auto" })
            net.linkSpeedMbps?.let { InfoLine("Wi-Fi Link Speed", "$it Mbps") }
            InfoLine("Metered / VPN", "${if (net.isMetered) "Metered" else "Unmetered"} • ${if (net.isVpnActive) "VPN Active" else "No VPN"}")
            Spacer(Modifier.height(8.dp))
            net.securityNotes.forEach { note ->
                Text("• $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("DNS Lookup", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = dnsHost,
            onValueChange = { dnsHost = it },
            label = { Text("Domain (e.g., example.com)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                scope.launch {
                    dnsResult = "Resolving…"
                    SecurityToolsEngine.resolveDns(dnsHost)
                        .onSuccess { ips -> dnsResult = ips.joinToString("\n").ifBlank { "No records found." } }
                        .onFailure { dnsResult = "Error: ${it.localizedMessage}" }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Resolve DNS Records") }
        dnsResult?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = StatusEmerald)
        }
    }
}

@Composable
private fun WebHeaderCheckerCard(scope: kotlinx.coroutines.CoroutineScope) {
    var urlInput by remember { mutableStateOf("https://example.com") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<HeaderCheckResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Passive HTTP Security Headers", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(4.dp))
        Text("Inspects public TLS & response headers only (safe, non-intrusive).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = { Text("Website URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sec_header_url_input")
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    error = null
                    result = null
                    SecurityToolsEngine.checkPassiveSecurityHeaders(urlInput)
                        .onSuccess { result = it }
                        .onFailure { error = it.localizedMessage ?: "Request failed." }
                    busy = false
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sec_header_check_btn")
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            else Text("Inspect Security Headers")
        }
        error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = StatusCoral, style = MaterialTheme.typography.bodySmall) }
        result?.let { r ->
            Spacer(Modifier.height(10.dp))
            val gradeColor = when (r.grade) {
                "A", "B" -> StatusEmerald
                "C", "D" -> StatusAmber
                else -> StatusCoral
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("HTTP ${r.statusCode} • ${r.responseTimeMs} ms", style = MaterialTheme.typography.labelLarge)
                StatusBadge(label = "GRADE ${r.grade}", color = gradeColor)
            }
            Spacer(Modifier.height(8.dp))
            r.checks.forEach { (name, ok) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (ok) StatusEmerald else StatusAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(if (ok) "OK" else "Missing", style = MaterialTheme.typography.labelSmall, color = if (ok) StatusEmerald else StatusAmber)
                }
            }
        }
    }
}

@Composable
private fun AuthorizedPortCheckCard(scope: kotlinx.coroutines.CoroutineScope) {
    var host by remember { mutableStateOf("127.0.0.1") }
    var authorized by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<PortCheckEntry>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Authorized Port Connectivity", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(4.dp))
        Text("Tests 7 common service ports on a host you own or are authorized to diagnose.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("Authorized host or IP") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            Checkbox(checked = authorized, onCheckedChange = { authorized = it }, modifier = Modifier.testTag("port_auth_checkbox"))
            Text("I own or have permission to check this host.", style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    error = null
                    SecurityToolsEngine.checkAuthorizedPorts(host)
                        .onSuccess { entries = it }
                        .onFailure { error = it.localizedMessage ?: "Check failed." }
                    busy = false
                }
            },
            enabled = authorized && !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            else Text("Run Connectivity Check")
        }
        error?.let { Spacer(Modifier.height(6.dp)); Text(it, color = StatusCoral, style = MaterialTheme.typography.bodySmall) }
        if (entries.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            entries.forEach { e ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("TCP ${e.port} (${e.service})", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    Text(
                        if (e.isOpen) "OPEN • ${e.latencyMs}ms" else "CLOSED / FILTERED",
                        color = if (e.isOpen) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun DevicePostureCard(context: Context, a11y: Boolean, notif: Boolean) {
    val items = remember(a11y, notif) {
        SecurityToolsEngine.scanDevicePosture(context, a11y, notif)
    }
    val passedCount = items.count { it.passed }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = StatusEmerald)
            Text("Device Protection Scan ($passedCount/${items.size} OK)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(8.dp))
        items.forEach { item: DevicePostureItem ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        StatusBadge(label = item.status, color = if (item.passed) StatusEmerald else StatusAmber)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(item.advice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EthicalGuidesCard() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SecurityToolsEngine.ETHICAL_SECURITY_GUIDES.forEach { (title, body) ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SecToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace))
    }
}

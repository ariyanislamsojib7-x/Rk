package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.ClipboardEntity
import com.example.data.LoanEntity
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.utils.DeviceUtilitiesEngine
import com.example.utils.SpeedTestResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UtilitiesHubScreen(
    initialTab: Int = 0,
    loans: List<LoanEntity>,
    clipboardItems: List<ClipboardEntity>,
    onAddLoan: (person: String, amount: Double, isLent: Boolean, dueDate: String, note: String) -> Unit,
    onToggleLoanSettled: (Long, Boolean) -> Unit,
    onDeleteLoan: (Long) -> Unit,
    onSaveClipboardText: (String) -> Unit,
    onTogglePinClipboard: (Long, Boolean) -> Unit,
    onDeleteClipboard: (Long) -> Unit,
    onClearUnpinnedClipboard: () -> Unit,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("Speed Test", "Voice Recorder", "Clipboard", "Loan Tracker", "Device & Storage")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTopHeader(
            title = "Power Utilities",
            subtitle = "Speed test, voice recorder, clipboard, loans & specs",
            onBack = onBack,
            testTagPrefix = "utilities"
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
                    modifier = Modifier.heightIn(min = 48.dp).testTag("util_tab_$idx")
                )
            }
        }

        when (tab) {
            0 -> SpeedTestTab()
            1 -> VoiceRecorderTab()
            2 -> ClipboardManagerTab(
                items = clipboardItems,
                onSaveText = onSaveClipboardText,
                onTogglePin = onTogglePinClipboard,
                onDelete = onDeleteClipboard,
                onClearUnpinned = onClearUnpinnedClipboard
            )
            3 -> LoanTrackerTab(
                loans = loans,
                onAdd = onAddLoan,
                onToggleSettled = onToggleLoanSettled,
                onDelete = onDeleteLoan
            )
            4 -> DeviceSpecsTab()
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SpeedTestTab() {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Tap Start to measure real ping & download speed") }
    var liveMbps by remember { mutableDoubleStateOf(0.0) }
    var result by remember { mutableStateOf<SpeedTestResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Internet Speed Test", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(14.dp))
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "%.1f".format(result?.downloadMbps ?: liveMbps),
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = 48.sp),
                color = MaterialTheme.colorScheme.primary
            )
            Text("Mbps Download", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (running) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        result?.let { r ->
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Ping", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${r.pingMs} ms", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = StatusEmerald)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Sample", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("%.1f MB".format(r.bytesDownloaded / (1024.0 * 1024.0)), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Duration", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("%.1f s".format(r.durationSec), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = StatusCoral, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                scope.launch {
                    running = true
                    error = null
                    result = null
                    liveMbps = 0.0
                    DeviceUtilitiesEngine.runSpeedTest { msg, mbps ->
                        status = msg
                        if (mbps > 0.0) liveMbps = mbps
                    }.onSuccess {
                        result = it
                        status = "Completed"
                    }.onFailure {
                        error = "Test failed: ${it.localizedMessage ?: "Check internet"}"
                        status = "Error"
                    }
                    running = false
                }
            },
            enabled = !running,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("speed_test_start_btn")
        ) {
            if (running) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            else Text("Start Speed Test")
        }
    }
}

@Composable
private fun VoiceRecorderTab() {
    val context = LocalContext.current
    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var isRecording by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var activeFile by remember { mutableStateOf<File?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingPath by remember { mutableStateOf<String?>(null) }
    var recordings by remember {
        mutableStateOf(
            DeviceUtilitiesEngine.recordingsDir(context).listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        )
    }

    fun refreshList() {
        recordings = DeviceUtilitiesEngine.recordingsDir(context).listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasMic = it
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            elapsedSec = 0L
            while (isRecording) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            runCatching { player?.release() }
        }
    }

    fun startRec() {
        runCatching {
            val out = File(
                DeviceUtilitiesEngine.recordingsDir(context),
                "TASFIA_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.m4a"
            )
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(96_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(out.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            activeFile = out
            isRecording = true
        }.onFailure {
            Toast.makeText(context, "Could not start recording: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopRec() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
        activeFile = null
        refreshList()
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = if (isRecording) StatusCoral else MaterialTheme.colorScheme.primary)
            Text("Voice Recorder", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60),
            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
            color = if (isRecording) StatusCoral else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        if (!hasMic) {
            Button(onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Grant Microphone Permission")
            }
        } else {
            Button(
                onClick = { if (isRecording) stopRec() else startRec() },
                colors = if (isRecording) ButtonDefaults.buttonColors(containerColor = StatusCoral, contentColor = Color.White) else ButtonDefaults.buttonColors(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("voice_recorder_toggle_btn")
            ) {
                Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isRecording) "Stop & Save Recording" else "Start Recording")
            }
        }
    }

    if (recordings.isNotEmpty()) {
        Text("Saved Recordings (${recordings.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        recordings.forEach { file ->
            val isPlayingThis = playingPath == file.absolutePath
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                        Text("${file.length() / 1024} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        if (isPlayingThis) {
                            runCatching { player?.stop(); player?.release() }
                            player = null
                            playingPath = null
                        } else {
                            runCatching {
                                player?.release()
                                player = MediaPlayer().apply {
                                    setDataSource(file.absolutePath)
                                    setOnCompletionListener { playingPath = null }
                                    prepare()
                                    start()
                                }
                                playingPath = file.absolutePath
                            }.onFailure { Toast.makeText(context, "Playback failed", Toast.LENGTH_SHORT).show() }
                        }
                    }) {
                        Icon(if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = "Play or stop recording", tint = StatusEmerald)
                    }
                    IconButton(onClick = {
                        runCatching {
                            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                            val copy = File(exportDir, file.name)
                            file.copyTo(copy, overwrite = true)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "audio/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Audio").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share recording")
                    }
                    IconButton(onClick = {
                        if (isPlayingThis) {
                            runCatching { player?.release() }
                            player = null
                            playingPath = null
                        }
                        file.delete()
                        refreshList()
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete recording", tint = StatusCoral)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipboardManagerTab(
    items: List<ClipboardEntity>,
    onSaveText: (String) -> Unit,
    onTogglePin: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onClearUnpinned: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Clipboard Manager", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text("Save a snippet or paste from clipboard") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (text.isNotBlank()) {
                        onSaveText(text)
                        Toast.makeText(context, "Saved from clipboard", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Capture Clipboard") }
            Button(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSaveText(draft.trim())
                        draft = ""
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Save Snippet") }
        }
    }

    if (items.isNotEmpty()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Saved History (${items.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = onClearUnpinned, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Clear Unpinned", color = StatusCoral)
            }
        }
        items.forEach { item ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (item.isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.text, style = MaterialTheme.typography.bodySmall, maxLines = 3, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onTogglePin(item.id, !item.isPinned) }) {
                        Icon(Icons.Rounded.PushPin, contentDescription = "Pin snippet", tint = if (item.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("Snippet", item.text))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy snippet")
                    }
                    IconButton(onClick = { onDelete(item.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete snippet", tint = StatusCoral)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanTrackerTab(
    loans: List<LoanEntity>,
    onAdd: (person: String, amount: Double, isLent: Boolean, dueDate: String, note: String) -> Unit,
    onToggleSettled: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit
) {
    var person by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var isLent by remember { mutableStateOf(true) }

    val activeLoans = loans.filter { !it.isSettled }
    val totalToReceive = activeLoans.filter { it.isLent }.sumOf { it.amount }
    val totalToPay = activeLoans.filter { !it.isLent }.sumOf { it.amount }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Loan Tracker", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StatusEmerald.copy(alpha = 0.14f),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("You Gave (Lent)", style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                    Text("৳ %.0f".format(totalToReceive), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = StatusEmerald)
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StatusAmber.copy(alpha = 0.14f),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("You Took (Borrowed)", style = MaterialTheme.typography.labelSmall, color = StatusAmber)
                    Text("৳ %.0f".format(totalToPay), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = StatusAmber)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = isLent, onClick = { isLent = true }, label = { Text("I Lent") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp))
            FilterChip(selected = !isLent, onClick = { isLent = false }, label = { Text("I Borrowed") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp))
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(value = person, onValueChange = { person = it }, label = { Text("Person name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (৳)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = dueDate,
                onValueChange = { dueDate = it },
                label = { Text("Due date") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (person.isNotBlank() && amt > 0.0) {
                    onAdd(person.trim(), amt, isLent, dueDate.trim(), note.trim())
                    person = ""; amountText = ""; dueDate = ""; note = ""
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("loan_add_btn")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Loan Entry")
        }
    }

    loans.forEach { loan ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = loan.isSettled, onCheckedChange = { onToggleSettled(loan.id, it) })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${loan.personName} • ৳${"%.0f".format(loan.amount)}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (loan.isSettled) TextDecoration.LineThrough else null
                        ),
                        color = if (loan.isLent) StatusEmerald else StatusAmber
                    )
                    Text(
                        buildString {
                            append(if (loan.isLent) "They owe you" else "You owe them")
                            if (loan.dueDateText.isNotBlank()) append(" • Due ${loan.dueDateText}")
                            if (loan.note.isNotBlank()) append(" • ${loan.note}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onDelete(loan.id) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete loan entry", tint = StatusCoral)
                }
            }
        }
    }
}

@Composable
private fun DeviceSpecsTab() {
    val context = LocalContext.current
    val specs = remember { DeviceUtilitiesEngine.collectDetailedSpecs(context) }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Storage & RAM Analyzer", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(10.dp))
        Text("Internal Storage: ${"%.1f".format(specs.storageUsedGb)} / ${"%.1f".format(specs.storageTotalGb)} GB", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (specs.storageUsedGb / specs.storageTotalGb.coerceAtLeast(1f)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text("RAM Used: ${"%.1f".format(specs.ramUsedGb)} / ${"%.1f".format(specs.ramTotalGb)} GB", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (specs.ramUsedGb / specs.ramTotalGb.coerceAtLeast(1f)).coerceIn(0f, 1f) },
            color = StatusEmerald,
            modifier = Modifier.fillMaxWidth().height(8.dp)
        )
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = StatusEmerald)
            Text("Battery Diagnostics", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(6.dp))
        SpecRow("Charge Level", "${specs.batteryPercent}% (${specs.chargeSource})")
        SpecRow("Health / Tech", "${specs.batteryHealth} • ${specs.batteryTech}")
        SpecRow("Temperature", "${specs.batteryTempC}°C")
        SpecRow("Voltage", "${specs.batteryVoltageMv} mV")
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Hardware & OS Information", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(6.dp))
        SpecRow("Device", "${specs.manufacturer} ${specs.model}")
        SpecRow("Brand", specs.brand)
        SpecRow("Android OS", "${specs.androidRelease} (API ${specs.sdkInt})")
        SpecRow("Security Patch", specs.securityPatch)
        SpecRow("CPU Cores", "${specs.cpuCores} cores")
        SpecRow("ABIs", specs.abis)
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace))
    }
}

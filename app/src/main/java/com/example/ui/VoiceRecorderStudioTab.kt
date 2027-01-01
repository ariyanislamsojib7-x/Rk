package com.example.ui

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.ai.GeminiService
import com.example.data.AssistantSettings
import com.example.data.CartesiaApiKeyPreset
import com.example.data.CartesiaCreditEvent
import com.example.data.CartesiaVoicePreset
import com.example.data.deserializeCartesiaCreditLogs
import com.example.data.deserializeCartesiaKeys
import com.example.data.deserializeCartesiaVoices
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import com.example.utils.DeviceUtilitiesEngine
import com.example.voice.BUILT_IN_FEMALE_VOICES
import com.example.voice.BUILT_IN_MALE_VOICES
import com.example.voice.CartesiaAiClient
import com.example.voice.CustomImportedVoice
import com.example.voice.CustomVoiceStore
import com.example.voice.RecorderVoiceMode
import com.example.voice.VoiceDspEngine
import com.example.voice.WavPcmRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoiceRecorderStudioTab(
    settings: AssistantSettings,
    geminiService: GeminiService,
    onSaveCartesiaSession: (apiKey: String, voiceId: String, voiceName: String, verified: Boolean, language: String) -> Unit,
    onSelectCartesiaVoice: (voiceId: String, voiceName: String) -> Unit = { _, _ -> },
    onRemoveCartesiaVoice: (voiceId: String) -> Unit = {},
    onAddOrUpdateCartesiaKey: (preset: CartesiaApiKeyPreset, setActive: Boolean, delta: Long, logNote: String?) -> Unit = { _, _, _, _ -> },
    onSelectCartesiaKey: (keyId: String) -> Unit = {},
    onRemoveCartesiaKey: (keyId: String) -> Unit = {},
    onAdjustCartesiaCredits: (keyId: String, amount: Long, isAddAmount: Boolean, newAdminKey: String?) -> Unit = { _, _, _, _ -> },
    onApplyCartesiaLiveBalance: (keyId: String, remainingCredits: Long, agentCents: Long, errorText: String) -> Unit = { _, _, _, _ -> },
    onRecordCartesiaUsage: (apiKey: String, estimatedDeducted: Long, charCount: Int, liveRemaining: Long?, agentCents: Long) -> Unit = { _, _, _, _, _ -> },
    onClearCartesiaSession: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var selectedMode by remember { mutableStateOf(RecorderVoiceMode.NONE) }
    var selectedMaleId by remember { mutableStateOf(BUILT_IN_MALE_VOICES.first().id) }
    var selectedFemaleId by remember { mutableStateOf(BUILT_IN_FEMALE_VOICES.first().id) }

    var customVoices by remember { mutableStateOf(CustomVoiceStore.loadVoices(context)) }
    var selectedCustomId by remember { mutableStateOf(customVoices.firstOrNull()?.id.orEmpty()) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var importNameDraft by remember { mutableStateOf("") }
    var importIsMale by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    // Cartesia AI form state (supports multiple API keys + credit tracking + multiple Voice IDs)
    var cartesiaVoiceDraft by remember { mutableStateOf(settings.cartesiaVoiceId) }
    var cartesiaLabelDraft by remember { mutableStateOf("") }
    var verifyingCartesia by remember { mutableStateOf(false) }
    var cartesiaStatusMsg by remember { mutableStateOf<String?>(null) }
    var cartesiaErrorMsg by remember { mutableStateOf<String?>(null) }
    var cartesiaCreditFeedback by remember { mutableStateOf<String?>(null) }
    var cartesiaTextDraft by remember { mutableStateOf("") }
    val savedCartesiaKeys = remember(settings.cartesiaSavedKeysJson, settings.cartesiaApiKey) {
        val list = deserializeCartesiaKeys(settings.cartesiaSavedKeysJson).toMutableList()
        if (list.isEmpty() && settings.cartesiaApiKey.isNotBlank()) {
            list.add(
                CartesiaApiKeyPreset(
                    id = "ck_legacy",
                    label = "Key 1",
                    apiKey = settings.cartesiaApiKey
                )
            )
        }
        list.toList()
    }
    val activeCartesiaKeyPreset = remember(savedCartesiaKeys, settings.cartesiaActiveKeyId, settings.cartesiaApiKey) {
        savedCartesiaKeys.firstOrNull { it.id == settings.cartesiaActiveKeyId }
            ?: savedCartesiaKeys.firstOrNull { it.apiKey == settings.cartesiaApiKey }
            ?: savedCartesiaKeys.firstOrNull()
    }
    val activeCartesiaApiKey = activeCartesiaKeyPreset?.apiKey ?: settings.cartesiaApiKey
    val cartesiaCreditLogs = remember(settings.cartesiaCreditLogJson) {
        deserializeCartesiaCreditLogs(settings.cartesiaCreditLogJson)
    }
    val savedCartesiaVoices = remember(settings.cartesiaSavedVoicesJson, settings.cartesiaVoiceId, settings.cartesiaVoiceName, settings.cartesiaVerified) {
        val list = deserializeCartesiaVoices(settings.cartesiaSavedVoicesJson).toMutableList()
        if (settings.cartesiaVerified && settings.cartesiaVoiceId.isNotBlank() &&
            list.none { it.id.equals(settings.cartesiaVoiceId, ignoreCase = true) }
        ) {
            list.add(0, CartesiaVoicePreset(settings.cartesiaVoiceId, settings.cartesiaVoiceName.ifBlank { "Saved Voice" }))
        }
        list.toList()
    }

    // Recording & conversion state
    val pcmRecorder = remember { WavPcmRecorder() }
    var isRecording by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf("Converting voice…") }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var liveAmp by remember { mutableFloatStateOf(0f) }
    var lastConvertedFile by remember { mutableStateOf<File?>(null) }
    var lastOriginalFile by remember { mutableStateOf<File?>(null) }
    var lastTranscript by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf<String?>(null) }

    // Playback state
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var pcmFallbackTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var pcmFallbackJob by remember { mutableStateOf<Job?>(null) }
    var playingPath by remember { mutableStateOf<String?>(null) }

    var recordings by remember {
        mutableStateOf(
            DeviceUtilitiesEngine.recordingsDir(context).listFiles()
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
        )
    }

    fun refreshRecordings() {
        recordings = DeviceUtilitiesEngine.recordingsDir(context).listFiles()
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    fun refreshCustomVoices(selectId: String? = null) {
        val loaded = CustomVoiceStore.loadVoices(context)
        customVoices = loaded
        if (selectId != null) {
            selectedCustomId = selectId
        } else if (loaded.none { it.id == selectedCustomId }) {
            selectedCustomId = loaded.firstOrNull()?.id.orEmpty()
        }
    }

    fun stopPlayback() {
        pcmFallbackJob?.cancel()
        pcmFallbackJob = null
        runCatching { pcmFallbackTrack?.stop(); pcmFallbackTrack?.release() }
        pcmFallbackTrack = null
        runCatching { player?.stop(); player?.release() }
        player = null
        playingPath = null
    }

    fun playWavViaAudioTrack(file: File) {
        pcmFallbackJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val fixed = CartesiaAiClient.repairWavFileIfNeeded(file)
                val bytes = fixed.readBytes()
                if (bytes.size <= 44) error("Empty WAV audio")
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val channels = bb.getShort(22).toInt().coerceIn(1, 2)
                val sampleRate = bb.getInt(24).coerceIn(8000, 96000)
                val pcm = bytes.copyOfRange(44, bytes.size)
                val channelMask = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
                val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(channelMask)
                            .build()
                    )
                    .setBufferSizeInBytes((minBuf * 2).coerceAtLeast(8192))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
                pcmFallbackTrack = track
                withContext(Dispatchers.Main) { playingPath = file.absolutePath }
                track.play()
                var pos = 0
                while (isActive && pos < pcm.size) {
                    val chunk = (pcm.size - pos).coerceAtMost(4096)
                    val written = track.write(pcm, pos, chunk)
                    if (written <= 0) break
                    pos += written
                }
                val bytesPerSec = (sampleRate * channels * 2).coerceAtLeast(1)
                delay((pcm.size * 1000L / bytesPerSec).coerceAtLeast(0L).coerceAtMost(400L))
                runCatching { track.stop(); track.release() }
                if (pcmFallbackTrack === track) pcmFallbackTrack = null
                withContext(Dispatchers.Main) {
                    if (playingPath == file.absolutePath) playingPath = null
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    playingPath = null
                    Toast.makeText(context, "Playback failed: ${err.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun togglePlayback(file: File) {
        if (playingPath == file.absolutePath) {
            stopPlayback()
            return
        }
        stopPlayback()
        scope.launch {
            val playable = withContext(Dispatchers.IO) {
                CartesiaAiClient.repairWavFileIfNeeded(file)
            }
            refreshRecordings()
            val played = runCatching {
                val mp = MediaPlayer()
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                mp.setVolume(1.0f, 1.0f)
                FileInputStream(playable).use { fis ->
                    mp.setDataSource(fis.fd)
                }
                mp.setOnCompletionListener {
                    playingPath = null
                }
                mp.prepare()
                mp.start()
                player = mp
                playingPath = playable.absolutePath
            }.isSuccess

            if (!played) {
                if (playable.extension.equals("wav", true)) {
                    playWavViaAudioTrack(playable)
                } else {
                    Toast.makeText(context, "Playback failed for ${playable.name}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun downloadAudioFile(file: File) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val ready = CartesiaAiClient.repairWavFileIfNeeded(file)
                val mime = when (ready.extension.lowercase(Locale.US)) {
                    "mp3" -> "audio/mpeg"
                    "ogg" -> "audio/ogg"
                    "flac" -> "audio/flac"
                    "m4a", "mp4" -> "audio/mp4"
                    else -> "audio/wav"
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, ready.name)
                        put(MediaStore.Downloads.MIME_TYPE, mime)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/TasfiyaAi")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create download entry.")
                    resolver.openOutputStream(uri)?.use { out ->
                        ready.inputStream().use { inp -> inp.copyTo(out) }
                    } ?: error("Could not write audio file.")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TasfiyaAi")
                    dir.mkdirs()
                    ready.copyTo(File(dir, ready.name), overwrite = true)
                }
                ready.name
            }.onSuccess { savedName ->
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "ডাউনলোড হয়েছে: Downloads/TasfiyaAi/$savedName", Toast.LENGTH_LONG).show()
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Download failed: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun shareAudioFile(file: File) {
        runCatching {
            val ready = CartesiaAiClient.repairWavFileIfNeeded(file)
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val copy = File(exportDir, ready.name)
            ready.copyTo(copy, overwrite = true)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
            val mime = when (ready.extension.lowercase(Locale.US)) {
                "mp3" -> "audio/mpeg"
                "ogg" -> "audio/ogg"
                "flac" -> "audio/flac"
                "wav" -> "audio/wav"
                else -> "audio/mp4"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Audio").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasMic = it
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            importNameDraft = ""
            importIsMale = false
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            elapsedSec = 0L
            var ticks = 0
            while (isRecording) {
                delay(100L)
                liveAmp = pcmRecorder.currentAmplitude
                ticks++
                if (ticks % 10 == 0) elapsedSec++
            }
        } else {
            liveAmp = 0f
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pcmRecorder.cancel()
            stopPlayback()
        }
    }

    // Import Voice naming & gender dialog
    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { if (!importing) pendingImportUri = null },
            title = { Text("Import Voice Sample") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "ফোনের স্টোরেজ থেকে নেওয়া অডিওটির নাম ও ধরন (Male / Female) বেছে নিন:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = importNameDraft,
                        onValueChange = { importNameDraft = it },
                        label = { Text("Voice Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = importIsMale,
                            onClick = { importIsMale = true },
                            label = { Text("Male (ছেলে)") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = !importIsMale,
                            onClick = { importIsMale = false },
                            label = { Text("Female (মেয়ে)") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
                    if (importing) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Analyzing voice pitch…", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !importing,
                    onClick = {
                        scope.launch {
                            importing = true
                            CustomVoiceStore.importFromUri(context, uri, importNameDraft, importIsMale)
                                .onSuccess { v ->
                                    refreshCustomVoices(selectId = v.id)
                                    selectedMode = RecorderVoiceMode.IMPORTED
                                    Toast.makeText(
                                        context,
                                        "Imported '${v.name}' (${if (v.isMale) "Male" else "Female"}, ~${v.estimatedPitchHz.toInt()} Hz)",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, "Import failed: ${it.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            importing = false
                            pendingImportUri = null
                        }
                    }
                ) { Text("Save Voice") }
            },
            dismissButton = {
                TextButton(enabled = !importing, onClick = { pendingImportUri = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // 1. Voice Model Mode Selector
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Voice Model", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "রেকর্ডিং শুরু করার আগে ভয়েস বেছে নিন — None দিলে আপনার আসল কণ্ঠই রেকর্ড হবে।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RecorderVoiceMode.entries.forEach { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { selectedMode = mode; statusError = null },
                    label = { Text("${mode.label} • ${mode.bnLabel}") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("recorder_mode_${mode.name.lowercase()}")
                )
            }
        }

        // Mode-specific sub-panel
        when (selectedMode) {
            RecorderVoiceMode.NONE -> {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Original Mode: কোনো পরিবর্তন ছাড়াই আপনার নিজের আসল কণ্ঠ রেকর্ড ও সেভ হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusEmerald
                )
            }

            RecorderVoiceMode.MALE -> {
                Spacer(Modifier.height(10.dp))
                Text("Male Voice Models (ছেলে)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BUILT_IN_MALE_VOICES.forEach { p ->
                        FilterChip(
                            selected = selectedMaleId == p.id,
                            onClick = { selectedMaleId = p.id },
                            label = { Text("${p.name} (${p.bnSubtitle})") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            RecorderVoiceMode.FEMALE -> {
                Spacer(Modifier.height(10.dp))
                Text("Female Voice Models (মেয়ে)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BUILT_IN_FEMALE_VOICES.forEach { p ->
                        FilterChip(
                            selected = selectedFemaleId == p.id,
                            onClick = { selectedFemaleId = p.id },
                            label = { Text("${p.name} (${p.bnSubtitle})") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            RecorderVoiceMode.IMPORTED -> {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import_voice_storage_btn")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import Voice from Phone Storage")
                }
                val maleImports = customVoices.filter { it.isMale }
                val femaleImports = customVoices.filter { !it.isMale }
                if (customVoices.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "ফোনের মেমোরি থেকে যেকোনো ছেলে বা মেয়ের অডিও ইমপোর্ট করুন — অ্যাপ স্বয়ংক্রিয়ভাবে ভয়েসের পিচ মেপে আপনার রেকর্ড করা কণ্ঠ রূপান্তর করবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (maleImports.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Imported Male (${maleImports.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        maleImports.forEach { v ->
                            ImportedVoiceRow(
                                voice = v,
                                selected = selectedCustomId == v.id,
                                playing = playingPath == v.filePath,
                                onSelect = { selectedCustomId = v.id },
                                onPlay = { togglePlayback(File(v.filePath)) },
                                onDelete = {
                                    if (playingPath == v.filePath) stopPlayback()
                                    CustomVoiceStore.deleteVoice(context, v.id)
                                    refreshCustomVoices()
                                }
                            )
                        }
                    }
                    if (femaleImports.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Imported Female (${femaleImports.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        femaleImports.forEach { v ->
                            ImportedVoiceRow(
                                voice = v,
                                selected = selectedCustomId == v.id,
                                playing = playingPath == v.filePath,
                                onSelect = { selectedCustomId = v.id },
                                onPlay = { togglePlayback(File(v.filePath)) },
                                onDelete = {
                                    if (playingPath == v.filePath) stopPlayback()
                                    CustomVoiceStore.deleteVoice(context, v.id)
                                    refreshCustomVoices()
                                }
                            )
                        }
                    }
                }
            }

            RecorderVoiceMode.CARTESIA -> {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cartesia AI (Free / Paid)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    if (settings.cartesiaVerified && activeCartesiaApiKey.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(999.dp), color = StatusEmerald.copy(alpha = 0.16f)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(14.dp))
                                Text(
                                    settings.cartesiaVoiceName.ifBlank { "Connected" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusEmerald
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                CartesiaMultiKeyCreditSection(
                    savedKeys = savedCartesiaKeys,
                    activeKeyId = activeCartesiaKeyPreset?.id.orEmpty(),
                    creditLogs = cartesiaCreditLogs,
                    onAddOrUpdateKey = onAddOrUpdateCartesiaKey,
                    onSelectKey = onSelectCartesiaKey,
                    onRemoveKey = onRemoveCartesiaKey,
                    onAdjustCredits = onAdjustCartesiaCredits,
                    onApplyLiveBalance = onApplyCartesiaLiveBalance
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = cartesiaVoiceDraft,
                    onValueChange = { cartesiaVoiceDraft = it; cartesiaErrorMsg = null },
                    label = { Text("Cartesia Voice ID (add new or multiple)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cartesia_voice_id_input")
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = cartesiaLabelDraft,
                    onValueChange = { cartesiaLabelDraft = it },
                    label = { Text("Custom Voice Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cartesia_voice_label_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !verifyingCartesia,
                        onClick = {
                            scope.launch {
                                if (activeCartesiaApiKey.isBlank()) {
                                    cartesiaErrorMsg = "প্রথমে উপরে একটি Cartesia API Key যোগ করুন।"
                                    return@launch
                                }
                                verifyingCartesia = true
                                cartesiaErrorMsg = null
                                cartesiaStatusMsg = null
                                val targetId = cartesiaVoiceDraft.trim()
                                val res = CartesiaAiClient.verifyVoice(activeCartesiaApiKey, targetId)
                                if (res.ok) {
                                    val finalName = cartesiaLabelDraft.trim().ifBlank { res.voiceName }
                                    onSaveCartesiaSession(activeCartesiaApiKey, targetId, finalName, true, res.language)
                                    cartesiaStatusMsg = "Saved & selected: $finalName" +
                                        (if (res.language.isNotBlank()) " (${res.language})" else "")
                                    cartesiaVoiceDraft = ""
                                    cartesiaLabelDraft = ""
                                } else {
                                    cartesiaErrorMsg = res.errorMessage ?: "Verification failed."
                                }
                                verifyingCartesia = false
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cartesia_verify_btn")
                    ) {
                        if (verifyingCartesia) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text(if (savedCartesiaVoices.isEmpty()) "Connect & Verify" else "Add & Verify Voice")
                        }
                    }
                    if (settings.cartesiaVerified || activeCartesiaApiKey.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onClearCartesiaSession()
                                cartesiaVoiceDraft = ""
                                cartesiaLabelDraft = ""
                                cartesiaStatusMsg = null
                                cartesiaErrorMsg = null
                                cartesiaCreditFeedback = null
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Clear All") }
                    }
                }
                cartesiaStatusMsg?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = StatusEmerald)
                }
                cartesiaErrorMsg?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCoral)
                }
                if (savedCartesiaVoices.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Saved Cartesia Voices (${savedCartesiaVoices.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    savedCartesiaVoices.forEach { preset ->
                        val isActiveVoice = preset.id.equals(settings.cartesiaVoiceId, ignoreCase = true)
                        Surface(
                            onClick = {
                                onSelectCartesiaVoice(preset.id, preset.name.ifBlank { "Cartesia Voice" })
                                cartesiaStatusMsg = "Active voice: ${preset.name.ifBlank { preset.id.take(8) }}"
                                cartesiaErrorMsg = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActiveVoice) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (isActiveVoice) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).testTag("cartesia_preset_${preset.id.take(8)}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isActiveVoice) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Active voice", tint = StatusEmerald, modifier = Modifier.size(15.dp))
                                        }
                                        Text(
                                            preset.name.ifBlank { "Cartesia Voice" },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                        if (preset.language.isNotBlank()) {
                                            Text(
                                                "(${preset.language})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StatusEmerald
                                            )
                                        }
                                    }
                                    Text(
                                        "${preset.id.take(10)}…${preset.id.takeLast(6)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveCartesiaVoice(preset.id) }
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove Cartesia voice ID",
                                        tint = StatusCoral
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Note: Cartesia-তে সরাসরি audio-to-audio /voice-changer বন্ধ হয়েছে। তাই রেকর্ড করলে আপনার কথা টেক্সটে কনভার্ট করে (Gemini key দিয়ে) সরাসরি Cartesia Sonic 3.6 ভয়েসে নতুন অডিও তৈরি হবে। চাইলে নিচে সরাসরি টেক্সট লিখেও তৈরি করতে পারেন:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = cartesiaTextDraft,
                    onValueChange = { cartesiaTextDraft = it },
                    label = { Text("Optional: Type Bengali/English text for Cartesia") },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                if (cartesiaTextDraft.isNotBlank()) {
                    val activeLabel = settings.cartesiaVoiceName.ifBlank { "Cartesia AI" }
                    val estCredits = CartesiaAiClient.estimateCreditsForText(cartesiaTextDraft)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "আনুমানিক ক্রেডিট খরচ: ~$estCredits cr (${cartesiaTextDraft.trim().length} chars)" +
                            (activeCartesiaKeyPreset?.let { k ->
                                if (k.remainingCredits >= 0L) " • ${k.label} বাকি: ${k.remainingCredits}" else " • Key: ${k.label}"
                            } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        enabled = !isProcessing && settings.cartesiaVerified && settings.cartesiaVoiceId.isNotBlank() && activeCartesiaApiKey.isNotBlank(),
                        onClick = {
                            scope.launch {
                                isProcessing = true
                                processingLabel = "Generating with $activeLabel…"
                                statusError = null
                                cartesiaCreditFeedback = null
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                val outFile = File(DeviceUtilitiesEngine.recordingsDir(context), "CARTESIA_${stamp}.wav")
                                val keyToUse = activeCartesiaApiKey
                                val adminCheckKey = activeCartesiaKeyPreset?.adminKey?.ifBlank {
                                    if (keyToUse.startsWith("sk_car_admin_")) keyToUse else ""
                                }.orEmpty()
                                CartesiaAiClient.synthesizeWithUsage(
                                    apiKey = keyToUse,
                                    voiceId = settings.cartesiaVoiceId,
                                    transcript = cartesiaTextDraft,
                                    outputFile = outFile
                                ).onSuccess { res ->
                                    var liveRem: Long? = null
                                    var agentCents = -1L
                                    if (adminCheckKey.isNotBlank()) {
                                        val bal = CartesiaAiClient.fetchBalance(adminCheckKey)
                                        if (bal.ok) {
                                            liveRem = bal.remainingCredits
                                            agentCents = bal.remainingAgentCents
                                        }
                                    }
                                    onRecordCartesiaUsage(keyToUse, res.estimatedCredits, res.charCount, liveRem, agentCents)
                                    val prevRem = activeCartesiaKeyPreset?.remainingCredits ?: -1L
                                    val actualDeducted = if (liveRem != null && prevRem >= 0L && prevRem >= liveRem) prevRem - liveRem else res.estimatedCredits
                                    val nextRem = liveRem ?: if (prevRem >= 0L) (prevRem - res.estimatedCredits).coerceAtLeast(0L) else -1L
                                    cartesiaCreditFeedback = buildString {
                                        append(if (liveRem != null) "লাইভ ক্রেডিট কেটেছে: " else "ক্রেডিট কেটেছে: ")
                                        append("-$actualDeducted cr")
                                        if (nextRem >= 0L) append(" • বাকি: $nextRem cr")
                                    }
                                    lastConvertedFile = res.file
                                    lastTranscript = cartesiaTextDraft.trim()
                                    refreshRecordings()
                                    togglePlayback(res.file)
                                }.onFailure {
                                    statusError = it.localizedMessage ?: "Cartesia generation failed."
                                }
                                isProcessing = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Generate with $activeLabel")
                    }
                }
                cartesiaCreditFeedback?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = StatusEmerald)
                }
            }
        }
    }

    // 2. Main Voice Recorder Card (preserves Screenshot 2 clean visual identity)
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                Icons.Rounded.Mic,
                contentDescription = null,
                tint = if (isRecording) StatusCoral else MaterialTheme.colorScheme.primary
            )
            Text("Voice Recorder", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "%02d : %02d".format(elapsedSec / 60, elapsedSec % 60),
            style = MaterialTheme.typography.headlineLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            ),
            color = if (isRecording) StatusCoral else MaterialTheme.colorScheme.onSurface
        )
        if (isRecording) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { liveAmp.coerceIn(0.05f, 1f) },
                color = StatusCoral,
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
        }
        if (isProcessing) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(processingLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        statusError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCoral)
        }
        Spacer(Modifier.height(12.dp))
        if (!hasMic) {
            Button(
                onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Grant Microphone Permission")
            }
        } else {
            Button(
                enabled = !isProcessing,
                onClick = {
                    if (!isRecording) {
                        statusError = null
                        stopPlayback()
                        if (selectedMode == RecorderVoiceMode.IMPORTED && customVoices.none { it.id == selectedCustomId }) {
                            statusError = "প্রথমে ফোনের স্টোরেজ থেকে একটি ভয়েস ইমপোর্ট করুন।"
                            return@Button
                        }
                        if (selectedMode == RecorderVoiceMode.CARTESIA && !settings.cartesiaVerified) {
                            statusError = "প্রথমে Cartesia AI API Key এবং Voice ID দিয়ে Connect & Verify করুন।"
                            return@Button
                        }
                        pcmRecorder.start { err ->
                            scope.launch {
                                statusError = err
                                isRecording = false
                            }
                        }
                        isRecording = true
                    } else {
                        isRecording = false
                        scope.launch {
                            isProcessing = true
                            val pcm = pcmRecorder.stopAndGetPcm()
                            val sampleRate = pcmRecorder.getSampleRate()
                            if (pcm.size < sampleRate / 5) {
                                statusError = "রেকর্ডিং খুব ছোট। আবার চেষ্টা করুন।"
                                isProcessing = false
                                return@launch
                            }
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                            val recDir = DeviceUtilitiesEngine.recordingsDir(context)
                            val origFile = File(recDir, "ORIG_${stamp}.wav")
                            withContext(Dispatchers.IO) {
                                VoiceDspEngine.writeWavFile(pcm, sampleRate, origFile)
                            }
                            lastOriginalFile = origFile
                            lastTranscript = ""

                            when (selectedMode) {
                                RecorderVoiceMode.NONE -> {
                                    lastConvertedFile = origFile
                                    refreshRecordings()
                                    togglePlayback(origFile)
                                }

                                RecorderVoiceMode.MALE -> {
                                    val profile = BUILT_IN_MALE_VOICES.firstOrNull { it.id == selectedMaleId }
                                        ?: BUILT_IN_MALE_VOICES.first()
                                    processingLabel = "Converting to ${profile.name}…"
                                    val outFile = File(recDir, "MALE_${stamp}.wav")
                                    withContext(Dispatchers.IO) {
                                        val converted = VoiceDspEngine.convertVoice(
                                            pcm, sampleRate, profile.pitchFactor, profile.warmthGain, profile.brightnessGain
                                        )
                                        VoiceDspEngine.writeWavFile(converted, sampleRate, outFile)
                                    }
                                    lastConvertedFile = outFile
                                    refreshRecordings()
                                    togglePlayback(outFile)
                                }

                                RecorderVoiceMode.FEMALE -> {
                                    val profile = BUILT_IN_FEMALE_VOICES.firstOrNull { it.id == selectedFemaleId }
                                        ?: BUILT_IN_FEMALE_VOICES.first()
                                    processingLabel = "Converting to ${profile.name}…"
                                    val outFile = File(recDir, "FEMALE_${stamp}.wav")
                                    withContext(Dispatchers.IO) {
                                        val converted = VoiceDspEngine.convertVoice(
                                            pcm, sampleRate, profile.pitchFactor, profile.warmthGain, profile.brightnessGain
                                        )
                                        VoiceDspEngine.writeWavFile(converted, sampleRate, outFile)
                                    }
                                    lastConvertedFile = outFile
                                    refreshRecordings()
                                    togglePlayback(outFile)
                                }

                                RecorderVoiceMode.IMPORTED -> {
                                    val target = customVoices.firstOrNull { it.id == selectedCustomId }
                                    if (target == null) {
                                        statusError = "কোনো ইমপোর্টেড ভয়েস সিলেক্ট করা নেই।"
                                    } else {
                                        processingLabel = "Matching '${target.name}'…"
                                        val outFile = File(recDir, "CUSTOM_${if (target.isMale) "M" else "F"}_${stamp}.wav")
                                        withContext(Dispatchers.IO) {
                                            val userPitch = VoiceDspEngine.estimateMedianPitchHz(pcm, sampleRate)
                                                ?: if (target.isMale) 185f else 125f
                                            val ratio = (target.estimatedPitchHz / userPitch).coerceIn(0.62f, 1.55f)
                                            val warmth = if (target.isMale) 1.32f else 0.78f
                                            val bright = if (target.isMale) 0.90f else 1.20f
                                            val converted = VoiceDspEngine.convertVoice(pcm, sampleRate, ratio, warmth, bright)
                                            VoiceDspEngine.writeWavFile(converted, sampleRate, outFile)
                                        }
                                        lastConvertedFile = outFile
                                        refreshRecordings()
                                        togglePlayback(outFile)
                                    }
                                }

                                RecorderVoiceMode.CARTESIA -> {
                                    if (settings.customGeminiKey.isBlank()) {
                                        statusError = "অডিও থেকে টেক্সট বুঝতে Menu > API Key-তে Gemini API Key দিন, অথবা Cartesia বক্সে সরাসরি টেক্সট লিখে Generate করুন।"
                                        refreshRecordings()
                                    } else {
                                        processingLabel = "Transcribing & converting via Cartesia AI…"
                                        val wavBytes = withContext(Dispatchers.IO) {
                                            VoiceDspEngine.pcmToWavBytes(pcm, sampleRate)
                                        }
                                        runCatching {
                                            geminiService.transcribeAudioWav(
                                                apiKey = settings.customGeminiKey,
                                                modelId = settings.geminiModelId,
                                                wavAudioBytes = wavBytes
                                            )
                                        }.onSuccess { transcript ->
                                            if (transcript.isBlank()) {
                                                statusError = "কোনো স্পষ্ট কথা শোনা যায়নি। আবার চেষ্টা করুন।"
                                            } else {
                                                lastTranscript = transcript
                                                val outFile = File(recDir, "CARTESIA_${stamp}.wav")
                                                val keyToUse = activeCartesiaApiKey
                                                val adminCheckKey = activeCartesiaKeyPreset?.adminKey?.ifBlank {
                                                    if (keyToUse.startsWith("sk_car_admin_")) keyToUse else ""
                                                }.orEmpty()
                                                CartesiaAiClient.synthesizeWithUsage(
                                                    apiKey = keyToUse,
                                                    voiceId = settings.cartesiaVoiceId,
                                                    transcript = transcript,
                                                    outputFile = outFile
                                                ).onSuccess { res ->
                                                    var liveRem: Long? = null
                                                    var agentCents = -1L
                                                    if (adminCheckKey.isNotBlank()) {
                                                        val bal = CartesiaAiClient.fetchBalance(adminCheckKey)
                                                        if (bal.ok) {
                                                            liveRem = bal.remainingCredits
                                                            agentCents = bal.remainingAgentCents
                                                        }
                                                    }
                                                    onRecordCartesiaUsage(keyToUse, res.estimatedCredits, res.charCount, liveRem, agentCents)
                                                    val prevRem = activeCartesiaKeyPreset?.remainingCredits ?: -1L
                                                    val actualDeducted = if (liveRem != null && prevRem >= 0L && prevRem >= liveRem) prevRem - liveRem else res.estimatedCredits
                                                    val nextRem = liveRem ?: if (prevRem >= 0L) (prevRem - res.estimatedCredits).coerceAtLeast(0L) else -1L
                                                    cartesiaCreditFeedback = buildString {
                                                        append(if (liveRem != null) "লাইভ ক্রেডিট কেটেছে: " else "ক্রেডিট কেটেছে: ")
                                                        append("-$actualDeducted cr")
                                                        if (nextRem >= 0L) append(" • বাকি: $nextRem cr")
                                                    }
                                                    lastConvertedFile = res.file
                                                    refreshRecordings()
                                                    togglePlayback(res.file)
                                                }.onFailure { err ->
                                                    statusError = err.localizedMessage ?: "Cartesia synthesis failed."
                                                    refreshRecordings()
                                                }
                                            }
                                        }.onFailure { err ->
                                            statusError = "Transcription failed: ${err.localizedMessage}"
                                            refreshRecordings()
                                        }
                                    }
                                }
                            }
                            isProcessing = false
                        }
                    }
                },
                colors = if (isRecording) {
                    ButtonDefaults.buttonColors(containerColor = StatusCoral, contentColor = Color.White)
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("voice_recorder_toggle_btn")
            ) {
                Icon(
                    if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        isRecording && selectedMode == RecorderVoiceMode.NONE -> "Stop & Save Original"
                        isRecording -> "Stop & Convert Voice"
                        else -> "Start Recording"
                    }
                )
            }
        }

        // Quick playback & download after recording / Cartesia AI generation
        if (lastConvertedFile != null && lastConvertedFile?.exists() == true) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val conv = lastConvertedFile!!
                val convPlaying = playingPath == conv.absolutePath
                OutlinedButton(
                    onClick = { togglePlayback(conv) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(if (convPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (conv == lastOriginalFile) "Play Original" else "Play Result")
                }
                Button(
                    onClick = { downloadAudioFile(conv) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("voice_result_download_btn")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download audio", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Download")
                }
            }
            if (lastOriginalFile != null && lastOriginalFile != lastConvertedFile && lastOriginalFile!!.exists()) {
                Spacer(Modifier.height(6.dp))
                val orig = lastOriginalFile!!
                val origPlaying = playingPath == orig.absolutePath
                OutlinedButton(
                    onClick = { togglePlayback(orig) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(if (origPlaying) Icons.Rounded.Stop else Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play Original Recording")
                }
            }
            if (lastTranscript.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("Transcript: \"$lastTranscript\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    // 3. Saved Recordings List
    if (recordings.isNotEmpty()) {
        Text("Saved Recordings (${recordings.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        recordings.forEach { file ->
            val isPlayingThis = playingPath == file.absolutePath
            val badge = when {
                file.name.startsWith("CARTESIA_") -> "Cartesia AI" to StatusEmerald
                file.name.startsWith("MALE_") -> "Male" to MaterialTheme.colorScheme.primary
                file.name.startsWith("FEMALE_") -> "Female" to Color(0xFFE879F9)
                file.name.startsWith("CUSTOM_M_") -> "Imported M" to StatusAmber
                file.name.startsWith("CUSTOM_F_") -> "Imported F" to StatusAmber
                else -> "Original" to MaterialTheme.colorScheme.onSurfaceVariant
            }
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(badge.first, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = badge.second)
                            Text("${file.length() / 1024} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { togglePlayback(file) }) {
                        Icon(
                            if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or stop recording",
                            tint = StatusEmerald
                        )
                    }
                    IconButton(onClick = { downloadAudioFile(file) }) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = "Download recording to Downloads",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { shareAudioFile(file) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share recording")
                    }
                    IconButton(onClick = {
                        if (isPlayingThis) stopPlayback()
                        file.delete()
                        if (lastConvertedFile == file) lastConvertedFile = null
                        if (lastOriginalFile == file) lastOriginalFile = null
                        refreshRecordings()
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete recording", tint = StatusCoral)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedVoiceRow(
    voice: CustomImportedVoice,
    selected: Boolean,
    playing: Boolean,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(voice.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                Text(
                    "${if (voice.isMale) "Male" else "Female"} • ~${voice.estimatedPitchHz.toInt()} Hz",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPlay) {
                Icon(
                    if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = "Preview imported voice",
                    tint = StatusEmerald
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete imported voice", tint = StatusCoral)
            }
        }
    }
}

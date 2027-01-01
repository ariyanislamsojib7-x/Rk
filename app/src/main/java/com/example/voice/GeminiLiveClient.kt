package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

private const val TAG = "GeminiLiveClient"
private const val INPUT_SAMPLE_RATE = 16000
private const val OUTPUT_SAMPLE_RATE = 24000
private const val MIC_CHUNK_BYTES = 640 // 20ms ultra-fast 16kHz 16-bit mono PCM

/**
 * Full-duplex Google Gemini Live API client (BidiGenerateContent over WebSocket).
 * - Streams 20ms raw 16kHz PCM mic frames live to Gemini (sub-frame real-time hearing).
 * - Responds immediately (~280ms silence VAD) in Google's real human female voice (Aoede).
 * - Uses urgent OS audio priority so listening stays instant in foreground AND background.
 * - Supports full bidirectional Function Calling (tools / toolCall / toolResponse)
 *   for complete A-to-Z Android phone control while speaking.
 * - Supports live input/output transcriptions and natural barge-in interruption.
 */
class GeminiLiveClient {

    data class LiveToolCall(
        val id: String,
        val name: String,
        val args: Map<String, String>
    )

    data class LiveToolResponse(
        val id: String,
        val name: String,
        val result: String
    )

    interface Listener {
        fun onReady()
        fun onUserTranscriptUpdate(partial: String)
        fun onAssistantTranscriptUpdate(partial: String)
        fun onAssistantSpeakingChanged(speaking: Boolean)
        fun onToolCall(calls: List<LiveToolCall>)
        fun onTurnComplete(userText: String, assistantText: String)
        fun onFallbackNeeded(reason: String)
        fun onSessionClosed()
    }

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Required for persistent WebSockets
        .pingInterval(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _liveCaption = MutableStateFlow("")
    val liveCaption: StateFlow<String> = _liveCaption.asStateFlow()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var readyWs: WebSocket? = null

    private val preSetupQueue = ConcurrentLinkedQueue<ByteArray>()

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var aec: AcousticEchoCanceler? = null

    @Volatile
    private var ns: NoiseSuppressor? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var micJob: Job? = null

    @Volatile
    private var playerJob: Job? = null

    @Volatile
    private var connectJob: Job? = null

    @Volatile
    private var setupComplete = AtomicBoolean(false)

    @Volatile
    private var closing = AtomicBoolean(false)

    @Volatile
    private var hasHardwareAec = false

    @Volatile
    private var lastPlaybackByteTimeMs = 0L

    @Volatile
    private var speakingStartedAtMs = 0L

    @Volatile
    private var serverTurnComplete = AtomicBoolean(false)

    private val flushRequested = AtomicBoolean(false)

    @Volatile
    private var cachedLiveKey = ""

    @Volatile
    private var cachedLiveModels: List<String> = emptyList()

    @Volatile
    private var cachedWorkingModel: String = ""

    @Volatile
    private var cachedWorkingIncludeVadPadding: Boolean = true

    @Volatile
    private var cachedWorkingIncludeThinkingZero: Boolean = true

    // True local barge-in guard: cuts old assistant playback in <20ms AND drops stale in-flight packets!
    private val suppressStaleModelAudio = AtomicBoolean(false)

    @Volatile
    private var bargeInTriggeredAtMs = 0L

    private val pcmOutQueue = LinkedBlockingQueue<ByteArray>()
    private val userTurnBuffer = StringBuilder()
    private val modelTurnBuffer = StringBuilder()

    @Volatile
    private var listener: Listener? = null

    /**
     * Silently discovers and caches Live WebSocket models ahead of time so tapping the mic
     * starts streaming instantly with 0ms model-lookup delay.
     */
    fun preWarm(apiKey: String) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return
        if (cleanKey == cachedLiveKey && cachedLiveModels.isNotEmpty()) return
        scope.launch {
            runCatching { discoverLiveModels(cleanKey) }
        }
    }

    fun startSession(
        apiKey: String,
        voiceName: String,
        systemInstruction: String,
        toolsJson: JSONArray? = null,
        listener: Listener
    ) {
        stop()
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            listener.onFallbackNeeded("Missing API key")
            return
        }
        val safeVoice = com.example.data.sanitizeFemaleGeminiVoice(voiceName)
        this.listener = listener
        closing.set(false)
        setupComplete.set(false)
        readyWs = null
        preSetupQueue.clear()
        suppressStaleModelAudio.set(false)
        flushRequested.set(false)
        serverTurnComplete.set(false)
        bargeInTriggeredAtMs = 0L
        speakingStartedAtMs = 0L
        userTurnBuffer.setLength(0)
        modelTurnBuffer.setLength(0)
        _liveCaption.value = ""
        _isActive.value = true

        // Start AudioRecord + AudioTrack IN PARALLEL with the WebSocket handshake
        // so zero syllables are missed and hardware warmup adds 0ms to first reply!
        startPlaybackThread()
        startMicPipeline()

        connectJob = scope.launch {
            val models = discoverLiveModels(cleanKey)
            if (closing.get()) return@launch
            if (models.isEmpty()) {
                Log.w(TAG, "No bidiGenerateContent Live models found; using direct audio fallback.")
                stopInternal(notifyClosed = false)
                listener.onFallbackNeeded("No Live model enabled for this API key.")
                return@launch
            }
            // Start straight with the last known winning model & config so reconnects are instant!
            val orderedModels = if (cachedLiveKey == cleanKey && cachedWorkingModel.isNotBlank() && models.contains(cachedWorkingModel)) {
                listOf(cachedWorkingModel) + models.filter { it != cachedWorkingModel }
            } else {
                models
            }
            val usePad = if (cachedWorkingModel.isNotBlank() && cachedLiveKey == cleanKey) cachedWorkingIncludeVadPadding else true
            val useThink0 = if (cachedWorkingModel.isNotBlank() && cachedLiveKey == cleanKey) cachedWorkingIncludeThinkingZero else true
            connectToLiveModel(
                cleanKey,
                orderedModels,
                0,
                safeVoice,
                systemInstruction,
                toolsJson,
                includeTools = true,
                includeVadPadding = usePad,
                includeThinkingZero = useThink0
            )
        }
    }

    private suspend fun discoverLiveModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        if (apiKey == cachedLiveKey && cachedLiveModels.isNotEmpty()) {
            return@withContext cachedLiveModels
        }
        val discovered = mutableListOf<String>()
        runCatching {
            val encoded = URLEncoder.encode(apiKey, "UTF-8")
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models?key=$encoded&pageSize=100"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 7_000
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val arr = JSONObject(raw).optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                        var supportsBidi = false
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j).equals("bidiGenerateContent", ignoreCase = true)) {
                                supportsBidi = true
                                break
                            }
                        }
                        if (!supportsBidi) continue
                        val id = obj.optString("name", "").removePrefix("models/").trim()
                        if (id.isNotBlank() && !id.contains("thinking", true)) {
                            discovered.add(id)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
        val ranked = discovered.sortedWith(
            compareByDescending<String> { it.contains("native-audio", ignoreCase = true) }
                .thenByDescending { it.contains("flash", ignoreCase = true) }
                .thenByDescending { it }
        )
        val result = (ranked + listOf(
            "gemini-2.5-flash-native-audio-preview-12-2025",
            "gemini-2.5-flash-native-audio-preview-09-2025",
            "gemini-2.0-flash-live-001"
        )).distinct()
        cachedLiveKey = apiKey
        cachedLiveModels = result
        Log.i(TAG, "Discovered Gemini Live candidate models: $result")
        result
    }

    private fun connectToLiveModel(
        apiKey: String,
        models: List<String>,
        index: Int,
        voiceName: String,
        systemInstruction: String,
        toolsJson: JSONArray?,
        includeTools: Boolean,
        includeVadPadding: Boolean,
        includeThinkingZero: Boolean = true
    ) {
        if (closing.get()) return
        if (index >= models.size) {
            _isActive.value = false
            listener?.onFallbackNeeded("Could not connect to Gemini Live WebSocket.")
            return
        }
        val modelId = models[index]
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$encodedKey"
        val request = Request.Builder().url(url).build()

        Log.i(TAG, "Connecting Gemini Live model=$modelId voice=$voiceName tools=$includeTools padding=$includeVadPadding think0=$includeThinkingZero")
        var didCompleteSetup = false

        val ws = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (closing.get()) {
                    ws.close(1000, "closed")
                    return
                }
                val setupObj = JSONObject().apply {
                    put("model", "models/$modelId")
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().apply { put("AUDIO") })
                        if (includeThinkingZero) {
                            put("thinkingConfig", JSONObject().apply {
                                put("thinkingBudget", 0)
                            })
                        }
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", voiceName)
                                })
                            })
                        })
                    })
                    put("systemInstruction", JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", systemInstruction) })
                        })
                    })
                    put("inputAudioTranscription", JSONObject())
                    put("outputAudioTranscription", JSONObject())
                    put("realtimeInputConfig", JSONObject().apply {
                        put("automaticActivityDetection", JSONObject().apply {
                            put("disabled", false)
                            put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                            put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                            if (includeVadPadding) {
                                put("prefixPaddingMs", 25)
                            }
                            put("silenceDurationMs", 50)
                        })
                    })
                    if (includeTools && toolsJson != null && toolsJson.length() > 0) {
                        put("tools", toolsJson)
                    }
                }
                val setupPayload = JSONObject().apply { put("setup", setupObj) }
                ws.send(setupPayload.toString())
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleServerJson(text) {
                    if (!didCompleteSetup) {
                        didCompleteSetup = true
                        cachedLiveKey = apiKey
                        cachedWorkingModel = modelId
                        cachedWorkingIncludeVadPadding = includeVadPadding
                        cachedWorkingIncludeThinkingZero = includeThinkingZero
                        readyWs = ws
                        setupComplete.set(true)
                        if (micJob?.isActive != true) startMicPipeline()
                        if (playerJob?.isActive != true) startPlaybackThread()
                        listener?.onReady()
                    }
                }
            }

            override fun onMessage(ws: WebSocket, bytes: ByteString) {
                handleServerJson(bytes.utf8()) {
                    if (!didCompleteSetup) {
                        didCompleteSetup = true
                        cachedLiveKey = apiKey
                        cachedWorkingModel = modelId
                        cachedWorkingIncludeVadPadding = includeVadPadding
                        cachedWorkingIncludeThinkingZero = includeThinkingZero
                        readyWs = ws
                        setupComplete.set(true)
                        if (micJob?.isActive != true) startMicPipeline()
                        if (playerJob?.isActive != true) startPlaybackThread()
                        listener?.onReady()
                    }
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (closing.get()) return
                Log.w(TAG, "Gemini Live failed on $modelId (http=${response?.code}): ${t.message}")
                if (!didCompleteSetup && index + 1 < models.size) {
                    connectToLiveModel(apiKey, models, index + 1, voiceName, systemInstruction, toolsJson, includeTools, includeVadPadding, includeThinkingZero)
                } else {
                    stopInternal(notifyClosed = false)
                    listener?.onFallbackNeeded(t.message ?: "Live WebSocket error")
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (closing.get()) return
                Log.i(TAG, "Gemini Live closed on $modelId (code=$code, reason=$reason)")
                if (!didCompleteSetup && includeThinkingZero && (code == 1007 || reason.contains("thinking", true) || reason.contains("unknown", true))) {
                    // FIRST strip thinkingConfig while keeping tools and VAD padding!
                    connectToLiveModel(apiKey, models, index, voiceName, systemInstruction, toolsJson, includeTools = includeTools, includeVadPadding = includeVadPadding, includeThinkingZero = false)
                } else if (!didCompleteSetup && includeVadPadding && (code == 1007 || reason.contains("prefixPadding", true) || reason.contains("unknown", true))) {
                    // SECOND strip prefixPaddingMs while KEEPING tools enabled!
                    connectToLiveModel(apiKey, models, index, voiceName, systemInstruction, toolsJson, includeTools = includeTools, includeVadPadding = false, includeThinkingZero = false)
                } else if (!didCompleteSetup && includeTools && (code == 1007 || reason.contains("tool", true) || reason.contains("function", true))) {
                    connectToLiveModel(apiKey, models, index, voiceName, systemInstruction, toolsJson, includeTools = false, includeVadPadding = false, includeThinkingZero = false)
                } else if (!didCompleteSetup && index + 1 < models.size) {
                    connectToLiveModel(apiKey, models, index + 1, voiceName, systemInstruction, toolsJson, includeTools = true, includeVadPadding = true, includeThinkingZero = true)
                } else {
                    stopInternal(notifyClosed = true)
                }
            }
        })
        webSocket = ws
    }

    private fun handleServerJson(raw: String, onSetupComplete: () -> Unit) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (root.has("setupComplete")) {
            onSetupComplete()
            return
        }

        // Handle real-time bidirectional tool calling (full Android phone control!)
        root.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { arr ->
            val calls = mutableListOf<LiveToolCall>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val argsMap = mutableMapOf<String, String>()
                val argsObj = obj.optJSONObject("args")
                if (argsObj != null) {
                    val keys = argsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        argsMap[k] = argsObj.opt(k)?.toString().orEmpty()
                    }
                }
                calls.add(LiveToolCall(id = id, name = name, args = argsMap))
            }
            if (calls.isNotEmpty()) {
                Log.i(TAG, "Gemini Live requested tool calls: ${calls.map { it.name }}")
                listener?.onToolCall(calls)
            }
            return
        }

        val serverContent = root.optJSONObject("serverContent") ?: return

        if (serverContent.optBoolean("interrupted", false)) {
            suppressStaleModelAudio.set(false)
            flushPlayback()
            modelTurnBuffer.setLength(0)
        }

        serverContent.optJSONObject("inputTranscription")?.optString("text", "")?.takeIf { it.isNotEmpty() }?.let { chunk ->
            // User's new speech is actively recognized by the server -> ready for the brand-new reply!
            suppressStaleModelAudio.set(false)
            userTurnBuffer.append(chunk)
            val txt = userTurnBuffer.toString().trim()
            if (txt.isNotEmpty()) {
                _liveCaption.value = txt
                listener?.onUserTranscriptUpdate(txt)
            }
        }

        serverContent.optJSONObject("outputTranscription")?.optString("text", "")?.takeIf { it.isNotEmpty() }?.let { chunk ->
            if (!shouldDropStaleAudio()) {
                modelTurnBuffer.append(chunk)
                val txt = modelTurnBuffer.toString().trim()
                if (txt.isNotEmpty()) {
                    _liveCaption.value = txt
                    listener?.onAssistantTranscriptUpdate(txt)
                }
            }
        }

        val parts = serverContent.optJSONObject("modelTurn")?.optJSONArray("parts")
        if (parts != null) {
            if (shouldDropStaleAudio()) {
                // Skip trailing audio packets from the turn the user just interrupted!
            } else {
                for (i in 0 until parts.length()) {
                    val p = parts.optJSONObject(i) ?: continue
                    val inline = p.optJSONObject("inlineData") ?: continue
                    val mime = inline.optString("mimeType", "")
                    if (mime.startsWith("audio/pcm", ignoreCase = true) || mime.isEmpty()) {
                        val b64 = inline.optString("data", "")
                        if (b64.isNotBlank()) {
                            val pcm = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                            if (pcm != null && pcm.isNotEmpty()) {
                                serverTurnComplete.set(false)
                                lastPlaybackByteTimeMs = System.currentTimeMillis()
                                if (!_isSpeaking.value) {
                                    speakingStartedAtMs = System.currentTimeMillis()
                                    _isSpeaking.value = true
                                    listener?.onAssistantSpeakingChanged(true)
                                }
                                pcmOutQueue.offer(pcm)
                            }
                        }
                    }
                }
            }
        }

        if (serverContent.optBoolean("turnComplete", false)) {
            val wasSuppressed = suppressStaleModelAudio.getAndSet(false)
            serverTurnComplete.set(true)
            val uTxt = userTurnBuffer.toString().trim()
            val aTxt = if (wasSuppressed) "" else modelTurnBuffer.toString().trim()
            userTurnBuffer.setLength(0)
            modelTurnBuffer.setLength(0)
            if (uTxt.isNotEmpty() || aTxt.isNotEmpty()) {
                listener?.onTurnComplete(uTxt, aTxt)
            }
        }
    }

    private fun shouldDropStaleAudio(): Boolean {
        if (!suppressStaleModelAudio.get()) return false
        val elapsed = System.currentTimeMillis() - bargeInTriggeredAtMs
        if (elapsed > 140L) {
            // Enough time passed for the server to switch to the user's new turn.
            suppressStaleModelAudio.set(false)
            return false
        }
        return true
    }

    fun sendToolResponses(responses: List<LiveToolResponse>) {
        val ws = webSocket ?: return
        if (!setupComplete.get() || responses.isEmpty()) return
        val arr = JSONArray()
        responses.forEach { r ->
            arr.put(JSONObject().apply {
                if (r.id.isNotBlank()) put("id", r.id)
                put("name", r.name)
                put("response", JSONObject().apply {
                    put("result", r.result)
                })
            })
        }
        val payload = JSONObject().apply {
            put("toolResponse", JSONObject().apply {
                put("functionResponses", arr)
            })
        }
        ws.send(payload.toString())
    }

    @SuppressLint("MissingPermission")
    private fun startMicPipeline() {
        micJob?.cancel()
        micJob = scope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            val minBuf = AudioRecord.getMinBufferSize(
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(MIC_CHUNK_BYTES * 2)

            val bufferSize = minBuf.coerceAtLeast(MIC_CHUNK_BYTES * 6)
            var sourceIndex = 0
            val initialRecord = createAudioRecordWithFallback(bufferSize, sourceIndex)
            if (initialRecord == null) {
                listener?.onFallbackNeeded("Microphone initialization failed.")
                return@launch
            }
            var record: AudioRecord = initialRecord

            fun attachAudioEffects(target: AudioRecord) {
                runCatching { aec?.release() }
                runCatching { ns?.release() }
                aec = null
                ns = null
                hasHardwareAec = false
                runCatching {
                    if (AcousticEchoCanceler.isAvailable()) {
                        aec = AcousticEchoCanceler.create(target.audioSessionId)?.apply { enabled = true }
                        hasHardwareAec = aec?.enabled == true
                    }
                }
                runCatching {
                    if (NoiseSuppressor.isAvailable()) {
                        ns = NoiseSuppressor.create(target.audioSessionId)?.apply { enabled = true }
                    }
                }
            }

            audioRecord = record
            attachAudioEffects(record)
            Log.i(TAG, "Gemini Live mic ready (40ms 16kHz PCM, srcIdx=$sourceIndex, hardwareAEC=$hasHardwareAec)")

            val buffer = ByteArray(MIC_CHUNK_BYTES)
            val preBargeInRing = ArrayDeque<ByteArray>(5) // Keep last ~200ms so genuine barge-in keeps opening syllable
            var consecutiveZeroReads = 0
            var consecutiveBargeInFrames = 0
            var recoveryAttempted = false
            try {
                record.startRecording()
                while (isActive && !closing.get()) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read <= 0) continue

                    var sumSq = 0.0
                    var peakAbs = 0
                    val sampleCount = read / 2
                    for (i in 0 until sampleCount) {
                        val lo = buffer[i * 2].toInt() and 0xFF
                        val hi = buffer[i * 2 + 1].toInt()
                        val sample = (hi shl 8) or lo
                        val absVal = if (sample < 0) -sample else sample
                        if (absVal > peakAbs) peakAbs = absVal
                        sumSq += (sample.toDouble() * sample.toDouble())
                    }
                    val rms = if (sampleCount > 0) sqrt(sumSq / sampleCount) else 0.0
                    _rmsLevel.value = ((rms - 60.0) / 2800.0).toFloat().coerceIn(0.04f, 1f)

                    // Recover automatically if an OEM silences/zeros AudioRecord after app switch
                    if (peakAbs == 0) {
                        consecutiveZeroReads++
                        if (consecutiveZeroReads >= 55 && !recoveryAttempted) { // ~1.1s of pure digital zeros
                            recoveryAttempted = true
                            consecutiveZeroReads = 0
                            sourceIndex = (sourceIndex + 1) % 3
                            Log.w(TAG, "Detected silenced mic stream; switching AudioSource index to $sourceIndex")
                            val replacement = createAudioRecordWithFallback(bufferSize, sourceIndex)
                            if (replacement != null) {
                                val old = record
                                runCatching {
                                    old.stop()
                                    old.release()
                                }
                                record = replacement
                                audioRecord = replacement
                                attachAudioEffects(replacement)
                                runCatching { replacement.startRecording() }
                                continue
                            }
                        }
                    } else {
                        consecutiveZeroReads = 0
                    }

                    val chunk = if (read == buffer.size) buffer.copyOf() else buffer.copyOf(read)

                    // Before setupComplete finishes, keep the latest 200ms (10 frames) so opening syllables are never dropped!
                    val ws = readyWs
                    if (ws == null || !setupComplete.get()) {
                        preSetupQueue.offer(chunk)
                        while (preSetupQueue.size > 10) preSetupQueue.poll()
                        continue
                    }

                    // Flush any buffered opening syllables immediately once the WebSocket is ready!
                    while (true) {
                        val queued = preSetupQueue.poll() ?: break
                        val qB64 = Base64.encodeToString(queued, Base64.NO_WRAP)
                        val qMsg = """{"realtimeInput":{"mediaChunks":[{"mimeType":"audio/pcm;rate=16000","data":"$qB64"}]}}"""
                        if (!ws.send(qMsg)) break
                    }

                    // Reliable BARGE-IN with strong echo rejection so speaker playback NEVER chops up its own reply!
                    if (_isSpeaking.value) {
                        val speakingElapsed = System.currentTimeMillis() - speakingStartedAtMs
                        preBargeInRing.addLast(chunk)
                        if (preBargeInRing.size > 5) preBargeInRing.removeFirst()

                        val bargeInThreshold = if (hasHardwareAec) 850.0 else 1850.0
                        val neededFrames = if (hasHardwareAec) 3 else 4 // ~60-80ms sustained voice for instant interruption
                        if (speakingElapsed > 180L && rms >= bargeInThreshold) {
                            consecutiveBargeInFrames++
                            if (consecutiveBargeInFrames >= neededFrames) {
                                consecutiveBargeInFrames = 0
                                bargeInTriggeredAtMs = System.currentTimeMillis()
                                suppressStaleModelAudio.set(true)
                                modelTurnBuffer.setLength(0)
                                flushPlayback()
                                Log.i(TAG, "Confirmed barge-in (rms=${rms.toInt()}, hwAec=$hasHardwareAec) — listening immediately!")
                                while (preBargeInRing.isNotEmpty()) {
                                    val pre = preBargeInRing.removeFirst()
                                    val preB64 = Base64.encodeToString(pre, Base64.NO_WRAP)
                                    val preMsg = """{"realtimeInput":{"mediaChunks":[{"mimeType":"audio/pcm;rate=16000","data":"$preB64"}]}}"""
                                    ws.send(preMsg)
                                }
                                continue
                            }
                        } else {
                            consecutiveBargeInFrames = 0
                        }

                        // Gate echo aggressively while speaking so Gemini's server VAD does NOT self-interrupt mid-reply!
                        val uplinkEchoFloor = if (hasHardwareAec) 650.0 else 1600.0
                        if (rms < uplinkEchoFloor) {
                            continue
                        }
                    } else {
                        consecutiveBargeInFrames = 0
                        preBargeInRing.clear()
                    }

                    val b64 = Base64.encodeToString(chunk, Base64.NO_WRAP)
                    val msg = """{"realtimeInput":{"mediaChunks":[{"mimeType":"audio/pcm;rate=16000","data":"$b64"}]}}"""
                    val sent = ws.send(msg)
                    if (!sent) break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!closing.get()) {
                    Log.w(TAG, "Mic loop ended: ${e.message}")
                }
            } finally {
                releaseMic()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecordWithFallback(bufferSize: Int, startIndex: Int = 0): AudioRecord? {
        // VOICE_RECOGNITION stays out of quiet earpiece call mode so replies blast at 100% loudspeaker volume!
        // We still attach hardware AcousticEchoCanceler & NoiseSuppressor directly to the audio session below.
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION
        )
        for (offset in sources.indices) {
            val src = sources[(startIndex + offset) % sources.size]
            val candidate = runCatching {
                AudioRecord(
                    src,
                    INPUT_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            runCatching { candidate?.release() }
        }
        return null
    }

    private fun startPlaybackThread() {
        playerJob?.cancel()
        playerJob = scope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            val minBuf = AudioTrack.getMinBufferSize(
                OUTPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            // Low-latency ring buffer (~100ms at 24kHz 16-bit mono) so Gemini's first syllable plays immediately
            val smoothBufSize = (minBuf * 2).coerceAtLeast(4800)

            val trackBuilder = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(smoothBufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            val track = trackBuilder.build()
            runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
            audioTrack = track
            try {
                track.play()
                while (isActive && !closing.get()) {
                    if (flushRequested.getAndSet(false)) {
                        pcmOutQueue.clear()
                        runCatching {
                            track.pause()
                            track.flush()
                            if (!closing.get()) track.play()
                        }
                        continue
                    }
                    val pcm = pcmOutQueue.poll(4, TimeUnit.MILLISECONDS)
                    if (pcm != null) {
                        if (flushRequested.get()) continue
                        lastPlaybackByteTimeMs = System.currentTimeMillis()
                        val boosted = boostPcmGain(pcm, 1.30f)
                        track.write(boosted, 0, boosted.size)
                    } else if (_isSpeaking.value) {
                        val elapsed = System.currentTimeMillis() - lastPlaybackByteTimeMs
                        val readyToReopen = (serverTurnComplete.get() && elapsed > 80L) || elapsed > 700L
                        if (readyToReopen) {
                            serverTurnComplete.set(false)
                            _isSpeaking.value = false
                            listener?.onAssistantSpeakingChanged(false)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                    track.release()
                }
                if (audioTrack === track) audioTrack = null
            }
        }
    }

    private fun boostPcmGain(pcm: ByteArray, gain: Float): ByteArray {
        val out = ByteArray(pcm.size)
        var i = 0
        while (i + 1 < pcm.size) {
            val lo = pcm[i].toInt() and 0xFF
            val hi = pcm[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toInt()
            val amplified = (sample * gain).toInt().coerceIn(-32768, 32767)
            out[i] = (amplified and 0xFF).toByte()
            out[i + 1] = ((amplified shr 8) and 0xFF).toByte()
            i += 2
        }
        return out
    }

    private fun flushPlayback() {
        pcmOutQueue.clear()
        flushRequested.set(true)
        serverTurnComplete.set(false)
        if (_isSpeaking.value) {
            _isSpeaking.value = false
            listener?.onAssistantSpeakingChanged(false)
        }
    }

    fun sendTextMessage(text: String) {
        val ws = webSocket ?: return
        if (!setupComplete.get()) return
        val payload = JSONObject().apply {
            put("clientContent", JSONObject().apply {
                put("turns", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", text) })
                        })
                    })
                })
                put("turnComplete", true)
            })
        }
        ws.send(payload.toString())
    }

    fun sendVideoFrame(jpegBytes: ByteArray): Boolean {
        val ws = readyWs ?: return false
        if (!setupComplete.get() || jpegBytes.isEmpty()) return false
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val msg = """{"realtimeInput":{"mediaChunks":[{"mimeType":"image/jpeg","data":"$b64"}]}}"""
        return runCatching { ws.send(msg) }.getOrDefault(false)
    }

    fun interruptPlayback() {
        flushPlayback()
    }

    private fun releaseMic() {
        runCatching { aec?.release() }
        aec = null
        runCatching { ns?.release() }
        ns = null
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        _rmsLevel.value = 0f
    }

    private fun stopInternal(notifyClosed: Boolean) {
        closing.set(true)
        setupComplete.set(false)
        readyWs = null
        preSetupQueue.clear()
        connectJob?.cancel()
        connectJob = null
        micJob?.cancel()
        micJob = null
        playerJob?.cancel()
        playerJob = null
        pcmOutQueue.clear()
        val ws = webSocket
        webSocket = null
        runCatching { ws?.close(1000, "User stopped") }
        releaseMic()
        val tr = audioTrack
        audioTrack = null
        if (tr != null) {
            runCatching {
                tr.pause()
                tr.flush()
                tr.stop()
                tr.release()
            }
        }
        _isSpeaking.value = false
        _isActive.value = false
        _rmsLevel.value = 0f
        _liveCaption.value = ""
        if (notifyClosed) {
            listener?.onSessionClosed()
        }
    }

    fun stop() {
        stopInternal(notifyClosed = false)
    }

    fun release() {
        stopInternal(notifyClosed = false)
        okHttp.dispatcher.executorService.shutdown()
    }
}

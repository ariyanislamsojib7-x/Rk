package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "GeminiTtsPlayer"
private const val DEFAULT_SAMPLE_RATE = 24000
private const val GEMINI_FLASH_TTS_MODEL = "gemini-2.5-flash-preview-tts"
private const val GEMINI_PRO_TTS_MODEL = "gemini-2.5-pro-preview-tts"

/**
 * Ultra-fast direct Gemini REST TTS client (no Firebase / no App Check).
 * - Strictly enforces Google Gemini's real human female voices (Aoede, Kore, Zephyr, Leda, Despina, Callirrhoe).
 * - Uses sentence pipelining: synthesizes and begins playing Chunk 1 immediately while Chunk 2
 *   synthesizes concurrently in the background, dramatically reducing time-to-first-audio.
 * - Remembers the fastest working TTS model and skips models that return 404/unsupported.
 */
class GeminiTtsPlayer {

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var cancelled = false

    @Volatile
    private var cachedWorkingModel: String? = null

    @Volatile
    var lastError: String? = null
        private set

    private val unavailableModels: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    private var activeJob: Job? = null

    suspend fun synthesizeAndPlay(
        apiKey: String,
        text: String,
        voiceName: String,
        ttsModelId: String = "",
        onStart: () -> Unit = {},
        onComplete: () -> Unit = {}
    ): Boolean {
        val cleanKey = apiKey.trim()
        val spokenText = cleanForSpeech(text)
        if (cleanKey.isBlank() || spokenText.isBlank()) {
            lastError = "Missing API key or empty speech text."
            return false
        }
        val safeVoice = com.example.data.sanitizeFemaleGeminiVoice(voiceName)
        stop()
        cancelled = false
        lastError = null

        val cleanConfigured = ttsModelId.trim().removePrefix("models/")
        // Always prioritize fast Flash TTS models first so voice begins immediately!
        val candidateModels = buildList {
            cachedWorkingModel?.let { add(it) }
            if (cleanConfigured.isNotBlank() && cleanConfigured.contains("flash", ignoreCase = true)) {
                add(cleanConfigured)
            }
            add(GEMINI_FLASH_TTS_MODEL)
            if (cleanConfigured.isNotBlank() && !cleanConfigured.contains("flash", ignoreCase = true)) {
                add(cleanConfigured)
            }
            add(GEMINI_PRO_TTS_MODEL)
        }.distinct().filter { it !in unavailableModels || it == GEMINI_FLASH_TTS_MODEL }

        val chunks = splitIntoSpeechChunks(spokenText)
        if (chunks.isEmpty()) return false

        return try {
            coroutineScope {
                var started = false
                var playedAny = false
                var nextDeferred = async(Dispatchers.IO) {
                    fetchAudioWithFallback(cleanKey, candidateModels, chunks[0], safeVoice)
                }

                for (i in chunks.indices) {
                    if (cancelled) {
                        nextDeferred.cancel()
                        break
                    }
                    val audioPair = nextDeferred.await()
                    // Kick off synthesis for the next chunk BEFORE blocking on AudioTrack playback
                    if (i + 1 < chunks.size && !cancelled) {
                        val nextText = chunks[i + 1]
                        nextDeferred = async(Dispatchers.IO) {
                            fetchAudioWithFallback(cleanKey, candidateModels, nextText, safeVoice)
                        }
                    }

                    if (audioPair == null) {
                        if (i == 0) {
                            // First chunk failed completely
                            break
                        } else {
                            continue
                        }
                    }

                    val (rawBytes, mimeType) = audioPair
                    val pcmInfo = extractPcm(rawBytes, mimeType)
                    if (pcmInfo.pcmBytes.isEmpty()) continue

                    if (!started) {
                        started = true
                        onStart()
                    }
                    playedAny = true
                    withContext(Dispatchers.IO) {
                        playPcm(pcmInfo.pcmBytes, pcmInfo.sampleRateHz)
                    }
                }

                if (!cancelled && playedAny) {
                    onComplete()
                }
                playedAny
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = e.localizedMessage ?: e.javaClass.simpleName
            Log.w(TAG, "Gemini REST TTS failed (${e.javaClass.simpleName}: $lastError)")
            false
        }
    }

    private fun fetchAudioWithFallback(
        apiKey: String,
        candidateModels: List<String>,
        text: String,
        voiceName: String
    ): Pair<ByteArray, String>? {
        val orderedModels = buildList {
            cachedWorkingModel?.let { add(it) }
            addAll(candidateModels)
        }.distinct()

        for (model in orderedModels) {
            if (cancelled) return null
            val res = requestGeminiAudio(apiKey, model, text, voiceName)
            if (res != null) {
                cachedWorkingModel = model
                return res
            }
        }
        return null
    }

    private fun requestGeminiAudio(
        apiKey: String,
        modelId: String,
        text: String,
        voiceName: String
    ): Pair<ByteArray, String>? {
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$encodedKey"
        val body = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", text) })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().apply { put("AUDIO") })
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voiceName)
                        })
                    })
                })
            })
        }
        val payloadBytes = body.toString().toByteArray(Charsets.UTF_8)

        for (attempt in 1..2) {
            if (cancelled) return null
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3_000
                readTimeout = 6_500
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Connection", "keep-alive")
            }
            try {
                conn.outputStream.use { it.write(payloadBytes) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val errBody = runCatching {
                        conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull().orEmpty()
                    lastError = "HTTP $code on $modelId"
                    Log.w(TAG, "Gemini TTS ($modelId/$voiceName) HTTP $code: ${errBody.take(220)}")
                    if (code == 404 || (code == 400 && errBody.contains("not found", true))) {
                        unavailableModels.add(modelId)
                        return null
                    }
                    if (code == 400 || code == 401 || code == 403 || code == 429) {
                        return null
                    }
                    // Transient 5xx: retry once
                    continue
                }
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val partsArr = JSONObject(raw)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                if (partsArr != null) {
                    // Scan all parts so a preceding text/thought part never hides the audio inlineData
                    for (idx in 0 until partsArr.length()) {
                        val inline = partsArr.optJSONObject(idx)?.optJSONObject("inlineData") ?: continue
                        val b64 = inline.optString("data", "")
                        if (b64.isNotBlank()) {
                            val mime = inline.optString("mimeType", "audio/L16;rate=24000")
                            return Base64.decode(b64, Base64.DEFAULT) to mime
                        }
                    }
                }
                lastError = "No audio data returned by $modelId."
                Log.w(TAG, "Gemini TTS ($modelId/$voiceName) returned 200 with no inlineData audio.")
                return null
            } catch (e: java.net.SocketTimeoutException) {
                lastError = "Timeout on $modelId"
                Log.w(TAG, "Gemini TTS timeout on $modelId (attempt $attempt)")
                if (attempt == 2) return null
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: e.javaClass.simpleName
                Log.w(TAG, "Gemini TTS error on $modelId: $lastError")
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun cleanForSpeech(raw: String): String {
        return raw
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("[*_`#~>•✓↗⚠✕]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Splits text into short natural sentences so Chunk 1 synthesizes and plays in ~0.7s
     * while later chunks synthesize concurrently in the background.
     */
    private fun splitIntoSpeechChunks(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.length <= 90) return listOf(trimmed)

        val rawSentences = trimmed.split(Regex("(?<=[।.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (rawSentences.size <= 1) {
            return listOf(trimmed.take(260))
        }

        val chunks = mutableListOf<String>()
        var current = ""
        for (sentence in rawSentences) {
            if (current.isEmpty()) {
                current = sentence
            } else if (chunks.isEmpty() && current.length >= 12) {
                // Keep Chunk 1 super short so first spoken sound starts almost instantaneously
                chunks.add(current)
                current = sentence
            } else if (current.length + sentence.length + 1 <= 160) {
                current = "$current $sentence"
            } else {
                chunks.add(current)
                current = sentence
            }
            if (chunks.size >= 3) break
        }
        if (current.isNotEmpty() && chunks.size < 4) {
            chunks.add(current)
        }
        return chunks
    }

    private fun playPcm(pcmBytes: ByteArray, sampleRateHz: Int) {
        if (cancelled) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val smoothBuf = (minBuf * 2).coerceAtLeast(4800)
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
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(smoothBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        val track = trackBuilder.build()
        runCatching { track.setVolume(AudioTrack.getMaxVolume()) }

        val boosted = ByteArray(pcmBytes.size)
        var idx = 0
        while (idx + 1 < pcmBytes.size) {
            val lo = pcmBytes[idx].toInt() and 0xFF
            val hi = pcmBytes[idx + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toInt()
            val amp = (sample * 1.25f).toInt().coerceIn(-32768, 32767)
            boosted[idx] = (amp and 0xFF).toByte()
            boosted[idx + 1] = ((amp shr 8) and 0xFF).toByte()
            idx += 2
        }

        activeTrack = track
        try {
            track.play()
            var offset = 0
            val chunkSize = 2048
            while (!cancelled && offset < boosted.size) {
                val count = (boosted.size - offset).coerceAtMost(chunkSize)
                val written = track.write(boosted, offset, count)
                if (written <= 0) break
                offset += written
            }
        } finally {
            if (cancelled) {
                runCatching { track.pause() }
                runCatching { track.flush() }
            }
            runCatching { track.stop() }
            runCatching { track.release() }
            if (activeTrack === track) activeTrack = null
        }
    }

    fun stop() {
        cancelled = true
        activeJob?.cancel()
        activeJob = null
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private data class PcmAudio(val pcmBytes: ByteArray, val sampleRateHz: Int)

    private fun extractPcm(bytes: ByteArray, mimeType: String): PcmAudio {
        val mimeRate = Regex("rate=(\\d+)").find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val isWav = bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        if (isWav) {
            val wavRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
                .takeIf { it in 8000..48000 } ?: DEFAULT_SAMPLE_RATE
            val pcm = bytes.copyOfRange(44, bytes.size)
            return PcmAudio(pcm, wavRate)
        }
        return PcmAudio(bytes, mimeRate?.takeIf { it in 8000..48000 } ?: DEFAULT_SAMPLE_RATE)
    }
}

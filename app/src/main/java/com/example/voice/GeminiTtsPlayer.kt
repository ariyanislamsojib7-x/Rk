package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "GeminiTtsPlayer"
private const val DEFAULT_SAMPLE_RATE = 24000
private const val GEMINI_TTS_MODEL = "gemini-2.5-flash-preview-tts"

/**
 * Direct Gemini REST TTS client (no Firebase / no App Check).
 * Uses the user's own Gemini API key to synthesize natural human female speech
 * (Leda, Aoede, Kore, Zephyr, Despina, Callirrhoe).
 */
class GeminiTtsPlayer {

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var cancelled = false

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
        if (cleanKey.isBlank() || text.isBlank()) return false
        val safeVoice = com.example.data.sanitizeFemaleGeminiVoice(voiceName)
        stop()
        cancelled = false

        val candidateModels = (listOf(
            ttsModelId.trim().removePrefix("models/").ifBlank { GEMINI_TTS_MODEL },
            GEMINI_TTS_MODEL,
            "gemini-2.5-pro-preview-tts"
        )).filter { it.isNotBlank() }.distinct()

        return try {
            val audioPair = withContext(Dispatchers.IO) {
                var result: Pair<ByteArray, String>? = null
                for (model in candidateModels) {
                    if (cancelled) break
                    result = requestGeminiAudio(cleanKey, model, text, safeVoice)
                    if (result != null) break
                }
                result
            }

            if (cancelled || audioPair == null) {
                if (!cancelled) {
                    Log.w(TAG, "Gemini REST TTS returned empty audio; falling back.")
                }
                return false
            }

            val (rawBytes, mimeType) = audioPair
            val pcmInfo = extractPcm(rawBytes, mimeType)
            if (pcmInfo.pcmBytes.isEmpty()) return false

            onStart()
            withContext(Dispatchers.IO) {
                playPcm(pcmInfo.pcmBytes, pcmInfo.sampleRateHz)
            }
            if (!cancelled) {
                onComplete()
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini REST TTS failed (${e.javaClass.simpleName}: ${e.localizedMessage})")
            false
        }
    }

    private fun requestGeminiAudio(apiKey: String, modelId: String, text: String, voiceName: String): Pair<ByteArray, String>? {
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
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 6_000
            readTimeout = 12_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = runCatching { conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } }.getOrNull().orEmpty()
                Log.w(TAG, "Gemini TTS ($modelId/$voiceName) HTTP $code: ${errBody.take(180)}")
                return null
            }
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val inline = JSONObject(raw)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optJSONObject("inlineData") ?: return null
            val b64 = inline.optString("data", "")
            val mime = inline.optString("mimeType", "audio/L16;rate=24000")
            if (b64.isBlank()) return null
            Base64.decode(b64, Base64.DEFAULT) to mime
        } finally {
            conn.disconnect()
        }
    }

    private fun playPcm(pcmBytes: ByteArray, sampleRateHz: Int) {
        if (cancelled) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val trackBuilder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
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
            .setBufferSizeInBytes(minBuf.coerceAtLeast(pcmBytes.size.coerceAtMost(minBuf * 4)))
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        val track = trackBuilder.build()

        activeTrack = track
        try {
            track.play()
            var offset = 0
            val chunkSize = 2048
            while (!cancelled && offset < pcmBytes.size) {
                val count = (pcmBytes.size - offset).coerceAtMost(chunkSize)
                val written = track.write(pcmBytes, offset, count)
                if (written <= 0) break
                offset += written
            }
        } finally {
            runCatching { track.pause() }
            runCatching { track.flush() }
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

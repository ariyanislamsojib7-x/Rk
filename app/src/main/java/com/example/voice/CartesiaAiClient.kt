package com.example.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class CartesiaVerifyResult(
    val ok: Boolean,
    val voiceId: String = "",
    val voiceName: String = "",
    val language: String = "",
    val description: String = "",
    val errorMessage: String? = null
)

data class CartesiaBalanceResult(
    val ok: Boolean,
    val remainingCredits: Long = -1L,
    val remainingAgentCents: Long = -1L,
    val asOf: String = "",
    val requiresAdminKey: Boolean = false,
    val errorMessage: String? = null
)

data class CartesiaSynthesisOutput(
    val file: File,
    val charCount: Int,
    val estimatedCredits: Long
)

/**
 * Real Cartesia AI REST client (works on both Free & Paid Cartesia plans).
 *
 * - Verification hits `GET https://api.cartesia.ai/voices/{id}` with real auth headers
 *   (`Authorization: Bearer <key>` with `X-API-Key` fallback for older key formats).
 * - Speech synthesis hits `POST https://api.cartesia.ai/tts/bytes` using Sonic 3.6
 *   (with clean fallback to `sonic-3` / `sonic-2` if a plan doesn't support `sonic-3.6`),
 *   saving a standard 44.1 kHz PCM WAV file.
 *
 * Note: Cartesia sunset its direct audio-to-audio `/voice-changer/bytes` endpoint on
 * August 20, 2026; callers transcribe recorded speech first and synthesize through `/tts/bytes`.
 */
object CartesiaAiClient {

    private const val BASE_URL = "https://api.cartesia.ai"
    private const val CARTESIA_VERSION = "2026-08-14"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val MODEL_CANDIDATES = listOf("sonic-3.6", "sonic-3.5", "sonic-3", "sonic-2")

    private data class WinningCombo(
        val modelId: String,
        val container: String,
        val encoding: String,
        val targetExt: String,
        val useObjectVoice: Boolean,
        val useXApiKey: Boolean
    )

    @Volatile
    private var cachedCombo: WinningCombo? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun verifyVoice(apiKey: String, voiceId: String): CartesiaVerifyResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanVoice = voiceId.trim()
        if (cleanKey.isBlank()) {
            return@withContext CartesiaVerifyResult(false, errorMessage = "Enter your Cartesia AI API key.")
        }
        if (cleanVoice.isBlank()) {
            return@withContext CartesiaVerifyResult(false, errorMessage = "Enter a Cartesia AI Voice ID.")
        }

        // Try Bearer first (current standard), then X-API-Key fallback if auth rejected.
        var lastCode = 0
        var lastBody = ""
        for (useXApiKey in listOf(false, true)) {
            val req = Request.Builder()
                .url("$BASE_URL/voices/$cleanVoice")
                .get()
                .header("Cartesia-Version", CARTESIA_VERSION)
                .apply {
                    if (useXApiKey) header("X-API-Key", cleanKey)
                    else header("Authorization", "Bearer $cleanKey")
                }
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    lastCode = resp.code
                    lastBody = body
                    if (resp.isSuccessful) {
                        val json = runCatching { JSONObject(body) }.getOrNull()
                        val name = json?.optString("name").orEmpty().ifBlank { "Cartesia Voice" }
                        val lang = json?.optString("language").orEmpty()
                        val desc = json?.optString("description").orEmpty()
                        return@withContext CartesiaVerifyResult(
                            ok = true,
                            voiceId = cleanVoice,
                            voiceName = name,
                            language = lang,
                            description = desc
                        )
                    }
                    if (resp.code == 404) {
                        return@withContext CartesiaVerifyResult(
                            ok = false,
                            errorMessage = "Voice ID not found on Cartesia (HTTP 404). Check the Voice ID."
                        )
                    }
                    if (resp.code != 401 && resp.code != 403) {
                        return@withContext CartesiaVerifyResult(
                            ok = false,
                            errorMessage = formatHttpError(resp.code, body)
                        )
                    }
                }
            } catch (e: Exception) {
                return@withContext CartesiaVerifyResult(
                    ok = false,
                    errorMessage = "Connection failed: ${e.localizedMessage ?: "Check internet"}"
                )
            }
        }

        CartesiaVerifyResult(
            ok = false,
            errorMessage = if (lastCode == 401 || lastCode == 403) {
                "Invalid Cartesia API key (HTTP $lastCode). Verify your key in Cartesia dashboard."
            } else {
                formatHttpError(lastCode, lastBody)
            }
        )
    }

    /**
     * Estimates credits deducted by Cartesia Sonic TTS (~1 credit per character).
     */
    fun estimateCreditsForText(transcript: String): Long =
        transcript.trim().length.toLong().coerceAtLeast(1L)

    /**
     * Fetches the real live credit balance from `GET https://api.cartesia.ai/balance`.
     * Note: Cartesia requires an Admin API Key (`sk_car_admin_...`) for `/balance`.
     */
    suspend fun fetchBalance(key: String): CartesiaBalanceResult = withContext(Dispatchers.IO) {
        val cleanKey = key.trim()
        if (cleanKey.isBlank()) {
            return@withContext CartesiaBalanceResult(ok = false, errorMessage = "No API key provided.")
        }

        var lastCode = 0
        var lastBody = ""
        for (useXApiKey in listOf(false, true)) {
            val req = Request.Builder()
                .url("$BASE_URL/balance")
                .get()
                .header("Cartesia-Version", CARTESIA_VERSION)
                .apply {
                    if (useXApiKey) header("X-API-Key", cleanKey)
                    else header("Authorization", "Bearer $cleanKey")
                }
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    lastCode = resp.code
                    lastBody = body
                    if (resp.isSuccessful) {
                        val json = runCatching { JSONObject(body) }.getOrNull()
                        val remaining = json?.optLong("remaining_credits", -1L) ?: -1L
                        val agentCents = json?.optLong("remaining_agent_cents", -1L) ?: -1L
                        val asOf = json?.optString("as_of").orEmpty()
                        return@withContext CartesiaBalanceResult(
                            ok = remaining >= 0L,
                            remainingCredits = remaining,
                            remainingAgentCents = agentCents,
                            asOf = asOf,
                            errorMessage = if (remaining < 0L) "Balance field missing in response." else null
                        )
                    }
                    if (resp.code != 401 && resp.code != 403) {
                        return@withContext CartesiaBalanceResult(
                            ok = false,
                            errorMessage = formatHttpError(resp.code, body)
                        )
                    }
                }
            } catch (e: Exception) {
                return@withContext CartesiaBalanceResult(
                    ok = false,
                    errorMessage = "Network error: ${e.localizedMessage ?: "Check internet"}"
                )
            }
        }

        val needsAdmin = (lastCode == 401 || lastCode == 403) && !cleanKey.startsWith("sk_car_admin_")
        CartesiaBalanceResult(
            ok = false,
            requiresAdminKey = needsAdmin,
            errorMessage = if (needsAdmin) {
                "Live /balance needs a Cartesia Admin API Key (sk_car_admin_...). Standard keys track ~1 credit/char locally."
            } else {
                formatHttpError(lastCode, lastBody)
            }
        )
    }

    suspend fun synthesizeToWav(
        apiKey: String,
        voiceId: String,
        transcript: String,
        outputFile: File,
        languageHint: String? = null
    ): Result<File> = synthesizeWithUsage(apiKey, voiceId, transcript, outputFile, languageHint).map { it.file }

    suspend fun synthesizeWithUsage(
        apiKey: String,
        voiceId: String,
        transcript: String,
        outputFile: File,
        languageHint: String? = null
    ): Result<CartesiaSynthesisOutput> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanVoice = voiceId.trim()
        val cleanText = transcript.trim()
        if (cleanKey.isBlank() || cleanVoice.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Cartesia AI is not configured."))
        }
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No speech text found to convert."))
        }

        val resolvedLang = languageHint?.takeIf { it.isNotBlank() } ?: detectLanguageCode(cleanText)
        val formatCandidates = listOf(
            Triple("wav", "pcm_s16le", "wav"),
            Triple("raw", "pcm_s16le", "wav"),
            Triple("mp3", "", "mp3")
        )
        var lastError = "Cartesia synthesis failed."

        val defaultCombos = buildList {
            for (modelId in MODEL_CANDIDATES) {
                for ((container, encoding, targetExt) in formatCandidates) {
                    for (useObjectVoice in listOf(true, false)) {
                        for (useXApiKey in listOf(false, true)) {
                            add(WinningCombo(modelId, container, encoding, targetExt, useObjectVoice, useXApiKey))
                        }
                    }
                }
            }
        }
        val orderedCombos = buildList {
            cachedCombo?.let { add(it) }
            addAll(defaultCombos.filterNot { it == cachedCombo })
        }

        for (combo in orderedCombos) {
            val payload = JSONObject().apply {
                put("model_id", combo.modelId)
                put("transcript", cleanText)
                if (combo.useObjectVoice) {
                    put("voice", JSONObject().apply {
                        put("mode", "id")
                        put("id", cleanVoice)
                    })
                } else {
                    put("voice", cleanVoice)
                }
                put("output_format", JSONObject().apply {
                    put("container", combo.container)
                    if (combo.encoding.isNotBlank()) put("encoding", combo.encoding)
                    put("sample_rate", 44100)
                    if (combo.container == "mp3") put("bit_rate", 128000)
                })
                if (!resolvedLang.isNullOrBlank()) {
                    put("language", resolvedLang)
                }
            }.toString()

            val req = Request.Builder()
                .url("$BASE_URL/tts/bytes")
                .post(payload.toRequestBody(JSON_MEDIA))
                .header("Cartesia-Version", CARTESIA_VERSION)
                .header("Content-Type", "application/json")
                .apply {
                    if (combo.useXApiKey) header("X-API-Key", cleanKey)
                    else header("Authorization", "Bearer $cleanKey")
                }
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.size > 44) {
                            cachedCombo = combo
                            val finalFile = saveNormalizedAudio(bytes, outputFile, combo.targetExt, 44100)
                            val chars = cleanText.length
                            return@withContext Result.success(
                                CartesiaSynthesisOutput(
                                    file = finalFile,
                                    charCount = chars,
                                    estimatedCredits = chars.toLong().coerceAtLeast(1L)
                                )
                            )
                        }
                        lastError = "Cartesia returned empty audio."
                    } else {
                        val errBody = resp.body?.string().orEmpty()
                        lastError = formatHttpError(resp.code, errBody)
                        if (resp.code == 401 || resp.code == 403 || resp.code == 400 || resp.code == 404 || resp.code == 422) {
                            // Try next candidate combo
                        } else {
                            return@withContext Result.failure(IllegalStateException(lastError))
                        }
                    }
                }
            } catch (e: Exception) {
                return@withContext Result.failure(
                    IllegalStateException("Network error: ${e.localizedMessage ?: "Check internet"}")
                )
            }
        }

        Result.failure(IllegalStateException(lastError))
    }

    /**
     * Repairs any existing `.wav` file on disk (streaming 0xFFFFFFFF sizes, extra metadata chunks,
     * IEEE float32, 24/32-bit int PCM, or raw PCM) into a canonical 44-byte RIFF/WAVE PCM 16-bit file
     * so Android's MediaPlayer ALWAYS plays it cleanly without `status=0x1` errors.
     */
    fun repairWavFileIfNeeded(file: File): File {
        if (!file.exists() || !file.extension.equals("wav", true)) return file
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size <= 44) return file
            val saved = saveNormalizedAudio(bytes, file, "wav", 44100)
            saved
        }.getOrDefault(file)
    }

    private fun saveNormalizedAudio(bytes: ByteArray, requestedOut: File, fallbackExt: String, fallbackSampleRate: Int): File {
        requestedOut.parentFile?.mkdirs()
        // Detect MP3 / OGG / FLAC containers first so we preserve valid compressed audio cleanly
        val isMp3 = (bytes.size >= 3 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) ||
            (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xE0) == 0xE0)
        val isOgg = bytes.size >= 4 && bytes[0] == 'O'.code.toByte() && bytes[1] == 'g'.code.toByte() && bytes[2] == 'g'.code.toByte() && bytes[3] == 'S'.code.toByte()
        val isFlac = bytes.size >= 4 && bytes[0] == 'f'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'a'.code.toByte() && bytes[3] == 'C'.code.toByte()

        if (isMp3 || isOgg || isFlac) {
            val ext = when {
                isMp3 -> "mp3"
                isOgg -> "ogg"
                else -> "flac"
            }
            val dest = if (requestedOut.extension.equals(ext, true)) requestedOut else File(requestedOut.parentFile, "${requestedOut.nameWithoutExtension}.$ext")
            dest.writeBytes(bytes)
            if (dest != requestedOut && requestedOut.exists()) requestedOut.delete()
            return dest
        }

        // Convert RIFF/WAVE (even streaming/broken headers or float32) OR raw PCM -> canonical 16-bit PCM WAV
        val canonicalWav = buildCanonicalPcm16Wav(bytes, fallbackSampleRate)
        val wavFile = if (requestedOut.extension.equals("wav", true) || fallbackExt == "wav") {
            if (requestedOut.extension.equals("wav", true)) requestedOut else File(requestedOut.parentFile, "${requestedOut.nameWithoutExtension}.wav")
        } else {
            requestedOut
        }
        wavFile.writeBytes(canonicalWav)
        return wavFile
    }

    private fun buildCanonicalPcm16Wav(bytes: ByteArray, fallbackSampleRate: Int): ByteArray {
        val isRiffWave = bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() && bytes[11] == 'E'.code.toByte()

        if (!isRiffWave) {
            // Treat as raw little-endian 16-bit mono PCM
            return wrapCanonicalWav(bytes, fallbackSampleRate, 1)
        }

        var audioFormat = 1 // 1=PCM int, 3=IEEE float
        var channels = 1
        var sampleRate = fallbackSampleRate
        var bitsPerSample = 16
        var rawData: ByteArray? = null

        var offset = 12
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSizeU = readUInt32LE(bytes, offset + 4)
            val dataStart = offset + 8
            val available = (bytes.size - dataStart).coerceAtLeast(0)
            val safeLen = if (chunkSizeU == 0xFFFFFFFFL || chunkSizeU == 0L || chunkSizeU > available.toLong()) {
                available
            } else {
                chunkSizeU.toInt()
            }

            if (id == "fmt " && safeLen >= 16) {
                audioFormat = readUInt16LE(bytes, dataStart)
                channels = readUInt16LE(bytes, dataStart + 2).coerceIn(1, 2)
                sampleRate = readUInt32LE(bytes, dataStart + 4).toInt().coerceIn(8000, 96000)
                bitsPerSample = readUInt16LE(bytes, dataStart + 14)
            } else if (id == "data") {
                val dataEnd = if (chunkSizeU == 0xFFFFFFFFL || chunkSizeU == 0L || chunkSizeU > available.toLong()) {
                    bytes.size
                } else {
                    (dataStart + chunkSizeU.toInt()).coerceAtMost(bytes.size)
                }
                if (dataEnd > dataStart) {
                    rawData = bytes.copyOfRange(dataStart, dataEnd)
                }
                break
            }

            // Advance with standard 2-byte WAV chunk padding
            val advance = if (chunkSizeU == 0xFFFFFFFFL) break else safeLen + (safeLen and 1)
            offset = dataStart + advance
        }

        val data = rawData ?: bytes.copyOfRange(44.coerceAtMost(bytes.size), bytes.size)
        val pcm16 = when {
            audioFormat == 3 && bitsPerSample == 32 -> float32ToPcm16(data)
            audioFormat == 1 && bitsPerSample == 32 -> int32ToPcm16(data)
            audioFormat == 1 && bitsPerSample == 24 -> int24ToPcm16(data)
            audioFormat == 1 && bitsPerSample == 8 -> uint8ToPcm16(data)
            else -> if (data.size % 2 == 0) data else data.copyOf(data.size - 1)
        }
        return wrapCanonicalWav(pcm16, sampleRate, channels)
    }

    private fun float32ToPcm16(src: ByteArray): ByteArray {
        val samples = src.size / 4
        val out = ByteArray(samples * 2)
        val bb = java.nio.ByteBuffer.wrap(src).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samples) {
            val f = bb.float.coerceIn(-1f, 1f)
            val s = (f * 32767f).toInt().coerceIn(-32768, 32767)
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun int32ToPcm16(src: ByteArray): ByteArray {
        val samples = src.size / 4
        val out = ByteArray(samples * 2)
        val bb = java.nio.ByteBuffer.wrap(src).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samples) {
            val s = (bb.int shr 16).coerceIn(-32768, 32767)
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun int24ToPcm16(src: ByteArray): ByteArray {
        val samples = src.size / 3
        val out = ByteArray(samples * 2)
        for (i in 0 until samples) {
            out[i * 2] = src[i * 3 + 1]
            out[i * 2 + 1] = src[i * 3 + 2]
        }
        return out
    }

    private fun uint8ToPcm16(src: ByteArray): ByteArray {
        val out = ByteArray(src.size * 2)
        for (i in src.indices) {
            val s = (((src[i].toInt() and 0xFF) - 128) shl 8).coerceIn(-32768, 32767)
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun readUInt16LE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun readUInt32LE(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFFL) or
            ((b[off + 1].toLong() and 0xFFL) shl 8) or
            ((b[off + 2].toLong() and 0xFFL) shl 16) or
            ((b[off + 3].toLong() and 0xFFL) shl 24)

    private fun wrapCanonicalWav(pcm16: ByteArray, sampleRate: Int, channels: Int): ByteArray {
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcm16.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort()) // Standard PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcm16.size)
        }.array()
        return header + pcm16
    }

    private fun detectLanguageCode(text: String): String {
        val hasBengali = text.any { it in '\u0980'..'\u09FF' }
        if (hasBengali) return "bn"
        val hasHindi = text.any { it in '\u0900'..'\u097F' }
        if (hasHindi) return "hi"
        val hasArabic = text.any { it in '\u0600'..'\u06FF' }
        if (hasArabic) return "ar"
        return "en"
    }

    private fun formatHttpError(code: Int, body: String): String {
        val detail = runCatching {
            val json = JSONObject(body)
            json.optString("message").ifBlank { json.optString("error") }
        }.getOrDefault("").ifBlank { body.take(160).trim() }
        return if (detail.isNotBlank()) "Cartesia error (HTTP $code): $detail" else "Cartesia error (HTTP $code)"
    }
}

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

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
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

    suspend fun synthesizeToWav(
        apiKey: String,
        voiceId: String,
        transcript: String,
        outputFile: File,
        languageHint: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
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
        var lastError = "Cartesia synthesis failed."

        for (modelId in MODEL_CANDIDATES) {
            for (useObjectVoice in listOf(true, false)) {
                val payload = JSONObject().apply {
                    put("model_id", modelId)
                    put("transcript", cleanText)
                    if (useObjectVoice) {
                        put("voice", JSONObject().apply {
                            put("mode", "id")
                            put("id", cleanVoice)
                        })
                    } else {
                        put("voice", cleanVoice)
                    }
                    put("output_format", JSONObject().apply {
                        put("container", "wav")
                        put("encoding", "pcm_s16le")
                        put("sample_rate", 44100)
                    })
                    if (!resolvedLang.isNullOrBlank()) {
                        put("language", resolvedLang)
                    }
                }.toString()

                // Try Bearer first, fallback to X-API-Key if 401/403
                var triedAlternateModel = false
                for (useXApiKey in listOf(false, true)) {
                    val req = Request.Builder()
                        .url("$BASE_URL/tts/bytes")
                        .post(payload.toRequestBody(JSON_MEDIA))
                        .header("Cartesia-Version", CARTESIA_VERSION)
                        .header("Content-Type", "application/json")
                        .apply {
                            if (useXApiKey) header("X-API-Key", cleanKey)
                            else header("Authorization", "Bearer $cleanKey")
                        }
                        .build()

                    try {
                        client.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val bytes = resp.body?.bytes()
                                if (bytes != null && bytes.size > 44) {
                                    outputFile.parentFile?.mkdirs()
                                    outputFile.writeBytes(bytes)
                                    return@withContext Result.success(outputFile)
                                }
                                lastError = "Cartesia returned empty audio."
                            } else {
                                val errBody = resp.body?.string().orEmpty()
                                lastError = formatHttpError(resp.code, errBody)
                                if (resp.code == 401 || resp.code == 403) {
                                    // Retry with X-API-Key header
                                } else if (resp.code == 400 || resp.code == 404 || resp.code == 422) {
                                    // Try alternate voice schema or next Sonic model
                                    triedAlternateModel = true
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
                    if (triedAlternateModel) break
                }
            }
        }

        Result.failure(IllegalStateException(lastError))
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

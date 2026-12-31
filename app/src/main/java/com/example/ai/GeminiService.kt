package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.tools.AiPlanResponse
import com.example.tools.MemorySuggestion
import com.example.tools.PlannedToolCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TAG = "GeminiService"
const val MISSING_GEMINI_API_KEY_ERROR = "Paste your Gemini API key first (menu > API Key)."
const val UNVERIFIED_GEMINI_API_KEY_ERROR = "API key verification failed or not verified yet. Open menu > API Key and paste a valid key."

data class ChatTurn(
    val role: String, // "user" or "model"
    val text: String
)

data class GeminiModelInfo(
    val id: String,
    val displayName: String,
    val description: String,
    val isTts: Boolean = false,
    val isProOrThinking: Boolean = false,
    val isFast: Boolean = false
)

data class GeminiVerificationResult(
    val ok: Boolean,
    val activeModelId: String = "",
    val detectedTtsModelId: String = "",
    val availableModels: List<GeminiModelInfo> = emptyList(),
    val replyPreview: String = "",
    val errorMessage: String? = null
)

/**
 * Direct Gemini Developer REST API client (no Firebase / no App Check).
 * Dynamically discovers and verifies every model available to the user's API key
 * (Flash, Pro, Thinking, Live, TTS, 2.x, 3.x, etc.) and auto-falls back if a model
 * is deprecated or unavailable for that key.
 */
class GeminiService {

    companion object {
        const val MODEL_FAST = "gemini-3.8-flash"
        const val MODEL_FLASH_LITE = "gemini-2.5-flash-lite"
        const val MODEL_PRO_THINKING = "gemini-2.5-pro"

        val DEFAULT_FALLBACK_CHAT_MODELS = listOf(
            "gemini-3.8-flash",
            "gemini-3.1-flash",
            "gemini-3.0-flash",
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash"
        )

        val DEFAULT_FALLBACK_TTS_MODELS = listOf(
            "gemini-2.5-flash-preview-tts",
            "gemini-2.5-pro-preview-tts",
            "gemini-2.5-flash-tts"
        )

        /**
         * Keeps the user's or auto-detected model ID intact (only strips leading "models/" and whitespace).
         * Never rewrites newer/custom Pro or Thinking model IDs to deprecated ones.
         */
        fun normalizeModelId(raw: String): String {
            val clean = raw.trim().removePrefix("models/").trim()
            return if (clean.isBlank()) MODEL_FAST else clean
        }

        fun serializeModels(models: List<GeminiModelInfo>): String {
            return models.joinToString("\n") { m ->
                val safeName = m.displayName.replace("||", " ").replace("\n", " ")
                val safeDesc = m.description.replace("||", " ").replace("\n", " ")
                "${m.id}||$safeName||$safeDesc||${if (m.isProOrThinking) "1" else "0"}||${if (m.isFast) "1" else "0"}"
            }
        }

        fun deserializeModels(raw: String): List<GeminiModelInfo> {
            if (raw.isBlank()) return emptyList()
            return raw.lines().mapNotNull { line ->
                val parts = line.split("||")
                val id = parts.getOrNull(0)?.trim().orEmpty()
                if (id.isBlank()) return@mapNotNull null
                GeminiModelInfo(
                    id = id,
                    displayName = parts.getOrNull(1)?.ifBlank { id } ?: id,
                    description = parts.getOrNull(2).orEmpty(),
                    isProOrThinking = parts.getOrNull(3) == "1",
                    isFast = parts.getOrNull(4) == "1"
                )
            }
        }

        private fun modelVersionScore(id: String): Double {
            val match = Regex("gemini-(\\d+)(?:\\.(\\d+))?", RegexOption.IGNORE_CASE).find(id)
            if (match != null) {
                val major = match.groupValues[1].toDoubleOrNull() ?: 0.0
                val minor = match.groupValues.getOrNull(2)?.toDoubleOrNull() ?: 0.0
                return major * 10.0 + minor
            }
            return 0.0
        }

        private fun isUnavailableModelError(code: Int, message: String): Boolean {
            val lower = message.lowercase()
            return code == 404 ||
                code == 429 ||
                code == 503 ||
                lower.contains("no longer available") ||
                lower.contains("not found") ||
                lower.contains("not supported") ||
                lower.contains("deprecated") ||
                lower.contains("model is not available") ||
                lower.contains("invalid model") ||
                lower.contains("does not support")
        }

        private val modelsWithoutThinkingConfig: MutableSet<String> =
            java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

        private fun isInvalidKeyError(code: Int, message: String): Boolean {
            val lower = message.lowercase()
            return code == 401 ||
                (code == 400 && (lower.contains("api key") || lower.contains("api_key_invalid"))) ||
                (code == 403 && (lower.contains("api key") || lower.contains("unregistered") || lower.contains("permission")))
        }
    }

    /**
     * Queries Google's /v1beta/models endpoint to validate the API key and discover
     * every Gemini model accessible by that key (Flash, Pro, Thinking, TTS, etc.).
     */
    suspend fun fetchAvailableModels(apiKey: String): Result<List<GeminiModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) {
                throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
            }
            val encodedKey = URLEncoder.encode(cleanKey, "UTF-8")
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models?key=$encodedKey&pageSize=100"
            var raw = ""
            var code = -1
            var lastIoErr: Exception? = null
            for (attempt in 1..2) {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Connection", "close")
                }
                try {
                    code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    lastIoErr = null
                    break
                } catch (e: java.net.SocketTimeoutException) {
                    lastIoErr = e
                    Log.w(TAG, "fetchAvailableModels timeout on attempt $attempt; retrying…")
                } finally {
                    conn.disconnect()
                }
            }
            if (lastIoErr != null) {
                throw IllegalStateException("Network timeout reaching Google Gemini API. Check your internet/VPN and try again.")
            }

            if (code !in 200..299) {
                val apiErr = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                if (isInvalidKeyError(code, apiErr)) {
                    throw IllegalStateException("Invalid Gemini API key! Verification failed (HTTP $code). Please paste a valid key from Google AI Studio.")
                }
                throw IllegalStateException(apiErr.ifBlank { "Gemini API key verification failed (HTTP $code)." })
            }

            val root = JSONObject(raw)
            val arr = root.optJSONArray("models") ?: JSONArray()
            val discovered = mutableListOf<GeminiModelInfo>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawName = obj.optString("name", "").trim()
                val id = rawName.removePrefix("models/").trim()
                if (id.isBlank()) continue
                if (!id.startsWith("gemini", ignoreCase = true)) continue

                val lower = id.lowercase()
                // Skip non-chat/utility models like embeddings, imagen, veo, robotics, etc.
                if (lower.contains("embedding") || lower.contains("aqa") || lower.contains("imagen") || lower.contains("veo") || lower.contains("robotics") || lower.contains("computer-use")) {
                    continue
                }

                val methods = obj.optJSONArray("supportedGenerationMethods")
                var supportsGenerate = false
                if (methods != null) {
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            supportsGenerate = true
                            break
                        }
                    }
                }
                if (!supportsGenerate) continue

                val isTts = lower.contains("tts")
                val isPro = lower.contains("pro") || lower.contains("thinking")
                val isFast = lower.contains("flash") && !isTts
                val displayName = obj.optString("displayName", id).ifBlank { id }
                val description = obj.optString("description", "").take(90)

                discovered.add(
                    GeminiModelInfo(
                        id = id,
                        displayName = displayName,
                        description = description.ifBlank {
                            when {
                                isTts -> "Native Gemini Voice TTS"
                                isPro -> "Advanced reasoning & Pro model"
                                lower.contains("lite") -> "Ultra-fast lightweight model"
                                else -> "Fast multimodal Gemini model"
                            }
                        },
                        isTts = isTts,
                        isProOrThinking = isPro,
                        isFast = isFast
                    )
                )
            }

            discovered.sortedWith(
                compareByDescending<GeminiModelInfo> { modelVersionScore(it.id) }
                    .thenByDescending { it.isFast && !it.id.contains("preview", true) && !it.id.contains("exp", true) && !it.id.contains("lite", true) }
                    .thenByDescending { it.isFast && !it.id.contains("exp", true) }
                    .thenByDescending { it.isProOrThinking && !it.id.contains("exp", true) }
                    .thenBy { it.id.contains("preview", true) || it.id.contains("exp", true) }
                    .thenBy { it.id }
            )
        }
    }

    /**
     * Verifies the API key against the live Gemini API, auto-detects ALL enabled models,
     * finds the best working model for THIS exact key (never failing because of a retired
     * default like gemini-2.5-pro or a single slow model timeout), and rejects invalid keys strictly.
     */
    suspend fun verifyAndAutoSelectModel(
        apiKey: String,
        preferredModelId: String = ""
    ): GeminiVerificationResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext GeminiVerificationResult(
                ok = false,
                errorMessage = MISSING_GEMINI_API_KEY_ERROR
            )
        }

        val modelsResult = fetchAvailableModels(cleanKey)
        if (modelsResult.isFailure) {
            return@withContext GeminiVerificationResult(
                ok = false,
                errorMessage = modelsResult.exceptionOrNull()?.localizedMessage
                    ?: "Invalid Gemini API key. Connection failed."
            )
        }

        val allModels = modelsResult.getOrDefault(emptyList())
        val ttsModels = allModels.filter { it.isTts }
        val chatModels = allModels.filter { !it.isTts && !it.id.contains("image-generation", true) && !it.id.contains("native-audio", true) }
        val bestTts = ttsModels.firstOrNull { it.id.contains("flash", true) }?.id
            ?: ttsModels.firstOrNull()?.id
            ?: DEFAULT_FALLBACK_TTS_MODELS.first()

        val candidates = buildCandidateModelList(
            preferred = preferredModelId,
            discoveredChatModels = chatModels.map { it.id }
        )

        val probeBody = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", "OK") })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", 64)
            })
        }

        var lastError: String? = null
        var hadOnlyTimeouts = true
        val testedSet = mutableSetOf<String>()
        for (model in candidates) {
            if (!testedSet.add(model)) continue
            if (testedSet.size > 5) break
            try {
                val reply = callGenerateContent(cleanKey, model, probeBody, 12_000)
                return@withContext GeminiVerificationResult(
                    ok = true,
                    activeModelId = model,
                    detectedTtsModelId = bestTts,
                    availableModels = chatModels.take(18),
                    replyPreview = reply.ifBlank { "OK" }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                lastError = e.message
                if (isInvalidKeyError(e.httpCode, e.message.orEmpty())) {
                    return@withContext GeminiVerificationResult(
                        ok = false,
                        errorMessage = "Invalid Gemini API key! Please paste a valid key from Google AI Studio."
                    )
                }
                if (isUnavailableModelError(e.httpCode, e.message.orEmpty())) {
                    Log.w(TAG, "Auto-detect skipping unavailable model $model: ${e.message}")
                    continue
                }
                // Empty response (e.g., MAX_TOKENS on a thinking model) still proves the model & key work!
                if (e.httpCode in 200..299) {
                    return@withContext GeminiVerificationResult(
                        ok = true,
                        activeModelId = model,
                        detectedTtsModelId = bestTts,
                        availableModels = chatModels.take(18),
                        replyPreview = "OK"
                    )
                }
                hadOnlyTimeouts = false
                Log.w(TAG, "Auto-detect model $model error (${e.httpCode}): ${e.message}")
            } catch (e: java.net.SocketTimeoutException) {
                lastError = "Request timed out on $model; trying next fast model…"
                Log.w(TAG, "Auto-detect timeout on $model; continuing to next model")
                continue
            } catch (e: Exception) {
                hadOnlyTimeouts = false
                lastError = e.localizedMessage ?: "Network error while verifying key."
                Log.w(TAG, "Auto-detect network error on $model: $lastError")
                continue
            }
        }

        // Google's /v1beta/models already authenticated this exact API key with HTTP 200!
        // If individual chat probes only timed out due to slow network or cold model startup,
        // connect cleanly using the best auto-detected model rather than falsely failing a valid key.
        if (chatModels.isNotEmpty() && hadOnlyTimeouts) {
            val bestAuto = chatModels.firstOrNull {
                it.isFast && !it.id.contains("exp", true) && !it.id.contains("preview", true)
            }?.id ?: chatModels.first().id
            return@withContext GeminiVerificationResult(
                ok = true,
                activeModelId = bestAuto,
                detectedTtsModelId = bestTts,
                availableModels = chatModels.take(18),
                replyPreview = "Verified via Google AI Studio models list"
            )
        }

        GeminiVerificationResult(
            ok = false,
            availableModels = chatModels.take(18),
            errorMessage = lastError ?: "No compatible Gemini model responded for this API key."
        )
    }

    private fun buildCandidateModelList(preferred: String, discoveredChatModels: List<String>): List<String> {
        val list = mutableListOf<String>()
        val cleanPref = preferred.trim().removePrefix("models/").trim()

        // 1. Honor the user's preferred model FIRST only if it's in the discovered list (or list was empty)
        if (cleanPref.isNotBlank() && (discoveredChatModels.isEmpty() || discoveredChatModels.contains(cleanPref))) {
            list.add(cleanPref)
        }

        // 2. If user asked for a "pro" or "flash" family, prefer the newest matching discovered model
        if (discoveredChatModels.isNotEmpty()) {
            if (cleanPref.contains("pro", true)) {
                discoveredChatModels.firstOrNull { it.contains("pro", true) && !it.contains("exp", true) }?.let { list.add(it) }
            }
            // Highest-version stable flash model first
            discoveredChatModels.firstOrNull {
                it.contains("flash", true) && !it.contains("lite", true) && !it.contains("preview", true) && !it.contains("exp", true) && !it.contains("live", true)
            }?.let { list.add(it) }
            // Then add all remaining discovered models in priority order
            list.addAll(discoveredChatModels)
        }

        // 3. Always append known modern defaults as a safety net
        list.addAll(DEFAULT_FALLBACK_CHAT_MODELS)
        return list.distinct()
    }

    suspend fun generateRawText(
        apiKey: String,
        modelId: String,
        prompt: String,
        responseMimeType: String? = null,
        maxOutputTokens: Int = 4096,
        timeoutMs: Int = 35_000,
        fallbackModels: List<String> = emptyList(),
        onModelUsed: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
        }
        val body = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", prompt) })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", maxOutputTokens)
                if (!responseMimeType.isNullOrBlank()) {
                    put("responseMimeType", responseMimeType)
                }
            })
        }
        executeWithAutoFallback(
            apiKey = cleanKey,
            primaryModel = normalizeModelId(modelId),
            fallbackModels = fallbackModels,
            body = body,
            timeoutMs = timeoutMs,
            onModelUsed = onModelUsed
        )
    }

    suspend fun testConnection(apiKey: String, modelId: String): Result<String> {
        val verified = verifyAndAutoSelectModel(apiKey, modelId)
        return if (verified.ok) {
            Result.success("Connected with ${verified.activeModelId} (${verified.availableModels.size} models detected).")
        } else {
            Result.failure(IllegalStateException(verified.errorMessage ?: "Gemini API key verification failed."))
        }
    }

    suspend fun planCommand(
        apiKey: String,
        modelId: String,
        groqApiKey: String = "",
        systemPrompt: String,
        recentHistory: List<ChatTurn>,
        userInput: String,
        attachedImage: Bitmap? = null,
        thinkHarder: Boolean = false,
        fallbackModels: List<String> = emptyList(),
        onModelUsed: (String) -> Unit = {},
        onFirstChunk: () -> Unit = {}
    ): AiPlanResponse = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
        }

        val normalizedPrimary = normalizeModelId(modelId)
        val targetModel = if (thinkHarder) {
            fallbackModels.firstOrNull { (it.contains("pro", true) || it.contains("thinking", true)) && !it.contains("exp", true) }
                ?: normalizedPrimary
        } else {
            // For normal voice/chat replies, always prefer the fastest Flash model so response starts immediately
            if (normalizedPrimary.contains("flash", ignoreCase = true) && !normalizedPrimary.contains("thinking", ignoreCase = true)) {
                normalizedPrimary
            } else {
                fallbackModels.firstOrNull {
                    it.contains("flash", true) && !it.contains("thinking", true) && !it.contains("exp", true) && !it.contains("tts", true)
                } ?: MODEL_FAST
            }
        }

        val contentsArray = JSONArray()
        recentHistory.forEach { turn ->
            contentsArray.put(JSONObject().apply {
                put("role", if (turn.role == "user") "user" else "model")
                put("parts", JSONArray().apply {
                    put(JSONObject().apply { put("text", turn.text) })
                })
            })
        }
        val userParts = JSONArray().apply {
            if (attachedImage != null) {
                put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", bitmapToBase64Jpeg(attachedImage))
                    })
                })
            }
            put(JSONObject().apply {
                put("text", "$systemPrompt\n\nReturn ONLY a strict JSON object matching:\n{\"spokenReply\":\"...\",\"displayReply\":\"...\",\"detectedLanguage\":\"bn|en|hi|ar|ne|mixed\",\"clarificationNeeded\":false,\"toolCalls\":[{\"toolName\":\"...\",\"paramsJson\":\"{}\",\"requiresConfirmation\":false}],\"memorySuggestionCategory\":null,\"memorySuggestionContent\":null}\n\nUSER:\n$userInput")
            })
        }
        contentsArray.put(JSONObject().apply {
            put("role", "user")
            put("parts", userParts)
        })

        val requestBody = JSONObject().apply {
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                // Bengali Unicode takes 2-4 tokens per character; 1024 prevents truncated JSON replies!
                put("maxOutputTokens", if (thinkHarder) 4096 else 1024)
                if (!thinkHarder) {
                    put("temperature", 0.3)
                    if (targetModel.contains("flash", ignoreCase = true) && targetModel !in modelsWithoutThinkingConfig) {
                        put("thinkingConfig", JSONObject().apply {
                            put("thinkingBudget", 0)
                        })
                    }
                }
            })
        }

        val rawJson = try {
            onFirstChunk()
            executeWithAutoFallback(
                apiKey = cleanKey,
                primaryModel = targetModel,
                fallbackModels = (listOf(targetModel, normalizedPrimary) + fallbackModels).distinct(),
                body = requestBody,
                timeoutMs = when {
                    attachedImage != null -> 22_000
                    thinkHarder -> 28_000
                    else -> 12_000
                },
                maxAttempts = if (thinkHarder || attachedImage != null) 5 else 3,
                onModelUsed = onModelUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (groqApiKey.isNotBlank() && attachedImage == null) {
                Log.w(TAG, "Gemini failed; trying optional Groq backup key")
                callGroqChat(groqApiKey.trim(), "$systemPrompt\nUSER:\n$userInput")
            } else {
                throw e
            }
        }

        parsePlanJson(extractJsonObject(rawJson))
    }

    /**
     * Direct multimodal audio-in command planner (bypasses Android SpeechRecognizer completely!).
     * Sends raw 16kHz WAV speech directly to Gemini so 100% of Bengali, Banglish, and English
     * words are understood accurately in one single fast request.
     * Returns Pair(transcribedUserSpeech, AiPlanResponse).
     */
    suspend fun planAudioCommand(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        recentHistory: List<ChatTurn>,
        wavAudioBytes: ByteArray,
        fallbackModels: List<String> = emptyList(),
        onModelUsed: (String) -> Unit = {}
    ): Pair<String, AiPlanResponse> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
        }
        val normalizedPrimary = normalizeModelId(modelId)
        val targetModel = if (normalizedPrimary.contains("flash", ignoreCase = true) && !normalizedPrimary.contains("thinking", ignoreCase = true)) {
            normalizedPrimary
        } else {
            fallbackModels.firstOrNull {
                it.contains("flash", true) && !it.contains("thinking", true) && !it.contains("exp", true) && !it.contains("tts", true)
            } ?: MODEL_FAST
        }

        val contentsArray = JSONArray()
        recentHistory.forEach { turn ->
            contentsArray.put(JSONObject().apply {
                put("role", if (turn.role == "user") "user" else "model")
                put("parts", JSONArray().apply {
                    put(JSONObject().apply { put("text", turn.text) })
                })
            })
        }
        val base64Wav = Base64.encodeToString(wavAudioBytes, Base64.NO_WRAP)
        contentsArray.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().apply {
                put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "audio/wav")
                        put("data", base64Wav)
                    })
                })
                put(JSONObject().apply {
                    put("text", "$systemPrompt\n\nListen carefully to the ENTIRE audio recording above (Bengali, Banglish, English, Hindi, Arabic, or Nepali). Transcribe every word accurately into \"userTranscript\", then answer naturally and concisely in \"spokenReply\" (1 short natural female sentence) and \"displayReply\".\nReturn ONLY a strict JSON object matching:\n{\"userTranscript\":\"...\",\"spokenReply\":\"...\",\"displayReply\":\"...\",\"detectedLanguage\":\"bn|en|hi|ar|ne|mixed\",\"clarificationNeeded\":false,\"toolCalls\":[{\"toolName\":\"...\",\"paramsJson\":\"{}\",\"requiresConfirmation\":false}],\"memorySuggestionCategory\":null,\"memorySuggestionContent\":null}")
                })
            })
        })

        val requestBody = JSONObject().apply {
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("maxOutputTokens", 1200)
                put("temperature", 0.3)
                if (targetModel.contains("flash", ignoreCase = true) && targetModel !in modelsWithoutThinkingConfig) {
                    put("thinkingConfig", JSONObject().apply {
                        put("thinkingBudget", 0)
                    })
                }
            })
        }

        val rawJson = executeWithAutoFallback(
            apiKey = cleanKey,
            primaryModel = targetModel,
            fallbackModels = (listOf(targetModel, normalizedPrimary) + fallbackModels).distinct(),
            body = requestBody,
            timeoutMs = 15_000,
            maxAttempts = 3,
            onModelUsed = onModelUsed
        )
        val extracted = extractJsonObject(rawJson)
        val transcript = runCatching {
            JSONObject(extracted).optString("userTranscript", "").trim()
        }.getOrDefault("")
        transcript to parsePlanJson(extracted)
    }

    /**
     * Transcribes raw WAV audio into exact plain text (Bengali, Banglish, English, Hindi, etc.)
     * using the user's verified Gemini API key. Used by Voice Recorder's Cartesia AI mode.
     */
    suspend fun transcribeAudioWav(
        apiKey: String,
        modelId: String = MODEL_FAST,
        wavAudioBytes: ByteArray,
        fallbackModels: List<String> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
        val normalizedPrimary = normalizeModelId(modelId)
        val targetModel = if (normalizedPrimary.contains("flash", true) && !normalizedPrimary.contains("thinking", true)) {
            normalizedPrimary
        } else {
            fallbackModels.firstOrNull {
                it.contains("flash", true) && !it.contains("thinking", true) && !it.contains("tts", true)
            } ?: MODEL_FAST
        }
        val base64Wav = Base64.encodeToString(wavAudioBytes, Base64.NO_WRAP)
        val requestBody = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("inlineData", JSONObject().apply {
                                put("mimeType", "audio/wav")
                                put("data", base64Wav)
                            })
                        })
                        put(JSONObject().apply {
                            put(
                                "text",
                                "Transcribe every spoken word in this audio accurately in its original language (e.g., Bengali in Bengali script, English in English). Return ONLY the exact spoken transcript with no quotes, labels, or explanations. If silent, return empty string."
                            )
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.0)
                put("maxOutputTokens", 1000)
                if (targetModel.contains("flash", true) && targetModel !in modelsWithoutThinkingConfig) {
                    put("thinkingConfig", JSONObject().apply { put("thinkingBudget", 0) })
                }
            })
        }
        val raw = executeWithAutoFallback(
            apiKey = cleanKey,
            primaryModel = targetModel,
            fallbackModels = (listOf(targetModel, normalizedPrimary) + fallbackModels).distinct(),
            body = requestBody,
            timeoutMs = 20_000,
            maxAttempts = 3,
            onModelUsed = {}
        )
        raw.trim().removeSurrounding("\"")
    }

    suspend fun analyzeScreenOrImage(
        apiKey: String,
        modelId: String = MODEL_FAST,
        prompt: String,
        screenTextSummary: String?,
        image: Bitmap? = null,
        fallbackModels: List<String> = emptyList(),
        onModelUsed: (String) -> Unit = {},
        onPartial: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
        }
        val fullPrompt = buildString {
            appendLine(prompt)
            if (!screenTextSummary.isNullOrBlank()) {
                appendLine()
                appendLine("Visible Accessibility Screen Snapshot:")
                appendLine(screenTextSummary)
            }
        }
        val parts = JSONArray().apply {
            if (image != null) {
                put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", bitmapToBase64Jpeg(image))
                    })
                })
            }
            put(JSONObject().apply { put("text", fullPrompt) })
        }
        val body = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", parts)
                })
            })
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", 1536)
            })
        }
        val result = executeWithAutoFallback(
            apiKey = cleanKey,
            primaryModel = normalizeModelId(modelId),
            fallbackModels = fallbackModels,
            body = body,
            timeoutMs = 25_000,
            onModelUsed = onModelUsed
        )
        onPartial(result)
        result
    }

    private fun executeWithAutoFallback(
        apiKey: String,
        primaryModel: String,
        fallbackModels: List<String>,
        body: JSONObject,
        timeoutMs: Int,
        maxAttempts: Int = 5,
        onModelUsed: (String) -> Unit
    ): String {
        val candidates = (listOf(primaryModel) + fallbackModels + DEFAULT_FALLBACK_CHAT_MODELS)
            .map { normalizeModelId(it) }
            .distinct()
            .take(maxAttempts)

        var lastException: Exception? = null
        for (model in candidates) {
            val effectiveBody = if (model in modelsWithoutThinkingConfig) {
                JSONObject(body.toString()).apply {
                    optJSONObject("generationConfig")?.remove("thinkingConfig")
                }
            } else {
                body
            }
            try {
                val output = callGenerateContent(apiKey, model, effectiveBody, timeoutMs)
                if (model != primaryModel) {
                    onModelUsed(model)
                }
                return output
            } catch (e: CancellationException) {
                throw e
            } catch (e: java.net.SocketTimeoutException) {
                lastException = IllegalStateException("Request timed out on $model. Check internet or retry.")
                Log.w(TAG, "Model $model timed out; trying next auto-fallback model…")
                continue
            } catch (e: GeminiApiException) {
                lastException = e
                if (isInvalidKeyError(e.httpCode, e.message.orEmpty())) {
                    throw e
                }
                // Remember models that don't support thinkingConfig so future voice turns skip the extra round-trip
                val errLower = e.message.orEmpty().lowercase()
                if (e.httpCode == 400 && (errLower.contains("thinking") || errLower.contains("unknown name"))) {
                    modelsWithoutThinkingConfig.add(model)
                    val stripped = JSONObject(effectiveBody.toString())
                    stripped.optJSONObject("generationConfig")?.remove("thinkingConfig")
                    Log.w(TAG, "Model $model rejected thinkingConfig; cached & retrying without it")
                    val output = callGenerateContent(apiKey, model, stripped, timeoutMs)
                    if (model != primaryModel) onModelUsed(model)
                    return output
                }
                if (isUnavailableModelError(e.httpCode, e.message.orEmpty())) {
                    Log.w(TAG, "Model $model unavailable (${e.httpCode}); trying next auto-fallback model…")
                    continue
                }
                throw e
            }
        }
        throw lastException ?: IllegalStateException("No compatible Gemini model responded for this API key.")
    }

    private class GeminiApiException(val httpCode: Int, message: String) : IllegalStateException(message)

    private fun callGenerateContent(
        apiKey: String,
        model: String,
        body: JSONObject,
        timeoutMs: Int
    ): String {
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$encodedKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = if (timeoutMs <= 10_000) 4_500 else 8_000
            readTimeout = timeoutMs
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Connection", "keep-alive")
        }
        return try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val apiErrMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                if (isInvalidKeyError(code, apiErrMsg)) {
                    throw GeminiApiException(code, "Invalid Gemini API key. Check it in menu > API Key.")
                }
                throw GeminiApiException(
                    code,
                    apiErrMsg.ifBlank { "Gemini API error (HTTP $code)." }
                )
            }
            val root = JSONObject(raw)
            val text = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.let { partsArr ->
                    buildString {
                        for (i in 0 until partsArr.length()) {
                            val p = partsArr.optJSONObject(i) ?: continue
                            if (!p.optBoolean("thought", false)) {
                                append(p.optString("text", ""))
                            }
                        }
                    }
                }.orEmpty().trim()
            if (text.isBlank()) {
                throw GeminiApiException(code, "Gemini returned an empty response.")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun callGroqChat(groqKey: String, prompt: String): String {
        val conn = (URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 18_000
            setRequestProperty("Authorization", "Bearer $groqKey")
            setRequestProperty("Content-Type", "application/json")
        }
        return try {
            val payload = JSONObject().apply {
                put("model", "llama-3.3-70b-versatile")
                put("response_format", JSONObject().apply { put("type", "json_object") })
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Groq API error (HTTP $code).")
            }
            JSONObject(raw)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
                .ifBlank { throw IllegalStateException("Groq returned empty reply.") }
        } finally {
            conn.disconnect()
        }
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val maxDim = 1024
        val scale = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
        } else {
            1f
        }
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (resized !== bitmap) resized.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    private fun parsePlanJson(rawJson: String): AiPlanResponse {
        val json = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return AiPlanResponse(
                spokenReply = rawJson.take(220),
                displayReply = rawJson,
                detectedLanguage = "en",
                toolCalls = emptyList(),
                clarificationNeeded = false,
                memorySuggestion = null
            )
        val spoken = json.optString("spokenReply", "I processed your request.")
        val display = json.optString("displayReply", spoken)
        val language = json.optString("detectedLanguage", "en")
        val clarification = json.optBoolean("clarificationNeeded", false)

        val calls = mutableListOf<PlannedToolCall>()
        val callsArray = json.optJSONArray("toolCalls")
        if (callsArray != null) {
            for (i in 0 until callsArray.length()) {
                val obj = callsArray.optJSONObject(i) ?: continue
                val toolName = obj.optString("toolName", "").trim()
                if (toolName.isEmpty()) continue
                val reqConfirm = obj.optBoolean("requiresConfirmation", false)
                val paramsRaw = obj.optString("paramsJson", "{}").trim()
                val paramMap = mutableMapOf<String, String>()
                if (paramsRaw.startsWith("{")) {
                    runCatching {
                        val pObj = JSONObject(paramsRaw)
                        val keys = pObj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            paramMap[key] = pObj.optString(key, "")
                        }
                    }
                }
                calls.add(
                    PlannedToolCall(
                        toolName = toolName,
                        parameters = paramMap,
                        requiresConfirmation = reqConfirm
                    )
                )
            }
        }

        val memCat = json.optString("memorySuggestionCategory", "").takeIf {
            it.isNotBlank() && it != "null"
        }
        val memContent = json.optString("memorySuggestionContent", "").takeIf {
            it.isNotBlank() && it != "null"
        }
        val memorySuggestion = if (memCat != null && memContent != null) {
            MemorySuggestion(category = memCat, content = memContent)
        } else {
            null
        }

        return AiPlanResponse(
            spokenReply = spoken,
            displayReply = display,
            detectedLanguage = language,
            toolCalls = calls,
            clarificationNeeded = clarification,
            memorySuggestion = memorySuggestion
        )
    }
}

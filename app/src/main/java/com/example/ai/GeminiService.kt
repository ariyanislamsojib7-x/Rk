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

private const val TAG = "GeminiService"
const val MISSING_GEMINI_API_KEY_ERROR = "Paste your Gemini API key first (menu > API Key)."

data class ChatTurn(
    val role: String, // "user" or "model"
    val text: String
)

/**
 * Direct Gemini Developer REST API client (no Firebase / no App Check).
 * Uses the user's own API key stored locally in DataStore.
 */
class GeminiService {

    companion object {
        const val MODEL_FAST = "gemini-2.5-flash"
        const val MODEL_FLASH_LITE = "gemini-2.5-flash-lite"
        const val MODEL_PRO_THINKING = "gemini-2.5-pro"

        fun normalizeModelId(raw: String): String {
            val clean = raw.trim()
            return when {
                clean.isBlank() -> MODEL_FAST
                clean.contains("pro", ignoreCase = true) || clean.contains("thinking", ignoreCase = true) -> MODEL_PRO_THINKING
                clean.contains("lite", ignoreCase = true) -> MODEL_FLASH_LITE
                else -> clean
            }
        }
    }

    suspend fun generateRawText(
        apiKey: String,
        modelId: String,
        prompt: String,
        responseMimeType: String? = null,
        maxOutputTokens: Int = 4096,
        timeoutMs: Int = 35_000
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
        }
        val model = normalizeModelId(modelId)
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
        callGenerateContent(cleanKey, model, body, timeoutMs)
    }

    suspend fun testConnection(apiKey: String, modelId: String): Result<String> = runCatching {
        generateRawText(
            apiKey = apiKey,
            modelId = modelId,
            prompt = "Reply in one short friendly sentence saying TASFIA AI Gemini API key is connected.",
            maxOutputTokens = 128,
            timeoutMs = 15_000
        )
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
        onFirstChunk: () -> Unit = {}
    ): AiPlanResponse = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException(MISSING_GEMINI_API_KEY_ERROR)
        }

        val targetModel = if (thinkHarder) MODEL_PRO_THINKING else normalizeModelId(modelId)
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
                put("maxOutputTokens", if (thinkHarder) 4096 else 2048)
            })
        }

        val rawJson = try {
            onFirstChunk()
            callGenerateContent(cleanKey, targetModel, requestBody, if (attachedImage != null) 25_000 else 18_000)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Try fallback model once if primary fails due to unavailable model / 429 / 503
            val msg = e.message.orEmpty()
            val shouldFallbackModel = targetModel != MODEL_FAST && (msg.contains("404") || msg.contains("503") || msg.contains("429"))
            if (shouldFallbackModel) {
                Log.w(TAG, "Primary model $targetModel failed; falling back to $MODEL_FAST")
                callGenerateContent(cleanKey, MODEL_FAST, requestBody, 20_000)
            } else if (groqApiKey.isNotBlank() && attachedImage == null) {
                Log.w(TAG, "Gemini failed; trying optional Groq backup key")
                callGroqChat(groqApiKey.trim(), "$systemPrompt\nUSER:\n$userInput")
            } else {
                throw e
            }
        }

        parsePlanJson(extractJsonObject(rawJson))
    }

    suspend fun analyzeScreenOrImage(
        apiKey: String,
        modelId: String = MODEL_FAST,
        prompt: String,
        screenTextSummary: String?,
        image: Bitmap? = null,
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
        val model = normalizeModelId(modelId)
        val result = try {
            callGenerateContent(cleanKey, model, body, 25_000)
        } catch (e: Exception) {
            if (model != MODEL_FAST) {
                callGenerateContent(cleanKey, MODEL_FAST, body, 25_000)
            } else {
                throw e
            }
        }
        onPartial(result)
        result
    }

    private fun callGenerateContent(
        apiKey: String,
        model: String,
        body: JSONObject,
        timeoutMs: Int
    ): String {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12_000
            readTimeout = timeoutMs
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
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
                if (code == 400 && apiErrMsg.contains("API key", ignoreCase = true)) {
                    throw IllegalStateException("Invalid Gemini API key. Check it in menu > API Key.")
                }
                if (code == 401 || code == 403) {
                    throw IllegalStateException("Gemini API key rejected (HTTP $code). Check menu > API Key.")
                }
                throw IllegalStateException(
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
                throw IllegalStateException("Gemini returned an empty response.")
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

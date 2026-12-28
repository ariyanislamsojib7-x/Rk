package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.tools.AiPlanResponse
import com.example.tools.MemorySuggestion
import com.example.tools.PlannedToolCall
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

private const val TAG = "GeminiService"
private const val PRIMARY_FAST_TIMEOUT_MS = 10_000L
private const val PRIMARY_VISION_TIMEOUT_MS = 20_000L
private const val FALLBACK_TIMEOUT_MS = 25_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "something unexpected",
    "unexpected error",
    "empty plan",
    "terminated",
    "connection reset",
    "broken pipe",
    "timed out",
    "try again"
)

class GeminiService {

    private val planSchema = Schema.obj(
        properties = mapOf(
            "spokenReply" to Schema.string(description = "Short natural spoken reply in user language (bn/en)."),
            "displayReply" to Schema.string(description = "Concise HUD reply; state Android limits truthfully."),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("bn", "en", "mixed"),
                description = "Detected language."
            ),
            "clarificationNeeded" to Schema.boolean(description = "True if ambiguous and clarification needed."),
            "toolCalls" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "toolName" to Schema.string(description = "Registered tool name."),
                        "paramsJson" to Schema.string(description = "JSON object string of params."),
                        "requiresConfirmation" to Schema.boolean(description = "True for sensitive actions.")
                    )
                ),
                description = "Tools to execute; empty if none."
            ),
            "memorySuggestionCategory" to Schema.string(description = "Short category if saving user preference.", nullable = true),
            "memorySuggestionContent" to Schema.string(description = "Concise memory text to save.", nullable = true)
        ),
        optionalProperties = listOf("memorySuggestionCategory", "memorySuggestionContent")
    )

    private fun buildPlanConfig(level: ThinkingLevel, maxTokens: Int) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildTextConfig(level: ThinkingLevel, maxTokens: Int) = generationConfig {
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Use limited-use App Check tokens so Firebase AI Logic succeeds both with and without Replay Protection enforced.
    private val aiClient by lazy {
        Firebase.ai(
            backend = GenerativeBackend.googleAI(),
            useLimitedUseAppCheckTokens = true
        )
    }

    // Ultra-fast model for text-only interactive commands (supports ThinkingLevel.MINIMAL).
    private val fastPlanModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildPlanConfig(ThinkingLevel.MINIMAL, maxTokens = 2048)
        )
    }

    // Higher-capacity model for image commands or failover (requires ThinkingLevel.LOW, never MINIMAL).
    private val heavyPlanModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildPlanConfig(ThinkingLevel.LOW, maxTokens = 3072)
        )
    }

    // Deeper reasoning model when the user enables "Think harder" from the + composer menu.
    private val deepPlanModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildPlanConfig(ThinkingLevel.MEDIUM, maxTokens = 4096)
        )
    }

    private val primaryVisionModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildTextConfig(ThinkingLevel.LOW, maxTokens = 2048)
        )
    }

    private val fallbackVisionModel by lazy {
        aiClient.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildTextConfig(ThinkingLevel.MINIMAL, maxTokens = 2048)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        val message = e.message.orEmpty().lowercase()
        if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        if (e is RequestTimeoutException ||
            e is QuotaExceededException ||
            e is IOException ||
            e is JSONException ||
            e is IllegalStateException
        ) {
            return true
        }
        val simpleName = e.javaClass.simpleName
        if (simpleName == "UnknownException" ||
            simpleName == "SerializationException" ||
            simpleName == "ResponseStoppedException" ||
            simpleName == "InvalidStateException"
        ) {
            return true
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        primaryLabel: String,
        fallback: GenerativeModel,
        fallbackLabel: String,
        primaryTimeoutMs: Long,
        block: suspend (GenerativeModel) -> T
    ): T {
        val startMs = System.currentTimeMillis()
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }.also {
                Log.d(TAG, "Primary ($primaryLabel) completed in ${System.currentTimeMillis() - startMs}ms")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary ($primaryLabel) timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary ($primaryLabel) hit transient failure; falling back", e)
        }
        val fallbackStartMs = System.currentTimeMillis()
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }.also {
            Log.d(TAG, "Fallback ($fallbackLabel) completed in ${System.currentTimeMillis() - fallbackStartMs}ms")
        }
    }

    suspend fun planCommand(
        systemPrompt: String,
        recentHistory: List<Content>,
        userInput: String,
        attachedImage: Bitmap? = null,
        thinkHarder: Boolean = false,
        onFirstChunk: () -> Unit = {}
    ): AiPlanResponse {
        val hasImage = attachedImage != null
        val useHeavy = hasImage || thinkHarder
        val primary = when {
            thinkHarder -> deepPlanModel
            hasImage -> heavyPlanModel
            else -> fastPlanModel
        }
        val primaryLabel = when {
            thinkHarder -> "gemini-4-hydrogen (medium)"
            hasImage -> "gemini-4-hydrogen"
            else -> "gemini-3.5-flash-lite"
        }
        val fallback = if (useHeavy) fastPlanModel else heavyPlanModel
        val fallbackLabel = if (useHeavy) "gemini-3.5-flash-lite" else "gemini-4-hydrogen"
        val primaryTimeout = if (useHeavy) PRIMARY_VISION_TIMEOUT_MS else PRIMARY_FAST_TIMEOUT_MS

        return runWithFallback(
            primary = primary,
            primaryLabel = primaryLabel,
            fallback = fallback,
            fallbackLabel = fallbackLabel,
            primaryTimeoutMs = primaryTimeout
        ) { model ->
            val combinedUserPrompt = "$systemPrompt\nUSER:\n$userInput"
            val userContent = content("user") {
                if (attachedImage != null) {
                    image(attachedImage)
                }
                text(combinedUserPrompt)
            }
            val flow = if (recentHistory.isEmpty()) {
                model.generateContentStream(userContent)
            } else {
                model.startChat(history = recentHistory).sendMessageStream(userContent)
            }
            val buffer = StringBuilder()
            var sawChunk = false
            flow.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    if (!sawChunk) {
                        sawChunk = true
                        onFirstChunk()
                    }
                    buffer.append(delta)
                }
            }
            val rawJson = buffer.toString()
            if (rawJson.isBlank()) {
                throw IllegalStateException("Gemini returned an empty plan response.")
            }
            parsePlanJson(rawJson)
        }
    }

    suspend fun analyzeScreenOrImage(
        prompt: String,
        screenTextSummary: String?,
        image: Bitmap? = null,
        onPartial: (String) -> Unit = {}
    ): String {
        val fullPrompt = buildString {
            appendLine(prompt)
            if (!screenTextSummary.isNullOrBlank()) {
                appendLine()
                appendLine("Visible Accessibility Screen Snapshot:")
                appendLine(screenTextSummary)
            }
        }
        return runWithFallback(
            primary = primaryVisionModel,
            primaryLabel = "gemini-4-hydrogen",
            fallback = fallbackVisionModel,
            fallbackLabel = "gemini-3.5-flash-lite",
            primaryTimeoutMs = PRIMARY_VISION_TIMEOUT_MS
        ) { model ->
            val input = content("user") {
                if (image != null) {
                    image(image)
                }
                text(fullPrompt)
            }
            val buffer = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString().ifBlank {
                throw IllegalStateException("Gemini returned an empty analysis.")
            }
        }
    }

    private fun parsePlanJson(rawJson: String): AiPlanResponse {
        val json = JSONObject(rawJson)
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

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
import org.json.JSONObject

private const val TAG = "GeminiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    "deadline exceeded"
)

class GeminiService {

    private val planSchema = Schema.obj(
        properties = mapOf(
            "spokenReply" to Schema.string(
                description = "Natural concise spoken response matching the requested or user language (Bengali or English)."
            ),
            "displayReply" to Schema.string(
                description = "Clear response shown in the HUD; explain limitations truthfully if something is restricted by Android."
            ),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("bn", "en", "mixed"),
                description = "Language detected from the user command."
            ),
            "clarificationNeeded" to Schema.boolean(
                description = "True if ambiguity exists and you need to ask the user before executing."
            ),
            "toolCalls" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "toolName" to Schema.string(description = "Exact tool name from the registered tool list."),
                        "paramsJson" to Schema.string(description = "JSON object string of parameter key-value pairs for the tool."),
                        "requiresConfirmation" to Schema.boolean(description = "True for calls, WhatsApp messages, SMS, emails, tapping screen controls, or sensitive actions.")
                    )
                ),
                description = "Ordered list of tool calls to execute. Leave empty for pure questions, clarifications, or unsupported actions."
            ),
            "memorySuggestionCategory" to Schema.string(
                description = "If the user explicitly shared a lasting preference/alias to remember, provide a short category.",
                nullable = true
            ),
            "memorySuggestionContent" to Schema.string(
                description = "If the user explicitly asked to remember a preference or alias, provide the concise memory text.",
                nullable = true
            )
        ),
        optionalProperties = listOf("memorySuggestionCategory", "memorySuggestionContent")
    )

    private fun buildPlanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildTextConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildPlanConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildPlanConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildTextConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildTextConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun planCommand(
        systemPrompt: String,
        recentHistory: List<Content>,
        userInput: String,
        attachedImage: Bitmap? = null
    ): AiPlanResponse {
        val rawJson = runWithFallback(
            primary = primaryPlanModel,
            fallback = fallbackPlanModel
        ) { model ->
            val promptParts = buildList {
                add(content("user") { text(systemPrompt) })
                add(content("model") { text("Understood. I will respond strictly with the structured JSON plan.") })
                addAll(recentHistory)
            }
            val chat = model.startChat(history = promptParts)
            val userContent = content("user") {
                if (attachedImage != null) {
                    image(attachedImage)
                }
                text(userInput)
            }
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty plan response.")
        }
        return parsePlanJson(rawJson)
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
            fallback = fallbackVisionModel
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

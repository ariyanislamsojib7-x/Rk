package com.example.accessibility

import android.graphics.Bitmap
import com.example.ai.GeminiService
import com.example.data.LanguageMode

class ScreenUnderstanding(
    private val accessibilityController: AccessibilityController,
    private val geminiService: GeminiService
) {
    suspend fun analyzeCurrentOrAttached(
        apiKey: String,
        modelId: String = GeminiService.MODEL_FAST,
        userQuestion: String,
        attachedBitmap: Bitmap? = null,
        languageMode: LanguageMode = LanguageMode.AUTO,
        onPartial: (String) -> Unit = {}
    ): Result<String> {
        val snapshot = if (accessibilityController.isConnected.value) {
            accessibilityController.getScreenSnapshot()
        } else {
            null
        }

        if (snapshot == null && attachedBitmap == null) {
            return Result.failure(
                IllegalStateException(
                    "Enable Tasfiya Ai Accessibility Service in Settings OR attach a screenshot/photo to inspect it with Gemini."
                )
            )
        }

        val langInstruction = when (languageMode) {
            LanguageMode.BENGALI -> "Respond clearly in natural Bengali (বাংলা)."
            LanguageMode.HINDI -> "Respond clearly in natural Hindi (हिन्दी)."
            LanguageMode.ARABIC -> "Respond clearly in natural Arabic (العربية)."
            LanguageMode.NEPALI -> "Respond clearly in natural Nepali (नेपाली)."
            LanguageMode.ENGLISH -> "Respond clearly in natural English."
            LanguageMode.AUTO -> "Match the user's language (Bengali, Hindi, Arabic, Nepali, or concise English)."
        }

        val prompt = buildString {
            appendLine("You are Tasfiya Ai's screen understanding engine.")
            appendLine("Explain concisely what is visible, list the top actionable controls, and suggest the safest next step.")
            appendLine("Never guess hidden passwords, OTPs, or protected content.")
            appendLine(langInstruction)
            if (userQuestion.isNotBlank()) {
                appendLine("User request: $userQuestion")
            }
        }

        return runCatching {
            geminiService.analyzeScreenOrImage(
                apiKey = apiKey,
                modelId = modelId,
                prompt = prompt,
                screenTextSummary = snapshot?.toPromptSummary(),
                image = attachedBitmap,
                onPartial = onPartial
            )
        }
    }
}

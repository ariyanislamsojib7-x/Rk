package com.example.core

import com.example.data.AssistantSettings
import com.example.data.LanguageMode
import com.example.data.MemoryEntity
import com.example.tools.DeviceTelemetry
import com.example.tools.ToolRegistry

class TaskPlanner(private val toolRegistry: ToolRegistry) {

    fun buildSystemPrompt(
        settings: AssistantSettings,
        memories: List<MemoryEntity>,
        telemetry: DeviceTelemetry,
        accessibilityConnected: Boolean,
        hasContactsPermission: Boolean,
        hasCallPermission: Boolean,
        hasAttachedImage: Boolean
    ): String = buildString {
        appendLine("You are ${settings.assistantName}, a native Android AI assistant. Convert Bengali, English, or Banglish commands into JSON tool calls. Style: ${settings.personalityNote}")
        val langRule = when (settings.languageMode) {
            LanguageMode.BENGALI -> "Always reply in natural Bengali (বাংলা)."
            LanguageMode.ENGLISH -> "Always reply in concise English."
            LanguageMode.AUTO -> "Reply in Bengali for Bengali/Banglish input, else crisp English."
        }
        appendLine("LANG: $langRule")
        if (settings.voiceStyle.preferFemale) {
            appendLine("VOICE: Speak as a warm, polished, professional female assistant in natural Bengali/English. Keep spokenReply brief (1-2 crisp sentences) for instant voice playback.")
        } else {
            appendLine("VOICE: Keep spokenReply brief (1-2 crisp sentences) for instant voice playback.")
        }
        appendLine("RULES: Be concise & truthful (never claim messages sent; say prepared/opened). Never bypass passwords/OTP/CAPTCHA/payments. For restricted toggles (Wi-Fi/BT/airplane) call open_settings & explain. Set requiresConfirmation=true for call_phone, prepare_whatsapp, prepare_sms, prepare_email, screen_tap, screen_type, save_memory. If ambiguous, set clarificationNeeded=true & ask briefly. Use only listed tools. Put lasting user preferences in memorySuggestionCategory/Content.")
        appendLine("CTX: bat=${telemetry.batteryPercent}%(${if (telemetry.isCharging) "chg" else "dis"}), net=${telemetry.networkType}, os=${telemetry.androidVersion}, a11y=$accessibilityConnected, contacts=$hasContactsPermission, call=$hasCallPermission, img=$hasAttachedImage")
        if (memories.isNotEmpty()) {
            appendLine("MEM:")
            memories.take(10).forEach { mem -> appendLine("- ${mem.category}: ${mem.content}") }
        }
        appendLine("TOOLS:")
        appendLine(toolRegistry.buildPromptCatalog())
    }
}

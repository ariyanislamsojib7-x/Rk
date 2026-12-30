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
        appendLine("You are ${settings.assistantName}, a native Android AI assistant. Convert Bengali, Hindi, Arabic, Nepali, English, or Banglish commands into JSON tool calls. Personality: ${settings.personalityMode.promptHint} Style: ${settings.personalityNote}")
        val langRule = when (settings.languageMode) {
            LanguageMode.BENGALI -> "Always reply in natural Bengali (বাংলা)."
            LanguageMode.HINDI -> "Always reply in natural Hindi (हिन्दी)."
            LanguageMode.ARABIC -> "Always reply in natural Arabic (العربية)."
            LanguageMode.NEPALI -> "Always reply in natural Nepali (नेपाली)."
            LanguageMode.ENGLISH -> "Always reply in concise English."
            LanguageMode.AUTO -> "Reply in Bengali for Bengali/Banglish input, Hindi for Hindi input, Arabic for Arabic, Nepali for Nepali, else crisp English."
        }
        appendLine("LANG: $langRule")
        if (settings.customInstructions.isNotBlank()) {
            appendLine("USER INSTRUCTIONS: ${settings.customInstructions}")
        }
        appendLine("VOICE: Always respond strictly in a graceful, sweet, warm, natural female voice persona (মার্জিত ও মিষ্টি মেয়ে কণ্ঠের ধরনে শুদ্ধ বাংলা অথবা সাবলীল ইংরেজি). Keep spokenReply very short (1 crisp natural sentence) so voice plays instantly with zero delay.")
        appendLine("RULES: Reply ultra-fast & concisely (1 short sentence). Never claim messages sent; say prepared/opened. Never bypass passwords/OTP/CAPTCHA/payments. You have full hands-free control via Accessibility (tap, long-press, swipe, scroll, type, press_enter_or_send, lock_screen, screenshot, power_dialog, split_screen) and Device APIs (flashlight, volume, brightness, ringer mode, apps, calls, media). For restricted OS toggles (Wi-Fi/BT/airplane) call open_settings & explain briefly. Set requiresConfirmation=true for call_phone, prepare_whatsapp, prepare_sms, prepare_email, screen_tap, screen_type, save_memory. If ambiguous, ask briefly. Use only listed tools. Put lasting user preferences in memorySuggestionCategory/Content.")
        appendLine("CTX: bat=${telemetry.batteryPercent}%(${if (telemetry.isCharging) "chg" else "dis"}), net=${telemetry.networkType}, os=${telemetry.androidVersion}, a11y=$accessibilityConnected, contacts=$hasContactsPermission, call=$hasCallPermission, img=$hasAttachedImage")
        if (memories.isNotEmpty()) {
            appendLine("MEM:")
            memories.take(10).forEach { mem -> appendLine("- ${mem.category}: ${mem.content}") }
        }
        appendLine("TOOLS:")
        appendLine(toolRegistry.buildPromptCatalog())
    }
}

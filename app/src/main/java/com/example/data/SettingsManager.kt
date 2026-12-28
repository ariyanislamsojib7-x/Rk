package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

enum class LanguageMode(val label: String, val code: String) {
    AUTO("Auto (বাংলা + EN)", "auto"),
    BENGALI("বাংলা (Bengali)", "bn"),
    ENGLISH("English", "en")
}

enum class VoiceStyle(
    val label: String,
    val defaultRate: Float,
    val defaultPitch: Float,
    val preferFemale: Boolean = false,
    val geminiVoiceName: String = ""
) {
    CALM("Calm Companion", 0.96f, 0.96f),
    CRISP("Tactical Crisp", 1.08f, 1.0f),
    WARM("Warm Natural", 0.92f, 1.04f),
    FEMALE_PRO("Professional Female (মেয়ে কণ্ঠ)", 1.02f, 1.06f, preferFemale = true),
    GEMINI_FEMALE("Gemini Aoede (রিয়েল মেয়ে)", 1.0f, 1.0f, preferFemale = true, geminiVoiceName = "Aoede"),
    GEMINI_FEMALE_WARM("Gemini Kore (নরম মেয়ে)", 1.0f, 1.0f, preferFemale = true, geminiVoiceName = "Kore"),
    GEMINI_MALE("Gemini Charon (রিয়েল ছেলে)", 1.0f, 1.0f, preferFemale = false, geminiVoiceName = "Charon"),
    GEMINI_MALE_FRIENDLY("Gemini Puck (স্বাভাবিক ছেলে)", 1.0f, 1.0f, preferFemale = false, geminiVoiceName = "Puck")
}

enum class ListeningMode(val label: String, val description: String) {
    PUSH_TO_TALK("Tap to Speak", "Mic activates only when you tap the orb."),
    CONTINUOUS("Continuous Chat", "Automatically listens again after speaking a reply."),
    WAKE_WORD_FOREGROUND("Wake Word Service", "Requires explicit foreground mic notification.")
}

data class AssistantSettings(
    val assistantName: String = "Jarvis",
    val wakeWord: String = "Hey Jarvis",
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val voiceStyle: VoiceStyle = VoiceStyle.CALM,
    val listeningMode: ListeningMode = ListeningMode.CONTINUOUS,
    val backgroundListeningEnabled: Boolean = false,
    val autoSpeakResponses: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val personalityNote: String = "Intelligent, loyal, concise, respectful personal AI companion.",
    val ttsRate: Float = 0.98f,
    val ttsPitch: Float = 1.0f,
    val preferredVoiceName: String = ""
)

class SettingsManager(private val context: Context) {
    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val VOICE_STYLE = stringPreferencesKey("voice_style")
        val LISTENING_MODE = stringPreferencesKey("listening_mode")
        val BG_LISTENING = booleanPreferencesKey("bg_listening_enabled")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive")
        val PERSONALITY = stringPreferencesKey("personality_note")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
    }

    val settings: Flow<AssistantSettings> = context.jarvisDataStore.data.map { prefs ->
        AssistantSettings(
            assistantName = prefs[Keys.ASSISTANT_NAME] ?: "Jarvis",
            wakeWord = prefs[Keys.WAKE_WORD] ?: "Hey Jarvis",
            languageMode = runCatching {
                LanguageMode.valueOf(prefs[Keys.LANGUAGE_MODE] ?: LanguageMode.AUTO.name)
            }.getOrDefault(LanguageMode.AUTO),
            voiceStyle = runCatching {
                VoiceStyle.valueOf(prefs[Keys.VOICE_STYLE] ?: VoiceStyle.CALM.name)
            }.getOrDefault(VoiceStyle.CALM),
            listeningMode = runCatching {
                ListeningMode.valueOf(prefs[Keys.LISTENING_MODE] ?: ListeningMode.CONTINUOUS.name)
            }.getOrDefault(ListeningMode.CONTINUOUS),
            backgroundListeningEnabled = prefs[Keys.BG_LISTENING] ?: false,
            autoSpeakResponses = prefs[Keys.AUTO_SPEAK] ?: true,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true,
            personalityNote = prefs[Keys.PERSONALITY]
                ?: "Intelligent, loyal, concise, respectful personal AI companion.",
            ttsRate = prefs[Keys.TTS_RATE] ?: 0.98f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.0f,
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: ""
        )
    }

    suspend fun updateAssistantName(name: String) {
        val cleaned = name.trim().take(24).ifEmpty { "Jarvis" }
        context.jarvisDataStore.edit { it[Keys.ASSISTANT_NAME] = cleaned }
    }

    suspend fun updateWakeWord(word: String) {
        val cleaned = word.trim().take(32).ifEmpty { "Hey Jarvis" }
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD] = cleaned }
    }

    suspend fun updateLanguageMode(mode: LanguageMode) {
        context.jarvisDataStore.edit { it[Keys.LANGUAGE_MODE] = mode.name }
    }

    suspend fun updateVoiceStyle(style: VoiceStyle) {
        context.jarvisDataStore.edit {
            it[Keys.VOICE_STYLE] = style.name
            it[Keys.TTS_RATE] = style.defaultRate
            it[Keys.TTS_PITCH] = style.defaultPitch
        }
    }

    suspend fun updateListeningMode(mode: ListeningMode) {
        context.jarvisDataStore.edit { it[Keys.LISTENING_MODE] = mode.name }
    }

    suspend fun setBackgroundListeningEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BG_LISTENING] = enabled }
    }

    suspend fun setAutoSpeakResponses(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setConfirmSensitiveActions(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONFIRM_SENSITIVE] = enabled }
    }

    suspend fun updatePersonalityNote(note: String) {
        context.jarvisDataStore.edit { it[Keys.PERSONALITY] = note.trim().take(220) }
    }

    suspend fun updateTtsRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.TTS_RATE] = rate.coerceIn(0.6f, 1.5f) }
    }

    suspend fun updateTtsPitch(pitch: Float) {
        context.jarvisDataStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    suspend fun updatePreferredVoiceName(voiceName: String) {
        context.jarvisDataStore.edit { it[Keys.PREFERRED_VOICE_NAME] = voiceName.trim() }
    }
}

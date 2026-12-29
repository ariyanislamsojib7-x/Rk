package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeId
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
    PUSH_TO_TALK("Tap to Speak", "Mic activates only when you tap the mic button."),
    CONTINUOUS("Continuous Chat", "Stays listening continuously across replies & background."),
    WAKE_WORD_FOREGROUND("Wake Word Service", "Requires explicit foreground mic notification.")
}

enum class AiProviderMode(val label: String, val subtitle: String) {
    FIREBASE_GEMINI("Firebase Gemini", "Built-in • No API key needed"),
    CUSTOM_GROQ("Groq AI", "Fast open models (optional key)")
}

data class AssistantSettings(
    val assistantName: String = "Taspiya",
    val ownerName: String = "Boss",
    val dashboardTitle: String = "Taspiya Ai",
    val profilePhotoPath: String = "",
    val wakeWord: String = "Hey Taspiya",
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val voiceStyle: VoiceStyle = VoiceStyle.GEMINI_FEMALE,
    val listeningMode: ListeningMode = ListeningMode.CONTINUOUS,
    val backgroundListeningEnabled: Boolean = false,
    val autoSpeakResponses: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val personalityNote: String = "Sweet, intelligent, loyal, respectful personal AI companion who helps with Bengali & English voice control, coding, projects, and Termux automation.",
    val ttsRate: Float = 0.98f,
    val ttsPitch: Float = 1.0f,
    val preferredVoiceName: String = "",
    val themeId: AppThemeId = AppThemeId.AURORA_GALAXY,
    // Weather
    val weatherCity: String = "Dhaka",
    val weatherCountry: String = "Bangladesh",
    val weatherTimezone: String = "Asia/Dhaka",
    val weatherLat: Double = 23.8103,
    val weatherLon: Double = 90.4125,
    // AI provider / optional backup keys
    val aiProvider: AiProviderMode = AiProviderMode.FIREBASE_GEMINI,
    val autoFailoverProvider: Boolean = true,
    val customGeminiKey: String = "",
    val customGroqKey: String = "",
    // Automation
    val automationEnabled: Boolean = true,
    val automationPaused: Boolean = false,
    // Messaging & call announcements
    val msgAnnounceWhatsApp: Boolean = false,
    val msgAnnounceTelegram: Boolean = false,
    val msgAnnounceMessenger: Boolean = false,
    val msgAnnounceInstagram: Boolean = false,
    val msgReadBody: Boolean = false,
    val callAnnounceEnabled: Boolean = false,
    val callAnnounceTemplate: String = "{call}, {who} আপনাকে কল করছেন। রিসিভ করব, নাকি কেটে দেব?",
    // Battery & charger announcements
    val batteryAnnounceEnabled: Boolean = true,
    val batteryPlugEnabled: Boolean = true,
    val batteryUnplugEnabled: Boolean = true,
    val batteryLowEnabled: Boolean = true,
    val batteryLowPercent: Int = 20,
    val batteryFullEnabled: Boolean = true,
    val batteryFullPercent: Int = 100,
    val batteryPlugTemplate: String = "চার্জে লাগানো হয়েছে। ব্যাটারি এখন {level} শতাংশ।",
    val batteryUnplugTemplate: String = "চার্জার খুলে ফেলা হয়েছে। ব্যাটারি {level} শতাংশ।",
    val batteryLowTemplate: String = "{call}, ব্যাটারি কমে গেছে, মাত্র {level} শতাংশ। দয়া করে চার্জে লাগান।",
    val batteryFullTemplate: String = "{call}, ব্যাটারি {level} শতাংশ হয়েছে। এবার চার্জার খুলে ফেলুন।",
    // GitHub Account & Repo Connector
    val githubToken: String = "",
    val githubUsername: String = "",
    val githubAvatarUrl: String = "",
    val githubSelectedRepo: String = "",
    // Ultra-fast voice response mode
    val instantVoiceMode: Boolean = true
)

class SettingsManager(private val context: Context) {
    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val DASHBOARD_TITLE = stringPreferencesKey("dashboard_title")
        val PROFILE_PHOTO_PATH = stringPreferencesKey("profile_photo_path")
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
        val THEME_ID = stringPreferencesKey("theme_id")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val WEATHER_COUNTRY = stringPreferencesKey("weather_country")
        val WEATHER_TZ = stringPreferencesKey("weather_timezone")
        val WEATHER_LAT = doublePreferencesKey("weather_lat")
        val WEATHER_LON = doublePreferencesKey("weather_lon")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AUTO_FAILOVER = booleanPreferencesKey("auto_failover_provider")
        val CUSTOM_GEMINI_KEY = stringPreferencesKey("custom_gemini_key")
        val CUSTOM_GROQ_KEY = stringPreferencesKey("custom_groq_key")
        val AUTOMATION_ENABLED = booleanPreferencesKey("automation_enabled")
        val AUTOMATION_PAUSED = booleanPreferencesKey("automation_paused")
        val MSG_WHATSAPP = booleanPreferencesKey("msg_announce_whatsapp")
        val MSG_TELEGRAM = booleanPreferencesKey("msg_announce_telegram")
        val MSG_MESSENGER = booleanPreferencesKey("msg_announce_messenger")
        val MSG_INSTAGRAM = booleanPreferencesKey("msg_announce_instagram")
        val MSG_READ_BODY = booleanPreferencesKey("msg_read_body")
        val CALL_ANNOUNCE = booleanPreferencesKey("call_announce_enabled")
        val CALL_TEMPLATE = stringPreferencesKey("call_announce_template")
        val BAT_ENABLED = booleanPreferencesKey("bat_announce_enabled")
        val BAT_PLUG = booleanPreferencesKey("bat_plug_enabled")
        val BAT_UNPLUG = booleanPreferencesKey("bat_unplug_enabled")
        val BAT_LOW = booleanPreferencesKey("bat_low_enabled")
        val BAT_LOW_PCT = intPreferencesKey("bat_low_pct")
        val BAT_FULL = booleanPreferencesKey("bat_full_enabled")
        val BAT_FULL_PCT = intPreferencesKey("bat_full_pct")
        val BAT_PLUG_TPL = stringPreferencesKey("bat_plug_tpl")
        val BAT_UNPLUG_TPL = stringPreferencesKey("bat_unplug_tpl")
        val BAT_LOW_TPL = stringPreferencesKey("bat_low_tpl")
        val BAT_FULL_TPL = stringPreferencesKey("bat_full_tpl")
        val GH_TOKEN = stringPreferencesKey("github_token")
        val GH_USER = stringPreferencesKey("github_username")
        val GH_AVATAR = stringPreferencesKey("github_avatar_url")
        val GH_REPO = stringPreferencesKey("github_selected_repo")
        val INSTANT_VOICE = booleanPreferencesKey("instant_voice_mode")
    }

    val settings: Flow<AssistantSettings> = context.jarvisDataStore.data.map { prefs ->
        val d = AssistantSettings()
        AssistantSettings(
            assistantName = prefs[Keys.ASSISTANT_NAME] ?: d.assistantName,
            ownerName = prefs[Keys.OWNER_NAME] ?: d.ownerName,
            dashboardTitle = prefs[Keys.DASHBOARD_TITLE] ?: d.dashboardTitle,
            profilePhotoPath = prefs[Keys.PROFILE_PHOTO_PATH] ?: "",
            wakeWord = prefs[Keys.WAKE_WORD] ?: d.wakeWord,
            languageMode = runCatching {
                LanguageMode.valueOf(prefs[Keys.LANGUAGE_MODE] ?: d.languageMode.name)
            }.getOrDefault(d.languageMode),
            voiceStyle = runCatching {
                val saved = VoiceStyle.valueOf(prefs[Keys.VOICE_STYLE] ?: d.voiceStyle.name)
                if (saved == VoiceStyle.CALM || saved == VoiceStyle.CRISP || saved == VoiceStyle.WARM) {
                    VoiceStyle.GEMINI_FEMALE
                } else {
                    saved
                }
            }.getOrDefault(VoiceStyle.GEMINI_FEMALE),
            listeningMode = runCatching {
                ListeningMode.valueOf(prefs[Keys.LISTENING_MODE] ?: d.listeningMode.name)
            }.getOrDefault(d.listeningMode),
            backgroundListeningEnabled = prefs[Keys.BG_LISTENING] ?: d.backgroundListeningEnabled,
            autoSpeakResponses = prefs[Keys.AUTO_SPEAK] ?: d.autoSpeakResponses,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: d.confirmSensitiveActions,
            personalityNote = prefs[Keys.PERSONALITY] ?: d.personalityNote,
            ttsRate = prefs[Keys.TTS_RATE] ?: d.ttsRate,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: d.ttsPitch,
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: "",
            themeId = runCatching {
                AppThemeId.valueOf(prefs[Keys.THEME_ID] ?: d.themeId.name)
            }.getOrDefault(d.themeId),
            weatherCity = prefs[Keys.WEATHER_CITY] ?: d.weatherCity,
            weatherCountry = prefs[Keys.WEATHER_COUNTRY] ?: d.weatherCountry,
            weatherTimezone = prefs[Keys.WEATHER_TZ] ?: d.weatherTimezone,
            weatherLat = prefs[Keys.WEATHER_LAT] ?: d.weatherLat,
            weatherLon = prefs[Keys.WEATHER_LON] ?: d.weatherLon,
            aiProvider = runCatching {
                AiProviderMode.valueOf(prefs[Keys.AI_PROVIDER] ?: d.aiProvider.name)
            }.getOrDefault(d.aiProvider),
            autoFailoverProvider = prefs[Keys.AUTO_FAILOVER] ?: d.autoFailoverProvider,
            customGeminiKey = prefs[Keys.CUSTOM_GEMINI_KEY] ?: "",
            customGroqKey = prefs[Keys.CUSTOM_GROQ_KEY] ?: "",
            automationEnabled = prefs[Keys.AUTOMATION_ENABLED] ?: d.automationEnabled,
            automationPaused = prefs[Keys.AUTOMATION_PAUSED] ?: d.automationPaused,
            msgAnnounceWhatsApp = prefs[Keys.MSG_WHATSAPP] ?: false,
            msgAnnounceTelegram = prefs[Keys.MSG_TELEGRAM] ?: false,
            msgAnnounceMessenger = prefs[Keys.MSG_MESSENGER] ?: false,
            msgAnnounceInstagram = prefs[Keys.MSG_INSTAGRAM] ?: false,
            msgReadBody = prefs[Keys.MSG_READ_BODY] ?: false,
            callAnnounceEnabled = prefs[Keys.CALL_ANNOUNCE] ?: false,
            callAnnounceTemplate = prefs[Keys.CALL_TEMPLATE] ?: d.callAnnounceTemplate,
            batteryAnnounceEnabled = prefs[Keys.BAT_ENABLED] ?: d.batteryAnnounceEnabled,
            batteryPlugEnabled = prefs[Keys.BAT_PLUG] ?: d.batteryPlugEnabled,
            batteryUnplugEnabled = prefs[Keys.BAT_UNPLUG] ?: d.batteryUnplugEnabled,
            batteryLowEnabled = prefs[Keys.BAT_LOW] ?: d.batteryLowEnabled,
            batteryLowPercent = prefs[Keys.BAT_LOW_PCT] ?: d.batteryLowPercent,
            batteryFullEnabled = prefs[Keys.BAT_FULL] ?: d.batteryFullEnabled,
            batteryFullPercent = prefs[Keys.BAT_FULL_PCT] ?: d.batteryFullPercent,
            batteryPlugTemplate = prefs[Keys.BAT_PLUG_TPL] ?: d.batteryPlugTemplate,
            batteryUnplugTemplate = prefs[Keys.BAT_UNPLUG_TPL] ?: d.batteryUnplugTemplate,
            batteryLowTemplate = prefs[Keys.BAT_LOW_TPL] ?: d.batteryLowTemplate,
            batteryFullTemplate = prefs[Keys.BAT_FULL_TPL] ?: d.batteryFullTemplate,
            githubToken = prefs[Keys.GH_TOKEN] ?: "",
            githubUsername = prefs[Keys.GH_USER] ?: "",
            githubAvatarUrl = prefs[Keys.GH_AVATAR] ?: "",
            githubSelectedRepo = prefs[Keys.GH_REPO] ?: "",
            instantVoiceMode = prefs[Keys.INSTANT_VOICE] ?: d.instantVoiceMode
        )
    }

    suspend fun update(transform: (MutableMap<String, Any>) -> Unit) {}

    suspend fun updateAssistantName(name: String) = editString(Keys.ASSISTANT_NAME, name.trim().take(24).ifEmpty { "Taspiya" })
    suspend fun updateOwnerName(name: String) = editString(Keys.OWNER_NAME, name.trim().take(24).ifEmpty { "Boss" })
    suspend fun updateDashboardTitle(title: String) = editString(Keys.DASHBOARD_TITLE, title.trim().take(28).ifEmpty { "Taspiya Ai" })
    suspend fun updateProfilePhotoPath(path: String) = editString(Keys.PROFILE_PHOTO_PATH, path)
    suspend fun updateWakeWord(word: String) = editString(Keys.WAKE_WORD, word.trim().take(32).ifEmpty { "Hey Taspiya" })
    suspend fun updateLanguageMode(mode: LanguageMode) = editString(Keys.LANGUAGE_MODE, mode.name)
    suspend fun updateListeningMode(mode: ListeningMode) = editString(Keys.LISTENING_MODE, mode.name)
    suspend fun updateThemeId(themeId: AppThemeId) = editString(Keys.THEME_ID, themeId.name)
    suspend fun updateAiProvider(mode: AiProviderMode) = editString(Keys.AI_PROVIDER, mode.name)
    suspend fun updateCustomGeminiKey(key: String) = editString(Keys.CUSTOM_GEMINI_KEY, key.trim())
    suspend fun updateCustomGroqKey(key: String) = editString(Keys.CUSTOM_GROQ_KEY, key.trim())
    suspend fun setAutoFailoverProvider(enabled: Boolean) = editBool(Keys.AUTO_FAILOVER, enabled)
    suspend fun setBackgroundListeningEnabled(enabled: Boolean) = editBool(Keys.BG_LISTENING, enabled)
    suspend fun setAutoSpeakResponses(enabled: Boolean) = editBool(Keys.AUTO_SPEAK, enabled)
    suspend fun setConfirmSensitiveActions(enabled: Boolean) = editBool(Keys.CONFIRM_SENSITIVE, enabled)
    suspend fun updatePersonalityNote(note: String) = editString(Keys.PERSONALITY, note.trim().take(280))
    suspend fun updatePreferredVoiceName(voiceName: String) = editString(Keys.PREFERRED_VOICE_NAME, voiceName.trim())

    suspend fun updateWeatherCity(
        city: String,
        country: String,
        lat: Double,
        lon: Double,
        timezone: String
    ) {
        context.jarvisDataStore.edit {
            it[Keys.WEATHER_CITY] = city.trim().ifEmpty { "Dhaka" }
            it[Keys.WEATHER_COUNTRY] = country.trim().ifEmpty { "Bangladesh" }
            it[Keys.WEATHER_TZ] = timezone.trim().ifEmpty { "Asia/Dhaka" }
            it[Keys.WEATHER_LAT] = lat
            it[Keys.WEATHER_LON] = lon
        }
    }

    suspend fun updateVoiceStyle(style: VoiceStyle) {
        context.jarvisDataStore.edit {
            it[Keys.VOICE_STYLE] = style.name
            it[Keys.TTS_RATE] = style.defaultRate
            it[Keys.TTS_PITCH] = style.defaultPitch
        }
    }

    suspend fun updateTtsRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.TTS_RATE] = rate.coerceIn(0.6f, 1.5f) }
    }

    suspend fun updateTtsPitch(pitch: Float) {
        context.jarvisDataStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    suspend fun setAutomationEnabled(enabled: Boolean) = editBool(Keys.AUTOMATION_ENABLED, enabled)
    suspend fun setAutomationPaused(paused: Boolean) = editBool(Keys.AUTOMATION_PAUSED, paused)

    suspend fun setMsgAnnounceWhatsApp(enabled: Boolean) = editBool(Keys.MSG_WHATSAPP, enabled)
    suspend fun setMsgAnnounceTelegram(enabled: Boolean) = editBool(Keys.MSG_TELEGRAM, enabled)
    suspend fun setMsgAnnounceMessenger(enabled: Boolean) = editBool(Keys.MSG_MESSENGER, enabled)
    suspend fun setMsgAnnounceInstagram(enabled: Boolean) = editBool(Keys.MSG_INSTAGRAM, enabled)
    suspend fun setMsgReadBody(enabled: Boolean) = editBool(Keys.MSG_READ_BODY, enabled)
    suspend fun setCallAnnounceEnabled(enabled: Boolean) = editBool(Keys.CALL_ANNOUNCE, enabled)
    suspend fun updateCallAnnounceTemplate(tpl: String) = editString(Keys.CALL_TEMPLATE, tpl)

    suspend fun setBatteryAnnounceEnabled(enabled: Boolean) = editBool(Keys.BAT_ENABLED, enabled)
    suspend fun setBatteryPlugEnabled(enabled: Boolean) = editBool(Keys.BAT_PLUG, enabled)
    suspend fun setBatteryUnplugEnabled(enabled: Boolean) = editBool(Keys.BAT_UNPLUG, enabled)
    suspend fun setBatteryLowEnabled(enabled: Boolean) = editBool(Keys.BAT_LOW, enabled)
    suspend fun setBatteryLowPercent(pct: Int) = editInt(Keys.BAT_LOW_PCT, pct.coerceIn(5, 50))
    suspend fun setBatteryFullEnabled(enabled: Boolean) = editBool(Keys.BAT_FULL, enabled)
    suspend fun setBatteryFullPercent(pct: Int) = editInt(Keys.BAT_FULL_PCT, pct.coerceIn(60, 100))
    suspend fun updateBatteryPlugTemplate(tpl: String) = editString(Keys.BAT_PLUG_TPL, tpl)
    suspend fun updateBatteryUnplugTemplate(tpl: String) = editString(Keys.BAT_UNPLUG_TPL, tpl)
    suspend fun updateBatteryLowTemplate(tpl: String) = editString(Keys.BAT_LOW_TPL, tpl)
    suspend fun updateBatteryFullTemplate(tpl: String) = editString(Keys.BAT_FULL_TPL, tpl)
    suspend fun updateGitHubSession(token: String, username: String, avatarUrl: String) {
        context.jarvisDataStore.edit {
            it[Keys.GH_TOKEN] = token.trim()
            it[Keys.GH_USER] = username.trim()
            it[Keys.GH_AVATAR] = avatarUrl.trim()
        }
    }
    suspend fun updateGitHubSelectedRepo(fullName: String) = editString(Keys.GH_REPO, fullName.trim())
    suspend fun clearGitHubSession() {
        context.jarvisDataStore.edit {
            it[Keys.GH_TOKEN] = ""
            it[Keys.GH_USER] = ""
            it[Keys.GH_AVATAR] = ""
            it[Keys.GH_REPO] = ""
        }
    }
    suspend fun setInstantVoiceMode(enabled: Boolean) = editBool(Keys.INSTANT_VOICE, enabled)

    private suspend fun editString(key: Preferences.Key<String>, value: String) {
        context.jarvisDataStore.edit { it[key] = value }
    }

    private suspend fun editBool(key: Preferences.Key<Boolean>, value: Boolean) {
        context.jarvisDataStore.edit { it[key] = value }
    }

    private suspend fun editInt(key: Preferences.Key<Int>, value: Int) {
        context.jarvisDataStore.edit { it[key] = value }
    }
}

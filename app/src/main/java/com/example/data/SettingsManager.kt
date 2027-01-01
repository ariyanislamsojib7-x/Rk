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
import com.example.ui.theme.AppAppearanceMode
import com.example.ui.theme.AppThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

enum class LanguageMode(val label: String, val code: String) {
    AUTO("Auto (বাংলা + EN + हिन्दी)", "auto"),
    BENGALI("বাংলা (Bengali)", "bn"),
    ENGLISH("English", "en"),
    ARABIC("العربية (Arabic)", "ar"),
    HINDI("हिन्दी (Hindi)", "hi"),
    NEPALI("नेपाली (Nepali)", "ne")
}

enum class PersonalityMode(val label: String, val subtitle: String, val promptHint: String) {
    CARE("Care mode", "Warm, caring & polite companion", "Be warm, gentle, caring, and supportive like a thoughtful friend."),
    BOSS("Boss mode", "Crisp, direct & action-first", "Be crisp, confident, efficient, and action-first with zero fluff."),
    FRIEND("Friend mode", "Casual, playful & friendly", "Be cheerful, casual, friendly, and natural in everyday conversation.")
}

val GEMINI_PREBUILT_VOICES = listOf(
    "Leda" to "Youthful & clear female voice",
    "Aoede" to "Warm natural female voice (Default)",
    "Kore" to "Soft expressive female voice",
    "Zephyr" to "Bright lively female voice",
    "Despina" to "Smooth calm female voice",
    "Callirrhoe" to "Easygoing friendly female voice"
)

enum class CharacterBackground(val label: String, val subtitle: String) {
    PURPLE_ROOM("Galaxy Room", "Purple galaxy ceiling gaming desk"),
    STARLIGHT_BALCONY("Moon Bedroom", "Dreamy bedroom with sleeping kitten"),
    AURORA_STUDIO("Moon Balcony", "Moonlit swing chair & sleeping kitten")
}

enum class CharacterAvatar(val label: String) {
    MAIN_HERO("Tasfia Main"),
    GAMER_GIRL("Gamer Girl"),
    GAMING_LOVE("Gaming Love"),
    GAMING_ZONE("Gaming Zone")
}

enum class VoiceProviderMode(val label: String, val subtitle: String) {
    GEMINI_VOICE("Gemini voice", "Fastest, uses your Gemini API key"),
    ELEVENLABS("ElevenLabs voice", "Custom neural voice (ElevenLabs key)"),
    DEVICE_TTS("Android Device TTS", "Offline system speech fallback")
}

enum class TasfiaPose(val index: Int, val label: String, val moodTag: String) {
    NORMAL(0, "Normal Standing", "Calm & Ready"),
    HAPPY(1, "Happy", "Cheerful"),
    TALKING(2, "Talking", "Speaking"),
    LISTENING(3, "Listening", "Attentive"),
    GREETING(4, "Greeting", "Welcoming"),
    THINKING(5, "Thinking", "Analyzing"),
    RELAXED(6, "Relaxed", "Cozy"),
    SPECIAL(7, "Special", "Sparkling");

    companion object {
        fun fromIndex(index: Int): TasfiaPose = entries.getOrElse(index.coerceIn(0, entries.lastIndex)) { NORMAL }
    }
}

val FEMALE_GEMINI_VOICE_NAMES = GEMINI_PREBUILT_VOICES.map { it.first }.toSet()

fun sanitizeFemaleGeminiVoice(name: String): String {
    val clean = name.trim()
    return FEMALE_GEMINI_VOICE_NAMES.firstOrNull { it.equals(clean, ignoreCase = true) } ?: "Aoede"
}

enum class VoiceStyle(
    val label: String,
    val defaultRate: Float,
    val defaultPitch: Float,
    val preferFemale: Boolean = true,
    val geminiVoiceName: String = "Aoede"
) {
    GEMINI_FEMALE("Gemini Aoede (রিয়েল মেয়ে)", 1.0f, 1.0f, preferFemale = true, geminiVoiceName = "Aoede"),
    GEMINI_FEMALE_WARM("Gemini Kore (নরম মেয়ে)", 1.0f, 1.0f, preferFemale = true, geminiVoiceName = "Kore"),
    GEMINI_FEMALE_BRIGHT("Gemini Zephyr (মিষ্টি মেয়ে)", 1.02f, 1.02f, preferFemale = true, geminiVoiceName = "Zephyr"),
    GEMINI_FEMALE_CLEAR("Gemini Leda (স্পষ্ট মেয়ে)", 1.0f, 1.0f, preferFemale = true, geminiVoiceName = "Leda"),
    FEMALE_PRO("Smart Female (ফাস্ট মেয়ে কণ্ঠ)", 1.04f, 1.08f, preferFemale = true, geminiVoiceName = "Aoede")
}

enum class ListeningMode(val label: String, val description: String) {
    PUSH_TO_TALK("Tap to Speak", "Mic activates only when you tap the mic button."),
    CONTINUOUS("Continuous Chat", "Stays listening continuously across replies & background."),
    WAKE_WORD_FOREGROUND("Wake Word Service", "Requires explicit foreground mic notification.")
}

enum class AiProviderMode(val label: String, val subtitle: String) {
    FIREBASE_GEMINI("Gemini API Key", "Direct REST API • Paste your key"),
    CUSTOM_GROQ("Groq AI", "Fast open models (optional key)")
}

data class AssistantSettings(
    val assistantName: String = "Tasfiya",
    val ownerName: String = "Boss",
    val dashboardTitle: String = "Tasfiya Ai",
    val profilePhotoPath: String = "",
    val wakeWord: String = "Hey Tasfiya",
    val sleepWord: String = "Sleep Tasfiya",
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val voiceStyle: VoiceStyle = VoiceStyle.GEMINI_FEMALE,
    val voiceProvider: VoiceProviderMode = VoiceProviderMode.GEMINI_VOICE,
    val listeningMode: ListeningMode = ListeningMode.CONTINUOUS,
    val backgroundListeningEnabled: Boolean = false,
    val overlayBubbleEnabled: Boolean = false,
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
    val instantVoiceMode: Boolean = true,
    // Appearance & Theme Mode (Dark / Light / System)
    val appearanceMode: AppAppearanceMode = AppAppearanceMode.DARK,
    // 8-Pose Character Studio Customization
    val characterPoseIndex: Int = 0,
    val characterBackground: CharacterBackground = CharacterBackground.PURPLE_ROOM,
    val characterAvatar: CharacterAvatar = CharacterAvatar.MAIN_HERO,
    val characterAnimSpeed: Float = 1.0f,
    val characterScale: Float = 1.0f,
    val characterOpacity: Float = 1.0f,
    val characterIdleAnim: Boolean = true,
    val characterGreetingAnim: Boolean = true,
    val characterVisible: Boolean = true,
    // Optional ElevenLabs & Model Config
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
    val elevenLabsModelId: String = "eleven_v3",
    // Optional Cartesia AI (Voice Recorder voice synthesis/conversion + multi-key & credit tracking)
    val cartesiaApiKey: String = "",
    val cartesiaVoiceId: String = "",
    val cartesiaVoiceName: String = "",
    val cartesiaVerified: Boolean = false,
    val cartesiaSavedVoicesJson: String = "",
    val cartesiaSavedKeysJson: String = "",
    val cartesiaActiveKeyId: String = "",
    val cartesiaCreditLogJson: String = "",
    val selectedGeminiVoiceName: String = "Aoede",
    val geminiModelId: String = "gemini-3.8-flash",
    val geminiKeyVerified: Boolean = false,
    val detectedGeminiModels: String = "",
    val geminiTtsModelId: String = "gemini-2.5-flash-preview-tts",
    val customInstructions: String = "",
    val onboardingCompleted: Boolean = false,
    val permissionsSetupCompleted: Boolean = false,
    // Preferences & Daily Routine
    val personalityMode: PersonalityMode = PersonalityMode.CARE,
    val replyDelaySeconds: Int = 0,
    val replyLimit: Int = 0,
    val defaultCountryCode: String = "880",
    val wakeSleepEnabled: Boolean = true,
    val dailyRoutineBreakfast: Boolean = false,
    val dailyRoutineLunch: Boolean = false,
    val dailyRoutineDinner: Boolean = false,
    val dailyRoutineLateNight: Boolean = false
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
        val OVERLAY_BUBBLE_ENABLED = booleanPreferencesKey("overlay_bubble_enabled")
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
        val SLEEP_WORD = stringPreferencesKey("sleep_word")
        val VOICE_PROVIDER = stringPreferencesKey("voice_provider")
        val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val CHAR_POSE = intPreferencesKey("char_pose_index")
        val CHAR_BG = stringPreferencesKey("char_background")
        val CHAR_AVATAR = stringPreferencesKey("char_avatar")
        val CHAR_ANIM_SPEED = floatPreferencesKey("char_anim_speed")
        val CHAR_SCALE = floatPreferencesKey("char_scale")
        val CHAR_OPACITY = floatPreferencesKey("char_opacity")
        val CHAR_IDLE_ANIM = booleanPreferencesKey("char_idle_anim")
        val CHAR_GREET_ANIM = booleanPreferencesKey("char_greeting_anim")
        val CHAR_VISIBLE = booleanPreferencesKey("char_visible")
        val ELEVEN_KEY = stringPreferencesKey("elevenlabs_api_key")
        val ELEVEN_VOICE = stringPreferencesKey("elevenlabs_voice_id")
        val ELEVEN_MODEL = stringPreferencesKey("elevenlabs_model_id")
        val CARTESIA_KEY = stringPreferencesKey("cartesia_api_key")
        val CARTESIA_VOICE_ID = stringPreferencesKey("cartesia_voice_id")
        val CARTESIA_VOICE_NAME = stringPreferencesKey("cartesia_voice_name")
        val CARTESIA_VERIFIED = booleanPreferencesKey("cartesia_verified")
        val CARTESIA_SAVED_VOICES = stringPreferencesKey("cartesia_saved_voices_json")
        val CARTESIA_SAVED_KEYS = stringPreferencesKey("cartesia_saved_keys_json")
        val CARTESIA_ACTIVE_KEY_ID = stringPreferencesKey("cartesia_active_key_id")
        val CARTESIA_CREDIT_LOG = stringPreferencesKey("cartesia_credit_log_json")
        val GEMINI_VOICE_NAME = stringPreferencesKey("selected_gemini_voice_name")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model_id")
        val GEMINI_KEY_VERIFIED = booleanPreferencesKey("gemini_key_verified")
        val GEMINI_DETECTED_MODELS = stringPreferencesKey("gemini_detected_models")
        val GEMINI_TTS_MODEL = stringPreferencesKey("gemini_tts_model_id")
        val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val PERMISSIONS_SETUP_DONE = booleanPreferencesKey("permissions_setup_completed")
        val PERSONALITY_MODE = stringPreferencesKey("personality_mode")
        val REPLY_DELAY_SEC = intPreferencesKey("reply_delay_seconds")
        val REPLY_LIMIT = intPreferencesKey("reply_limit")
        val COUNTRY_CODE = stringPreferencesKey("default_country_code")
        val WAKE_SLEEP_ENABLED = booleanPreferencesKey("wake_sleep_enabled")
        val ROUTINE_BREAKFAST = booleanPreferencesKey("routine_breakfast")
        val ROUTINE_LUNCH = booleanPreferencesKey("routine_lunch")
        val ROUTINE_DINNER = booleanPreferencesKey("routine_dinner")
        val ROUTINE_LATE_NIGHT = booleanPreferencesKey("routine_late_night")
    }

    val settings: Flow<AssistantSettings> = context.jarvisDataStore.data.map { prefs ->
        val d = AssistantSettings()
        val rawAssistant = prefs[Keys.ASSISTANT_NAME] ?: d.assistantName
        val rawTitle = prefs[Keys.DASHBOARD_TITLE] ?: d.dashboardTitle
        val rawWake = prefs[Keys.WAKE_WORD] ?: d.wakeWord
        AssistantSettings(
            assistantName = if (rawAssistant.equals("Taspiya", true) || rawAssistant.equals("Tasfia", true) || rawAssistant.equals("Jarvis", true)) "Tasfiya" else rawAssistant,
            ownerName = prefs[Keys.OWNER_NAME] ?: d.ownerName,
            dashboardTitle = if (rawTitle.equals("Taspiya Ai", true) || rawTitle.equals("TASFIA AI", true) || rawTitle.equals("Jarvis Ultimate", true)) "Tasfiya Ai" else rawTitle,
            profilePhotoPath = prefs[Keys.PROFILE_PHOTO_PATH] ?: "",
            wakeWord = if (rawWake.equals("Hey Taspiya", true) || rawWake.equals("Hey Tasfia", true) || rawWake.equals("Hey Jarvis", true)) "Hey Tasfiya" else rawWake,
            sleepWord = prefs[Keys.SLEEP_WORD] ?: d.sleepWord,
            languageMode = runCatching {
                LanguageMode.valueOf(prefs[Keys.LANGUAGE_MODE] ?: d.languageMode.name)
            }.getOrDefault(d.languageMode),
            voiceStyle = runCatching {
                val rawStyle = prefs[Keys.VOICE_STYLE] ?: d.voiceStyle.name
                VoiceStyle.entries.firstOrNull { it.name == rawStyle } ?: VoiceStyle.GEMINI_FEMALE
            }.getOrDefault(VoiceStyle.GEMINI_FEMALE),
            voiceProvider = runCatching {
                val parsed = VoiceProviderMode.valueOf(prefs[Keys.VOICE_PROVIDER] ?: d.voiceProvider.name)
                if (parsed == VoiceProviderMode.DEVICE_TTS) VoiceProviderMode.GEMINI_VOICE else parsed
            }.getOrDefault(VoiceProviderMode.GEMINI_VOICE),
            listeningMode = runCatching {
                ListeningMode.valueOf(prefs[Keys.LISTENING_MODE] ?: d.listeningMode.name)
            }.getOrDefault(d.listeningMode),
            backgroundListeningEnabled = prefs[Keys.BG_LISTENING] ?: d.backgroundListeningEnabled,
            overlayBubbleEnabled = prefs[Keys.OVERLAY_BUBBLE_ENABLED] ?: d.overlayBubbleEnabled,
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
            batteryPlugTemplate = sanitizeBatteryTemplate(prefs[Keys.BAT_PLUG_TPL], d.batteryPlugTemplate),
            batteryUnplugTemplate = sanitizeBatteryTemplate(prefs[Keys.BAT_UNPLUG_TPL], d.batteryUnplugTemplate),
            batteryLowTemplate = sanitizeBatteryTemplate(prefs[Keys.BAT_LOW_TPL], d.batteryLowTemplate),
            batteryFullTemplate = sanitizeBatteryTemplate(prefs[Keys.BAT_FULL_TPL], d.batteryFullTemplate),
            githubToken = prefs[Keys.GH_TOKEN] ?: "",
            githubUsername = prefs[Keys.GH_USER] ?: "",
            githubAvatarUrl = prefs[Keys.GH_AVATAR] ?: "",
            githubSelectedRepo = prefs[Keys.GH_REPO] ?: "",
            instantVoiceMode = prefs[Keys.INSTANT_VOICE] ?: d.instantVoiceMode,
            appearanceMode = runCatching {
                AppAppearanceMode.valueOf(prefs[Keys.APPEARANCE_MODE] ?: d.appearanceMode.name)
            }.getOrDefault(d.appearanceMode),
            characterPoseIndex = prefs[Keys.CHAR_POSE] ?: d.characterPoseIndex,
            characterBackground = runCatching {
                CharacterBackground.valueOf(prefs[Keys.CHAR_BG] ?: d.characterBackground.name)
            }.getOrDefault(d.characterBackground),
            characterAvatar = runCatching {
                CharacterAvatar.valueOf(prefs[Keys.CHAR_AVATAR] ?: d.characterAvatar.name)
            }.getOrDefault(d.characterAvatar),
            characterAnimSpeed = (prefs[Keys.CHAR_ANIM_SPEED] ?: d.characterAnimSpeed).coerceIn(0.4f, 2.0f),
            characterScale = (prefs[Keys.CHAR_SCALE] ?: d.characterScale).coerceIn(0.75f, 1.25f),
            characterOpacity = (prefs[Keys.CHAR_OPACITY] ?: d.characterOpacity).coerceIn(0.35f, 1.0f),
            characterIdleAnim = prefs[Keys.CHAR_IDLE_ANIM] ?: d.characterIdleAnim,
            characterGreetingAnim = prefs[Keys.CHAR_GREET_ANIM] ?: d.characterGreetingAnim,
            characterVisible = prefs[Keys.CHAR_VISIBLE] ?: d.characterVisible,
            elevenLabsApiKey = prefs[Keys.ELEVEN_KEY] ?: "",
            elevenLabsVoiceId = prefs[Keys.ELEVEN_VOICE] ?: d.elevenLabsVoiceId,
            elevenLabsModelId = prefs[Keys.ELEVEN_MODEL] ?: d.elevenLabsModelId,
            cartesiaApiKey = prefs[Keys.CARTESIA_KEY] ?: "",
            cartesiaVoiceId = prefs[Keys.CARTESIA_VOICE_ID] ?: "",
            cartesiaVoiceName = prefs[Keys.CARTESIA_VOICE_NAME] ?: "",
            cartesiaVerified = prefs[Keys.CARTESIA_VERIFIED] ?: false,
            cartesiaSavedVoicesJson = prefs[Keys.CARTESIA_SAVED_VOICES] ?: "",
            cartesiaSavedKeysJson = prefs[Keys.CARTESIA_SAVED_KEYS] ?: "",
            cartesiaActiveKeyId = prefs[Keys.CARTESIA_ACTIVE_KEY_ID] ?: "",
            cartesiaCreditLogJson = prefs[Keys.CARTESIA_CREDIT_LOG] ?: "",
            selectedGeminiVoiceName = sanitizeFemaleGeminiVoice(prefs[Keys.GEMINI_VOICE_NAME] ?: d.selectedGeminiVoiceName),
            geminiModelId = prefs[Keys.GEMINI_MODEL] ?: d.geminiModelId,
            geminiKeyVerified = prefs[Keys.GEMINI_KEY_VERIFIED] ?: false,
            detectedGeminiModels = prefs[Keys.GEMINI_DETECTED_MODELS] ?: "",
            geminiTtsModelId = prefs[Keys.GEMINI_TTS_MODEL] ?: d.geminiTtsModelId,
            customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS] ?: "",
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            permissionsSetupCompleted = prefs[Keys.PERMISSIONS_SETUP_DONE] ?: false,
            personalityMode = runCatching {
                PersonalityMode.valueOf(prefs[Keys.PERSONALITY_MODE] ?: d.personalityMode.name)
            }.getOrDefault(d.personalityMode),
            replyDelaySeconds = prefs[Keys.REPLY_DELAY_SEC] ?: d.replyDelaySeconds,
            replyLimit = prefs[Keys.REPLY_LIMIT] ?: d.replyLimit,
            defaultCountryCode = prefs[Keys.COUNTRY_CODE] ?: d.defaultCountryCode,
            wakeSleepEnabled = prefs[Keys.WAKE_SLEEP_ENABLED] ?: d.wakeSleepEnabled,
            dailyRoutineBreakfast = prefs[Keys.ROUTINE_BREAKFAST] ?: false,
            dailyRoutineLunch = prefs[Keys.ROUTINE_LUNCH] ?: false,
            dailyRoutineDinner = prefs[Keys.ROUTINE_DINNER] ?: false,
            dailyRoutineLateNight = prefs[Keys.ROUTINE_LATE_NIGHT] ?: false
        )
    }

    suspend fun update(transform: (MutableMap<String, Any>) -> Unit) {}

    suspend fun updateAssistantName(name: String) = editString(Keys.ASSISTANT_NAME, name.trim().take(24).ifEmpty { "Tasfiya" })
    suspend fun updateOwnerName(name: String) = editString(Keys.OWNER_NAME, name.trim().take(24).ifEmpty { "Boss" })
    suspend fun updateDashboardTitle(title: String) = editString(Keys.DASHBOARD_TITLE, title.trim().take(28).ifEmpty { "Tasfiya Ai" })
    suspend fun updateProfilePhotoPath(path: String) = editString(Keys.PROFILE_PHOTO_PATH, path)
    suspend fun updateWakeWord(word: String) = editString(Keys.WAKE_WORD, word.trim().take(32).ifEmpty { "Hey Tasfiya" })
    suspend fun updateLanguageMode(mode: LanguageMode) = editString(Keys.LANGUAGE_MODE, mode.name)
    suspend fun updateListeningMode(mode: ListeningMode) = editString(Keys.LISTENING_MODE, mode.name)
    suspend fun updateThemeId(themeId: AppThemeId) = editString(Keys.THEME_ID, themeId.name)
    suspend fun updateAiProvider(mode: AiProviderMode) = editString(Keys.AI_PROVIDER, mode.name)
    suspend fun updateCustomGeminiKey(key: String) = editString(Keys.CUSTOM_GEMINI_KEY, key.trim())
    suspend fun updateCustomGroqKey(key: String) = editString(Keys.CUSTOM_GROQ_KEY, key.trim())
    suspend fun setAutoFailoverProvider(enabled: Boolean) = editBool(Keys.AUTO_FAILOVER, enabled)
    suspend fun setBackgroundListeningEnabled(enabled: Boolean) = editBool(Keys.BG_LISTENING, enabled)
    suspend fun setOverlayBubbleEnabled(enabled: Boolean) = editBool(Keys.OVERLAY_BUBBLE_ENABLED, enabled)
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
    suspend fun updateSleepWord(word: String) = editString(Keys.SLEEP_WORD, word.trim().take(32).ifEmpty { "Sleep Tasfiya" })
    suspend fun updateVoiceProvider(mode: VoiceProviderMode) = editString(Keys.VOICE_PROVIDER, mode.name)
    suspend fun updateAppearanceMode(mode: AppAppearanceMode) = editString(Keys.APPEARANCE_MODE, mode.name)
    suspend fun updateCharacterPose(index: Int) = editInt(Keys.CHAR_POSE, index.coerceIn(0, 7))
    suspend fun updateCharacterBackground(bg: CharacterBackground) = editString(Keys.CHAR_BG, bg.name)
    suspend fun updateCharacterAvatar(avatar: CharacterAvatar) = editString(Keys.CHAR_AVATAR, avatar.name)
    suspend fun updateCharacterAnimSpeed(speed: Float) = context.jarvisDataStore.edit { it[Keys.CHAR_ANIM_SPEED] = speed.coerceIn(0.4f, 2.0f) }
    suspend fun updateCharacterScale(scale: Float) = context.jarvisDataStore.edit { it[Keys.CHAR_SCALE] = scale.coerceIn(0.75f, 1.25f) }
    suspend fun updateCharacterOpacity(alpha: Float) = context.jarvisDataStore.edit { it[Keys.CHAR_OPACITY] = alpha.coerceIn(0.35f, 1.0f) }
    suspend fun setCharacterIdleAnim(enabled: Boolean) = editBool(Keys.CHAR_IDLE_ANIM, enabled)
    suspend fun setCharacterGreetingAnim(enabled: Boolean) = editBool(Keys.CHAR_GREET_ANIM, enabled)
    suspend fun setCharacterVisible(enabled: Boolean) = editBool(Keys.CHAR_VISIBLE, enabled)
    suspend fun updateElevenLabsApiKey(key: String) = editString(Keys.ELEVEN_KEY, key.trim())
    suspend fun updateElevenLabsVoiceId(voiceId: String) = editString(Keys.ELEVEN_VOICE, voiceId.trim().ifEmpty { "EXAVITQu4vr4xnSDxMaL" })
    suspend fun updateElevenLabsModelId(modelId: String) = editString(Keys.ELEVEN_MODEL, modelId.trim().ifEmpty { "eleven_v3" })
    suspend fun saveCartesiaSession(
        apiKey: String,
        voiceId: String,
        voiceName: String,
        verified: Boolean,
        language: String = ""
    ) {
        val cleanKey = apiKey.trim()
        val cleanId = voiceId.trim()
        val cleanName = voiceName.trim()
        context.jarvisDataStore.edit {
            it[Keys.CARTESIA_KEY] = cleanKey
            it[Keys.CARTESIA_VOICE_ID] = cleanId
            it[Keys.CARTESIA_VOICE_NAME] = cleanName
            it[Keys.CARTESIA_VERIFIED] = verified
            if (verified && cleanId.isNotBlank()) {
                val existing = deserializeCartesiaVoices(it[Keys.CARTESIA_SAVED_VOICES].orEmpty()).toMutableList()
                val idx = existing.indexOfFirst { p -> p.id.equals(cleanId, ignoreCase = true) }
                val updatedPreset = CartesiaVoicePreset(
                    id = cleanId,
                    name = cleanName.ifBlank { "Cartesia Voice" },
                    language = language.trim()
                )
                if (idx >= 0) {
                    existing[idx] = updatedPreset
                } else {
                    existing.add(updatedPreset)
                }
                it[Keys.CARTESIA_SAVED_VOICES] = serializeCartesiaVoices(existing)
            }
            if (cleanKey.isNotBlank()) {
                val keys = deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty()).toMutableList()
                val existingKeyIdx = keys.indexOfFirst { k -> k.apiKey == cleanKey }
                if (existingKeyIdx < 0) {
                    val newId = "ck_${System.currentTimeMillis().toString(36)}"
                    keys.add(
                        CartesiaApiKeyPreset(
                            id = newId,
                            label = "Key ${keys.size + 1}",
                            apiKey = cleanKey
                        )
                    )
                    it[Keys.CARTESIA_SAVED_KEYS] = serializeCartesiaKeys(keys)
                    it[Keys.CARTESIA_ACTIVE_KEY_ID] = newId
                } else {
                    it[Keys.CARTESIA_ACTIVE_KEY_ID] = keys[existingKeyIdx].id
                }
            }
        }
    }
    suspend fun addOrUpdateCartesiaKey(
        preset: CartesiaApiKeyPreset,
        setActive: Boolean = true,
        creditDelta: Long = 0L,
        logNote: String? = null
    ) {
        val cleanKey = preset.apiKey.trim()
        if (cleanKey.isBlank()) return
        context.jarvisDataStore.edit {
            val list = deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty()).toMutableList()
            val existingIdx = list.indexOfFirst { k -> k.id == preset.id || k.apiKey == cleanKey }
            val normalized = preset.copy(
                id = if (existingIdx >= 0) list[existingIdx].id else preset.id.ifBlank { "ck_${System.currentTimeMillis().toString(36)}" },
                label = preset.label.trim().ifBlank { "Key ${if (existingIdx >= 0) existingIdx + 1 else list.size + 1}" },
                apiKey = cleanKey,
                adminKey = preset.adminKey.trim()
            )
            if (existingIdx >= 0) {
                list[existingIdx] = normalized
            } else {
                list.add(normalized)
            }
            it[Keys.CARTESIA_SAVED_KEYS] = serializeCartesiaKeys(list)
            if (setActive || it[Keys.CARTESIA_ACTIVE_KEY_ID].isNullOrBlank()) {
                it[Keys.CARTESIA_ACTIVE_KEY_ID] = normalized.id
                it[Keys.CARTESIA_KEY] = normalized.apiKey
            }
            if (!logNote.isNullOrBlank()) {
                val logs = deserializeCartesiaCreditLogs(it[Keys.CARTESIA_CREDIT_LOG].orEmpty()).toMutableList()
                logs.add(
                    0,
                    CartesiaCreditEvent(
                        timestampMs = System.currentTimeMillis(),
                        keyLabel = normalized.label,
                        delta = creditDelta,
                        balanceAfter = normalized.remainingCredits,
                        note = logNote
                    )
                )
                it[Keys.CARTESIA_CREDIT_LOG] = serializeCartesiaCreditLogs(logs.take(25))
            }
        }
    }
    suspend fun selectCartesiaKey(keyId: String) {
        context.jarvisDataStore.edit {
            val list = deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty())
            val found = list.firstOrNull { k -> k.id == keyId } ?: return@edit
            it[Keys.CARTESIA_ACTIVE_KEY_ID] = found.id
            it[Keys.CARTESIA_KEY] = found.apiKey
            if (it[Keys.CARTESIA_VOICE_ID].orEmpty().isNotBlank()) {
                it[Keys.CARTESIA_VERIFIED] = true
            }
        }
    }
    suspend fun removeCartesiaKey(keyId: String) {
        context.jarvisDataStore.edit {
            val remaining = deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty())
                .filterNot { k -> k.id == keyId }
            it[Keys.CARTESIA_SAVED_KEYS] = serializeCartesiaKeys(remaining)
            val activeId = it[Keys.CARTESIA_ACTIVE_KEY_ID].orEmpty()
            if (activeId == keyId) {
                val next = remaining.firstOrNull()
                if (next != null) {
                    it[Keys.CARTESIA_ACTIVE_KEY_ID] = next.id
                    it[Keys.CARTESIA_KEY] = next.apiKey
                } else {
                    it[Keys.CARTESIA_ACTIVE_KEY_ID] = ""
                    it[Keys.CARTESIA_KEY] = ""
                    it[Keys.CARTESIA_VERIFIED] = false
                }
            }
        }
    }
    suspend fun adjustCartesiaCredits(
        keyId: String,
        amount: Long,
        isAddAmount: Boolean,
        newAdminKey: String? = null
    ) {
        context.jarvisDataStore.edit {
            val list = deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty()).toMutableList()
            val idx = list.indexOfFirst { k -> k.id == keyId }
            if (idx < 0) return@edit
            val cur = list[idx]
            val prevRemaining = cur.remainingCredits
            val updatedRemaining = if (isAddAmount) {
                if (prevRemaining >= 0L) (prevRemaining + amount).coerceAtLeast(0L) else amount.coerceAtLeast(0L)
            } else {
                amount.coerceAtLeast(0L)
            }
            val delta = when {
                isAddAmount -> amount
                prevRemaining >= 0L -> updatedRemaining - prevRemaining
                else -> updatedRemaining
            }
            val updatedInitial = if (isAddAmount) {
                if (cur.initialCredits >= 0L) cur.initialCredits + amount else updatedRemaining
            } else {
                if (cur.initialCredits < 0L || updatedRemaining > cur.initialCredits) updatedRemaining else cur.initialCredits
            }
            val updated = cur.copy(
                adminKey = newAdminKey?.trim() ?: cur.adminKey,
                initialCredits = updatedInitial,
                remainingCredits = updatedRemaining,
                isLiveSynced = false,
                lastSyncedAt = System.currentTimeMillis(),
                lastError = ""
            )
            list[idx] = updated
            it[Keys.CARTESIA_SAVED_KEYS] = serializeCartesiaKeys(list)
            val logs = deserializeCartesiaCreditLogs(it[Keys.CARTESIA_CREDIT_LOG].orEmpty()).toMutableList()
            logs.add(
                0,
                CartesiaCreditEvent(
                    timestampMs = System.currentTimeMillis(),
                    keyLabel = updated.label,
                    delta = delta,
                    balanceAfter = updatedRemaining,
                    note = if (isAddAmount) "Added credits (+$amount)" else "Balance updated"
                )
            )
            it[Keys.CARTESIA_CREDIT_LOG] = serializeCartesiaCreditLogs(logs.take(25))
        }
    }
    suspend fun applyCartesiaLiveBalance(
        keyId: String,
        remainingCredits: Long,
        agentCents: Long = -1L,
        errorText: String = ""
    ) {
        context.jarvisDataStore.edit {
            val list = deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty()).toMutableList()
            val idx = list.indexOfFirst { k -> k.id == keyId }
            if (idx < 0) return@edit
            val cur = list[idx]
            if (remainingCredits < 0L) {
                list[idx] = cur.copy(lastError = errorText.take(120), lastSyncedAt = System.currentTimeMillis())
                it[Keys.CARTESIA_SAVED_KEYS] = serializeCartesiaKeys(list)
                return@edit
            }
            val prev = cur.remainingCredits
            val delta = if (prev >= 0L) remainingCredits - prev else 0L
            val nextUsed = if (delta < 0L) cur.usedCredits + (-delta) else cur.usedCredits
            val nextInitial = if (cur.initialCredits < 0L || remainingCredits > cur.initialCredits) remainingCredits else cur.initialCredits
            val updated = cur.copy(
                initialCredits = nextInitial,
                remainingCredits = remainingCredits,
                usedCredits = nextUsed,
                lastDeducted = if (delta < 0L) -delta else cur.lastDeducted,
                remainingAgentCents = if (agentCents >= 0L) agentCents else cur.remainingAgentCents,
                isLiveSynced = true,
                lastSyncedAt = System.currentTimeMillis(),
                lastError = ""
            )
            list[idx] = updated
            it[Keys.CARTESIA_SAVED_KEYS] = serializeCartesiaKeys(list)
            val logs = deserializeCartesiaCreditLogs(it[Keys.CARTESIA_CREDIT_LOG].orEmpty()).toMutableList()
            val note = when {
                prev < 0L -> "Live balance synced"
                delta > 0L -> "Live refill / added (+$delta)"
                delta < 0L -> "Live sync deducted ($delta)"
                else -> "Live sync (no change)"
            }
            logs.add(
                0,
                CartesiaCreditEvent(
                    timestampMs = System.currentTimeMillis(),
                    keyLabel = updated.label,
                    delta = delta,
                    balanceAfter = remainingCredits,
                    note = note
                )
            )
            it[Keys.CARTESIA_CREDIT_LOG] = serializeCartesiaCreditLogs(logs.take(25))
        }
    }
    suspend fun recordCartesiaGenerationUsage(
        apiKey: String,
        estimatedDeducted: Long,
        charCount: Int,
        liveRemaining: Long? = null,
        agentCents: Long = -1L
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return
        context.jarvisDataStore.edit {
            val list = deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty()).toMutableList()
            var idx = list.indexOfFirst { k -> k.apiKey == cleanKey }
            if (idx < 0) {
                val created = CartesiaApiKeyPreset(
                    id = "ck_${System.currentTimeMillis().toString(36)}",
                    label = "Key ${list.size + 1}",
                    apiKey = cleanKey
                )
                list.add(created)
                idx = list.lastIndex
                it[Keys.CARTESIA_ACTIVE_KEY_ID] = created.id
            }
            val cur = list[idx]
            val prev = cur.remainingCredits
            val deducted: Long
            val nextRemaining: Long
            val isLive: Boolean
            if (liveRemaining != null && liveRemaining >= 0L) {
                deducted = if (prev >= 0L && prev >= liveRemaining) prev - liveRemaining else estimatedDeducted.coerceAtLeast(0L)
                nextRemaining = liveRemaining
                isLive = true
            } else {
                deducted = estimatedDeducted.coerceAtLeast(0L)
                nextRemaining = if (prev >= 0L) (prev - deducted).coerceAtLeast(0L) else -1L
                isLive = cur.isLiveSynced
            }
            val updated = cur.copy(
                remainingCredits = nextRemaining,
                usedCredits = cur.usedCredits + deducted,
                lastDeducted = deducted,
                remainingAgentCents = if (agentCents >= 0L) agentCents else cur.remainingAgentCents,
                isLiveSynced = isLive,
                lastSyncedAt = System.currentTimeMillis(),
                lastError = ""
            )
            list[idx] = updated
            it[Keys.CARTESIA_SAVED_KEYS] = serializeCartesiaKeys(list)
            val logs = deserializeCartesiaCreditLogs(it[Keys.CARTESIA_CREDIT_LOG].orEmpty()).toMutableList()
            logs.add(
                0,
                CartesiaCreditEvent(
                    timestampMs = System.currentTimeMillis(),
                    keyLabel = updated.label,
                    delta = -deducted,
                    balanceAfter = nextRemaining,
                    note = if (isLive && liveRemaining != null) "Voice gen ($charCount chars, live)" else "Voice gen ($charCount chars)"
                )
            )
            it[Keys.CARTESIA_CREDIT_LOG] = serializeCartesiaCreditLogs(logs.take(25))
        }
    }
    suspend fun selectCartesiaVoice(voiceId: String, voiceName: String) {
        val cleanId = voiceId.trim()
        if (cleanId.isBlank()) return
        context.jarvisDataStore.edit {
            it[Keys.CARTESIA_VOICE_ID] = cleanId
            it[Keys.CARTESIA_VOICE_NAME] = voiceName.trim().ifBlank { "Cartesia Voice" }
            if (!it[Keys.CARTESIA_KEY].isNullOrBlank() || deserializeCartesiaKeys(it[Keys.CARTESIA_SAVED_KEYS].orEmpty()).isNotEmpty()) {
                it[Keys.CARTESIA_VERIFIED] = true
            }
        }
    }
    suspend fun removeCartesiaVoice(voiceId: String) {
        val cleanId = voiceId.trim()
        context.jarvisDataStore.edit {
            val remaining = deserializeCartesiaVoices(it[Keys.CARTESIA_SAVED_VOICES].orEmpty())
                .filterNot { p -> p.id.equals(cleanId, ignoreCase = true) }
            it[Keys.CARTESIA_SAVED_VOICES] = serializeCartesiaVoices(remaining)
            val currentId = it[Keys.CARTESIA_VOICE_ID].orEmpty()
            if (currentId.equals(cleanId, ignoreCase = true)) {
                val next = remaining.firstOrNull()
                if (next != null) {
                    it[Keys.CARTESIA_VOICE_ID] = next.id
                    it[Keys.CARTESIA_VOICE_NAME] = next.name
                } else {
                    it[Keys.CARTESIA_VOICE_ID] = ""
                    it[Keys.CARTESIA_VOICE_NAME] = ""
                    it[Keys.CARTESIA_VERIFIED] = false
                }
            }
        }
    }
    suspend fun clearCartesiaSession() {
        context.jarvisDataStore.edit {
            it[Keys.CARTESIA_KEY] = ""
            it[Keys.CARTESIA_VOICE_ID] = ""
            it[Keys.CARTESIA_VOICE_NAME] = ""
            it[Keys.CARTESIA_VERIFIED] = false
            it[Keys.CARTESIA_SAVED_VOICES] = ""
            it[Keys.CARTESIA_SAVED_KEYS] = ""
            it[Keys.CARTESIA_ACTIVE_KEY_ID] = ""
            it[Keys.CARTESIA_CREDIT_LOG] = ""
        }
    }
    suspend fun updateSelectedGeminiVoiceName(name: String) = editString(Keys.GEMINI_VOICE_NAME, sanitizeFemaleGeminiVoice(name))
    suspend fun updateGeminiModelId(modelId: String) = editString(Keys.GEMINI_MODEL, modelId.trim().removePrefix("models/").ifEmpty { "gemini-3.8-flash" })
    suspend fun saveVerifiedGeminiSession(
        apiKey: String,
        activeModelId: String,
        ttsModelId: String,
        serializedModels: String
    ) {
        context.jarvisDataStore.edit {
            it[Keys.CUSTOM_GEMINI_KEY] = apiKey.trim()
            it[Keys.GEMINI_KEY_VERIFIED] = true
            it[Keys.GEMINI_MODEL] = activeModelId.trim().removePrefix("models/").ifEmpty { "gemini-3.8-flash" }
            it[Keys.GEMINI_TTS_MODEL] = ttsModelId.trim().removePrefix("models/").ifEmpty { "gemini-2.5-flash-preview-tts" }
            it[Keys.GEMINI_DETECTED_MODELS] = serializedModels
        }
    }
    suspend fun clearGeminiVerification(clearKey: Boolean = false) {
        context.jarvisDataStore.edit {
            it[Keys.GEMINI_KEY_VERIFIED] = false
            if (clearKey) {
                it[Keys.CUSTOM_GEMINI_KEY] = ""
                it[Keys.GEMINI_DETECTED_MODELS] = ""
            }
        }
    }
    suspend fun updateCustomInstructions(text: String) = editString(Keys.CUSTOM_INSTRUCTIONS, text.trim().take(600))
    suspend fun setOnboardingCompleted(done: Boolean) = editBool(Keys.ONBOARDING_DONE, done)
    suspend fun setPermissionsSetupCompleted(done: Boolean) = editBool(Keys.PERMISSIONS_SETUP_DONE, done)
    suspend fun updatePersonalityMode(mode: PersonalityMode) = editString(Keys.PERSONALITY_MODE, mode.name)
    suspend fun updateReplyDelaySeconds(seconds: Int) = editInt(Keys.REPLY_DELAY_SEC, seconds.coerceIn(0, 120))
    suspend fun updateReplyLimit(limit: Int) = editInt(Keys.REPLY_LIMIT, limit.coerceAtLeast(0))
    suspend fun updateDefaultCountryCode(code: String) = editString(Keys.COUNTRY_CODE, code.filter { it.isDigit() }.ifEmpty { "880" })
    suspend fun setWakeSleepEnabled(enabled: Boolean) = editBool(Keys.WAKE_SLEEP_ENABLED, enabled)
    suspend fun setDailyRoutineBreakfast(enabled: Boolean) = editBool(Keys.ROUTINE_BREAKFAST, enabled)
    suspend fun setDailyRoutineLunch(enabled: Boolean) = editBool(Keys.ROUTINE_LUNCH, enabled)
    suspend fun setDailyRoutineDinner(enabled: Boolean) = editBool(Keys.ROUTINE_DINNER, enabled)
    suspend fun setDailyRoutineLateNight(enabled: Boolean) = editBool(Keys.ROUTINE_LATE_NIGHT, enabled)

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

data class CartesiaVoicePreset(
    val id: String,
    val name: String = "",
    val language: String = ""
)

fun serializeCartesiaVoices(voices: List<CartesiaVoicePreset>): String {
    val arr = org.json.JSONArray()
    voices.forEach { v ->
        if (v.id.isNotBlank()) {
            arr.put(
                org.json.JSONObject().apply {
                    put("id", v.id.trim())
                    put("name", v.name.trim())
                    put("language", v.language.trim())
                }
            )
        }
    }
    return arr.toString()
}

fun deserializeCartesiaVoices(raw: String): List<CartesiaVoicePreset> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(raw)
        val out = mutableListOf<CartesiaVoicePreset>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isNotBlank()) {
                out.add(
                    CartesiaVoicePreset(
                        id = id,
                        name = obj.optString("name").trim(),
                        language = obj.optString("language").trim()
                    )
                )
            }
        }
        out
    }.getOrDefault(emptyList())
}

data class CartesiaApiKeyPreset(
    val id: String,
    val label: String = "",
    val apiKey: String,
    val adminKey: String = "",
    val initialCredits: Long = -1L,
    val remainingCredits: Long = -1L,
    val usedCredits: Long = 0L,
    val lastDeducted: Long = 0L,
    val remainingAgentCents: Long = -1L,
    val isLiveSynced: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastError: String = ""
)

data class CartesiaCreditEvent(
    val timestampMs: Long,
    val keyLabel: String,
    val delta: Long,
    val balanceAfter: Long,
    val note: String
)

fun serializeCartesiaKeys(keys: List<CartesiaApiKeyPreset>): String {
    val arr = org.json.JSONArray()
    keys.forEach { k ->
        if (k.apiKey.isNotBlank()) {
            arr.put(
                org.json.JSONObject().apply {
                    put("id", k.id.trim())
                    put("label", k.label.trim())
                    put("apiKey", k.apiKey.trim())
                    put("adminKey", k.adminKey.trim())
                    put("initialCredits", k.initialCredits)
                    put("remainingCredits", k.remainingCredits)
                    put("usedCredits", k.usedCredits)
                    put("lastDeducted", k.lastDeducted)
                    put("remainingAgentCents", k.remainingAgentCents)
                    put("isLiveSynced", k.isLiveSynced)
                    put("lastSyncedAt", k.lastSyncedAt)
                    put("lastError", k.lastError)
                }
            )
        }
    }
    return arr.toString()
}

fun deserializeCartesiaKeys(raw: String): List<CartesiaApiKeyPreset> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(raw)
        val out = mutableListOf<CartesiaApiKeyPreset>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val apiKey = obj.optString("apiKey").trim()
            if (apiKey.isNotBlank()) {
                out.add(
                    CartesiaApiKeyPreset(
                        id = obj.optString("id").trim().ifBlank { "ck_legacy_$i" },
                        label = obj.optString("label").trim().ifBlank { "Key ${i + 1}" },
                        apiKey = apiKey,
                        adminKey = obj.optString("adminKey").trim(),
                        initialCredits = obj.optLong("initialCredits", -1L),
                        remainingCredits = obj.optLong("remainingCredits", -1L),
                        usedCredits = obj.optLong("usedCredits", 0L),
                        lastDeducted = obj.optLong("lastDeducted", 0L),
                        remainingAgentCents = obj.optLong("remainingAgentCents", -1L),
                        isLiveSynced = obj.optBoolean("isLiveSynced", false),
                        lastSyncedAt = obj.optLong("lastSyncedAt", 0L),
                        lastError = obj.optString("lastError").trim()
                    )
                )
            }
        }
        out
    }.getOrDefault(emptyList())
}

fun serializeCartesiaCreditLogs(logs: List<CartesiaCreditEvent>): String {
    val arr = org.json.JSONArray()
    logs.forEach { e ->
        arr.put(
            org.json.JSONObject().apply {
                put("timestampMs", e.timestampMs)
                put("keyLabel", e.keyLabel)
                put("delta", e.delta)
                put("balanceAfter", e.balanceAfter)
                put("note", e.note)
            }
        )
    }
    return arr.toString()
}

fun deserializeCartesiaCreditLogs(raw: String): List<CartesiaCreditEvent> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(raw)
        val out = mutableListOf<CartesiaCreditEvent>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out.add(
                CartesiaCreditEvent(
                    timestampMs = obj.optLong("timestampMs", 0L),
                    keyLabel = obj.optString("keyLabel").trim(),
                    delta = obj.optLong("delta", 0L),
                    balanceAfter = obj.optLong("balanceAfter", -1L),
                    note = obj.optString("note").trim()
                )
            )
        }
        out
    }.getOrDefault(emptyList())
}

/**
 * Automatically repairs corrupted legacy battery templates stored in DataStore
 * (e.g., "{level} শ।" -> "{level} শতাংশ।" and "{level} ১০০%।" -> "{level} শতাংশ।")
 * and guarantees live auto-detected percentage is always substituted via {level}.
 */
fun sanitizeBatteryTemplate(raw: String?, fallback: String): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return fallback
    var fixed = trimmed
        // Fix truncated "{level} শ" or "{level} শ।"
        .replace(Regex("""\{level\}\s*শ(?!ত|তা)"""), "{level} শতাংশ")
        // Fix duplicate hardcoded number/% right after {level}, e.g. "{level} ১০০%" or "{level} 100%"
        .replace(Regex("""\{level\}\s*[0-9০-৯]{1,3}\s*(?:%|শতাংশ|percent)?"""), "{level} শতাংশ")
        // Clean accidental duplicate শতাংশ
        .replace(Regex("""শতাংশ\s*শতাংশ"""), "শতাংশ")
    if (!fixed.contains("{level}")) {
        // Strip any hardcoded static percent like "১০০%" so live battery % is always used
        fixed = fixed.replace(Regex("""[0-9০-৯]{1,3}\s*(?:%|শতাংশ|percent)"""), "{level} শতাংশ")
        if (!fixed.contains("{level}")) {
            return fallback
        }
    }
    return fixed
}

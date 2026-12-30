package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.ui.theme.containsBengali
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceInfo(
    val name: String,
    val label: String,
    val localeTag: String,
    val languageCode: String,
    val isFemaleHint: Boolean,
    val isLocal: Boolean
)

class TextToSpeechManager(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _bengaliVoiceAvailable = MutableStateFlow(false)
    val bengaliVoiceAvailable: StateFlow<Boolean> = _bengaliVoiceAvailable.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<VoiceInfo>> = _availableVoices.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("Default system voice")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    private var onCompleteCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                val engine = tts
                val bnCheck = engine?.isLanguageAvailable(Locale.forLanguageTag("bn-BD")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                val bnInCheck = engine?.isLanguageAvailable(Locale.forLanguageTag("bn-IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                _bengaliVoiceAvailable.value = bnCheck >= TextToSpeech.LANG_AVAILABLE || bnInCheck >= TextToSpeech.LANG_AVAILABLE
                if (engine != null) {
                    refreshInstalledVoices(engine)
                }
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        val cb = onCompleteCallback
                        onCompleteCallback = null
                        cb?.invoke()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        onCompleteCallback = null
                    }
                })
            }
        }
    }

    private fun refreshInstalledVoices(engine: TextToSpeech) {
        val raw = runCatching { engine.voices }.getOrNull().orEmpty()
        val parsed = raw
            .filter { voice ->
                val lang = voice.locale?.language.orEmpty()
                (lang == "bn" || lang == "en" || lang == "hi" || lang == "ar" || lang == "ne") &&
                    voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true &&
                    !isMaleVoiceHint(voice.name)
            }
            .sortedWith(
                compareByDescending<Voice> { it.locale?.language == "bn" }
                    .thenByDescending { isFemaleVoiceHint(it.name) }
                    .thenBy { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
            )
            .map { voice ->
                val tag = voice.locale?.toLanguageTag().orEmpty()
                val female = isFemaleVoiceHint(voice.name)
                val shortCode = voice.name
                    .substringAfter("-x-", voice.name)
                    .replace("-local", "")
                    .replace("-network", "")
                    .uppercase()
                val badge = if (female) "Female" else "Tuned Female"
                VoiceInfo(
                    name = voice.name,
                    label = "$tag • $shortCode ($badge)",
                    localeTag = tag,
                    languageCode = voice.locale?.language.orEmpty(),
                    isFemaleHint = female,
                    isLocal = !voice.isNetworkConnectionRequired
                )
            }
            .take(12)
        _availableVoices.value = parsed
    }

    fun hasFemaleVoiceFor(preferBengali: Boolean): Boolean {
        val engine = tts ?: return false
        if (!isReady) return false
        val targetLang = if (preferBengali) "bn" else "en"
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        return voices.any { v ->
            v.locale?.language == targetLang &&
                v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true &&
                isFemaleVoiceHint(v.name)
        }
    }

    fun speak(
        text: String,
        rate: Float = 1.04f,
        pitch: Float = 1.0f,
        preferBengali: Boolean = false,
        preferFemale: Boolean = true,
        preferredVoiceName: String = "",
        onDone: (() -> Unit)? = null
    ) {
        val engine = tts ?: return
        if (!isReady || text.isBlank()) return

        val wantsBengali = preferBengali || containsBengali(text)
        val locale = if (wantsBengali) {
            val bd = Locale.forLanguageTag("bn-BD")
            if (engine.isLanguageAvailable(bd) >= TextToSpeech.LANG_AVAILABLE) bd
            else Locale.forLanguageTag("bn-IN")
        } else {
            Locale.US
        }

        val chosenVoice = selectBestVoice(engine, locale, preferFemale, preferredVoiceName)
        var matchedFemale = false
        if (chosenVoice != null) {
            runCatching { engine.voice = chosenVoice }
            matchedFemale = isFemaleVoiceHint(chosenVoice.name)
            val genderNote = when {
                matchedFemale -> "Female"
                isMaleVoiceHint(chosenVoice.name) -> "Male"
                preferFemale -> "Tuned Female Pitch"
                else -> "System"
            }
            _activeVoiceLabel.value = "${chosenVoice.locale?.toLanguageTag().orEmpty()} • $genderNote"
        } else {
            if (engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = locale
            } else {
                engine.language = Locale.US
            }
            _activeVoiceLabel.value = if (preferFemale) {
                "${locale.toLanguageTag()} • Tuned Female Pitch"
            } else {
                locale.toLanguageTag()
            }
        }

        val enforceFemale = true
        val adjustedPitch = when {
            matchedFemale -> pitch.coerceIn(0.85f, 1.38f)
            chosenVoice != null && isMaleVoiceHint(chosenVoice.name) -> (pitch * 1.24f).coerceIn(1.12f, 1.38f)
            else -> (pitch * 1.14f).coerceIn(1.02f, 1.38f)
        }
        engine.setSpeechRate(rate.coerceIn(0.75f, 1.5f))
        engine.setPitch(if (enforceFemale) adjustedPitch else pitch.coerceIn(0.7f, 1.4f))

        onCompleteCallback = onDone
        val utteranceId = UUID.randomUUID().toString()
        _isSpeaking.value = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun selectBestVoice(
        engine: TextToSpeech,
        targetLocale: Locale,
        preferFemale: Boolean,
        preferredVoiceName: String
    ): Voice? {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
            .filter { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }
        if (voices.isEmpty()) return null

        val targetLang = targetLocale.language
        if (preferredVoiceName.isNotBlank()) {
            val manual = voices.firstOrNull {
                it.name == preferredVoiceName &&
                    it.locale?.language == targetLang &&
                    !isMaleVoiceHint(it.name)
            }
            if (manual != null) return manual
        }

        val candidates = voices.filter { it.locale?.language == targetLang }
        if (candidates.isEmpty()) return null

        return candidates.maxByOrNull { voice ->
            var score = 0
            if (voice.locale?.country.equals(targetLocale.country, ignoreCase = true)) score += 12
            if (!voice.isNetworkConnectionRequired) score += 20
            score += (voice.quality / 100)
            // Always strictly prefer female voices and exclude male voices
            if (isFemaleVoiceHint(voice.name)) score += 200
            if (isMaleVoiceHint(voice.name)) score -= 1000
            score
        }
    }

    private fun isFemaleVoiceHint(voiceName: String): Boolean {
        val lower = voiceName.lowercase()
        if (lower.contains("female") || lower.contains("woman") || lower.contains("#female") || lower.contains("-f-")) {
            return true
        }
        // Common Google Speech Services female voice IDs for Bengali & English
        val knownFemaleTokens = listOf(
            "-ban-", "-bnf-", "-bna-", "-bnb-",
            "-sfg-", "-iol-", "-iob-", "-iog-", "-tpd-", "-tpf-"
        )
        return knownFemaleTokens.any { token -> lower.contains(token) }
    }

    private fun isMaleVoiceHint(voiceName: String): Boolean {
        val lower = voiceName.lowercase()
        if (lower.contains("female")) return false
        if (lower.contains("male") || lower.contains("#male") || lower.contains("-m-") || lower.contains("-man-")) {
            return true
        }
        val knownMaleTokens = listOf("-bnd-", "-bnc-", "-bab-", "-bng-", "-iom-", "-tpa-", "-tpc-")
        return knownMaleTokens.any { token -> lower.contains(token) }
    }

    fun stop() {
        onCompleteCallback = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }
}

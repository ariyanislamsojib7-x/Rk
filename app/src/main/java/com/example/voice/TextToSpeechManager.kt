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

    private val _activeVoiceLabel = MutableStateFlow("Gemini Female Voice")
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
                        val cb = onCompleteCallback
                        onCompleteCallback = null
                        cb?.invoke()
                    }
                })
            }
        }
    }

    private fun refreshInstalledVoices(engine: TextToSpeech) {
        val raw = runCatching { engine.voices }.getOrNull().orEmpty()
        // Only expose explicitly verified female voices — zero male voices
        val parsed = raw
            .filter { voice ->
                val lang = voice.locale?.language.orEmpty()
                (lang == "bn" || lang == "en" || lang == "hi" || lang == "ar" || lang == "ne") &&
                    voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true &&
                    isFemaleVoiceHint(voice.name) &&
                    !isMaleVoiceHint(voice.name)
            }
            .sortedWith(
                compareByDescending<Voice> { it.locale?.language == "bn" }
                    .thenBy { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
            )
            .map { voice ->
                val tag = voice.locale?.toLanguageTag().orEmpty()
                val shortCode = voice.name
                    .substringAfter("-x-", voice.name)
                    .replace("-local", "")
                    .replace("-network", "")
                    .uppercase()
                VoiceInfo(
                    name = voice.name,
                    label = "$tag • $shortCode (Female)",
                    localeTag = tag,
                    languageCode = voice.locale?.language.orEmpty(),
                    isFemaleHint = true,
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
                isFemaleVoiceHint(v.name) &&
                !isMaleVoiceHint(v.name)
        }
    }

    /**
     * Speaks ONLY if a verified female voice exists for the target language.
     * Never plays a male or unknown-gender Android voice.
     */
    fun speak(
        text: String,
        rate: Float = 1.02f,
        pitch: Float = 1.0f,
        preferBengali: Boolean = false,
        preferFemale: Boolean = true,
        preferredVoiceName: String = "",
        onDone: (() -> Unit)? = null
    ): Boolean {
        val engine = tts ?: run {
            onDone?.invoke()
            return false
        }
        if (!isReady || text.isBlank()) {
            onDone?.invoke()
            return false
        }

        val wantsBengali = preferBengali || containsBengali(text)
        val locale = if (wantsBengali) {
            val bd = Locale.forLanguageTag("bn-BD")
            if (engine.isLanguageAvailable(bd) >= TextToSpeech.LANG_AVAILABLE) bd
            else Locale.forLanguageTag("bn-IN")
        } else {
            Locale.US
        }

        val chosenVoice = selectVerifiedFemaleVoice(engine, locale, preferredVoiceName)
        if (chosenVoice == null) {
            // Strictly refuse to play an unverified or male system voice!
            _isSpeaking.value = false
            onDone?.invoke()
            return false
        }

        runCatching { engine.voice = chosenVoice }
        _activeVoiceLabel.value = "${chosenVoice.locale?.toLanguageTag().orEmpty()} • Female"

        engine.setSpeechRate(rate.coerceIn(0.9f, 1.4f))
        engine.setPitch(pitch.coerceIn(0.96f, 1.25f))

        onCompleteCallback = onDone
        val utteranceId = UUID.randomUUID().toString()
        _isSpeaking.value = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        return true
    }

    private fun selectVerifiedFemaleVoice(
        engine: TextToSpeech,
        targetLocale: Locale,
        preferredVoiceName: String
    ): Voice? {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
            .filter {
                it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true &&
                    isFemaleVoiceHint(it.name) &&
                    !isMaleVoiceHint(it.name)
            }
        if (voices.isEmpty()) return null

        val targetLang = targetLocale.language
        if (preferredVoiceName.isNotBlank()) {
            val manual = voices.firstOrNull {
                it.name == preferredVoiceName && it.locale?.language == targetLang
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
            score
        }
    }

    private fun isFemaleVoiceHint(voiceName: String): Boolean {
        val lower = voiceName.lowercase()
        return lower.contains("female") ||
            lower.contains("woman") ||
            lower.contains("#female") ||
            lower.contains("-f-") ||
            lower.contains("-bnf-") ||
            lower.contains("-enf-") ||
            lower.contains("-sfg-") ||
            lower.contains("-tpf-")
    }

    private fun isMaleVoiceHint(voiceName: String): Boolean {
        val lower = voiceName.lowercase()
        if (lower.contains("female")) return false
        if (lower.contains("male") || lower.contains("#male") || lower.contains("-m-") || lower.contains("-man-")) {
            return true
        }
        val knownMaleTokens = listOf(
            "-bna-", "-bnb-", "-bnc-", "-bnd-", "-bne-", "-bng-", "-bnh-", "-bnm-",
            "-bab-", "-iom-", "-iod-", "-tpa-", "-tpc-", "-hid-", "-hig-",
            "-enc-", "-end-", "-enm-", "-gba-", "-gbd-"
        )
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

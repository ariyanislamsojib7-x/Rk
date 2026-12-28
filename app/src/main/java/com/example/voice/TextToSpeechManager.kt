package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.ui.theme.containsBengali
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class TextToSpeechManager(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _bengaliVoiceAvailable = MutableStateFlow(false)
    val bengaliVoiceAvailable: StateFlow<Boolean> = _bengaliVoiceAvailable.asStateFlow()

    private var onCompleteCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                val bnCheck = tts?.isLanguageAvailable(Locale.forLanguageTag("bn-BD")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                val bnInCheck = tts?.isLanguageAvailable(Locale.forLanguageTag("bn-IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                _bengaliVoiceAvailable.value = bnCheck >= TextToSpeech.LANG_AVAILABLE || bnInCheck >= TextToSpeech.LANG_AVAILABLE
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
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

    fun speak(
        text: String,
        rate: Float = 0.98f,
        pitch: Float = 1.0f,
        preferBengali: Boolean = false,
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

        if (engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = locale
        } else {
            engine.language = Locale.US
        }
        engine.setSpeechRate(rate.coerceIn(0.6f, 1.5f))
        engine.setPitch(pitch.coerceIn(0.7f, 1.4f))

        onCompleteCallback = onDone
        val utteranceId = UUID.randomUUID().toString()
        _isSpeaking.value = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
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

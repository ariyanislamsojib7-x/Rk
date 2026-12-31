package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * On-device wake phrase engine running strictly while the user explicitly enables
 * the ForegroundAssistantService (with a visible persistent microphone notification).
 */
class WakeWordEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private var paused = false
    private var alwaysListen = false
    private var wakePhrase = "hey jarvis"
    private var assistantAlias = "jarvis"
    private var languageTag = "bn-BD"
    private var onWakeDetected: ((String) -> Unit)? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(
        phrase: String,
        localeTag: String = "bn-BD",
        assistantName: String = "Jarvis",
        alwaysListen: Boolean = false,
        startPaused: Boolean = false,
        onDetected: (String) -> Unit
    ) {
        wakePhrase = phrase.trim().lowercase().ifEmpty { "hey jarvis" }
        assistantAlias = assistantName.trim().lowercase().ifEmpty { "jarvis" }
        languageTag = localeTag
        this.alwaysListen = alwaysListen
        this.paused = startPaused
        onWakeDetected = onDetected
        active = true
        _isRunning.value = true
        mainHandler.removeCallbacksAndMessages(null)
        if (!paused) {
            mainHandler.post { listenCycle() }
        } else {
            mainHandler.post { destroyRecognizer() }
        }
    }

    fun setPaused(shouldPause: Boolean) {
        if (paused == shouldPause) return
        paused = shouldPause
        mainHandler.removeCallbacksAndMessages(null)
        if (paused) {
            mainHandler.post { destroyRecognizer() }
        } else if (active) {
            mainHandler.postDelayed({ listenCycle() }, 60L)
        }
    }

    fun updatePhrase(phrase: String) {
        wakePhrase = phrase.trim().lowercase().ifEmpty { "hey jarvis" }
    }

    fun stop() {
        active = false
        paused = false
        _isRunning.value = false
        onWakeDetected = null
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post { destroyRecognizer() }
    }

    private fun listenCycle() {
        if (!active || paused) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            stop()
            return
        }

        destroyRecognizer()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (active && !paused) {
                    val delayMs = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> 600L
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 900L
                        else -> 120L
                    }
                    mainHandler.postDelayed({ listenCycle() }, delayMs)
                }
            }

            override fun onResults(results: Bundle?) {
                if (!active || paused) return
                val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val matched = if (alwaysListen) {
                    candidates.firstOrNull { it.isNotBlank() }?.trim()
                } else {
                    candidates.firstOrNull { matchesWakePhrase(it) }
                }
                if (!matched.isNullOrBlank()) {
                    onWakeDetected?.invoke(matched)
                    if (active && !paused) {
                        mainHandler.postDelayed({ listenCycle() }, 450L)
                    }
                } else if (active && !paused) {
                    mainHandler.postDelayed({ listenCycle() }, 100L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                // Full utterance accuracy is handled in onResults with fast 500ms silence completion.
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 380L)
        }
        runCatching { sr.startListening(intent) }
    }

    private fun matchesWakePhrase(heard: String): Boolean {
        val h = heard.lowercase()
        val variants = buildSet {
            add(wakePhrase)
            add(assistantAlias)
            add("hey $assistantAlias")
            add("hi $assistantAlias")
            add("ok $assistantAlias")
            add("hey tasfiya")
            add("hi tasfiya")
            add("ok tasfiya")
            add("tasfiya")
            add("hey tasfia")
            add("hi tasfia")
            add("ok tasfia")
            add("tasfia")
            add("তাসফিয়া")
            add("তাসফিয়া")
            add("হেই তাসফিয়া")
            add("হেই তাসফিয়া")
            if (wakePhrase.contains("taspiya") || assistantAlias.contains("taspiya")) {
                add("hey taspiya")
                add("hi taspiya")
                add("ok taspiya")
                add("taspiya")
                add("তাসপিয়া")
                add("তাসপিয়া")
                add("হেই তাসপিয়া")
            }
            if (wakePhrase.contains("jarvis") || assistantAlias.contains("jarvis")) {
                add("hey jarvis")
                add("hi jarvis")
                add("ok jarvis")
                add("jarvis")
                add("জার্ভিস")
                add("হেই জার্ভিস")
            }
        }
        return variants.any { v -> v.isNotBlank() && h.contains(v) }
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }
}

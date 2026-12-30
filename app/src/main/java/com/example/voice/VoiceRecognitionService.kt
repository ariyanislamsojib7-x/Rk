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

class VoiceRecognitionService(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var endOfSpeechWatchdog: Runnable? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        languageTag: String = "bn-BD",
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit,
        onErrorCode: ((Int, String) -> Unit)? = null
    ) {
        mainHandler.post {
            if (!isAvailable()) {
                _isListening.value = false
                val msg = "Speech recognition is not available on this device."
                onErrorCode?.invoke(SpeechRecognizer.ERROR_CLIENT, msg)
                onError(msg)
                return@post
            }

            destroyRecognizerInternal()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            _partialText.value = ""
            _isListening.value = true

            var bestPartialText = ""
            var deliveredResult = false

            fun deliverFinalOnce(raw: String) {
                if (deliveredResult) return
                val cleaned = raw.trim()
                if (cleaned.isEmpty()) return
                deliveredResult = true
                cancelWatchdog()
                _isListening.value = false
                _rmsLevel.value = 0f
                _partialText.value = ""
                onFinalResult(cleaned)
            }

            fun deliverErrorOnce(code: Int, msg: String) {
                if (deliveredResult) return
                deliveredResult = true
                cancelWatchdog()
                _isListening.value = false
                _rmsLevel.value = 0f
                _partialText.value = ""
                if (onErrorCode != null) {
                    onErrorCode(code, msg)
                } else {
                    onError(msg)
                }
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {
                    cancelWatchdog()
                }

                override fun onRmsChanged(rmsdB: Float) {
                    // Normalize roughly -2..10 dB to 0..1 for waveform animation
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.04f, 1f)
                    _rmsLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _rmsLevel.value = 0f
                    // Safety watchdog: some OEM recognizers stall after onEndOfSpeech without calling onResults
                    cancelWatchdog()
                    val watchdog = Runnable {
                        if (!deliveredResult && bestPartialText.length >= 2) {
                            deliverFinalOnce(bestPartialText)
                        }
                    }
                    endOfSpeechWatchdog = watchdog
                    mainHandler.postDelayed(watchdog, 2400L)
                }

                override fun onError(error: Int) {
                    cancelWatchdog()
                    val recoverablePartial = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    if (recoverablePartial && bestPartialText.trim().length >= 2) {
                        deliverFinalOnce(bestPartialText)
                        return
                    }
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                        SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Please try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out. Tap the orb to speak."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network issue during speech recognition."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy."
                        SpeechRecognizer.ERROR_CLIENT -> "Speech client reset."
                        else -> "Voice recognition error ($error)."
                    }
                    deliverErrorOnce(error, msg)
                }

                override fun onResults(results: Bundle?) {
                    cancelWatchdog()
                    val recognized = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                        ?.trim()
                        .orEmpty()
                    // Prefer whichever captured more complete words (full final result vs accumulated partial)
                    val chosen = when {
                        recognized.isNotEmpty() && recognized.length >= bestPartialText.length -> recognized
                        recognized.isNotEmpty() -> recognized
                        bestPartialText.isNotBlank() -> bestPartialText
                        else -> ""
                    }
                    if (chosen.isNotEmpty()) {
                        deliverFinalOnce(chosen)
                    } else {
                        deliverErrorOnce(SpeechRecognizer.ERROR_NO_MATCH, "No speech detected.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (deliveredResult) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        // Keep the fuller utterance so a short trailing flicker never truncates the user's sentence
                        if (partial.length >= bestPartialText.length || !bestPartialText.startsWith(partial, ignoreCase = true)) {
                            bestPartialText = partial
                        }
                        _partialText.value = bestPartialText
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                // Full-sentence natural pause thresholds so Tasfia listens completely without cutting off mid-breath
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1450L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1150L)
            }
            runCatching {
                recognizer.startListening(intent)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to start microphone listening."
                deliverErrorOnce(SpeechRecognizer.ERROR_CLIENT, msg)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            cancelWatchdog()
            runCatching { speechRecognizer?.stopListening() }
            destroyRecognizerInternal()
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialText.value = ""
        }
    }

    fun release() {
        mainHandler.post {
            cancelWatchdog()
            destroyRecognizerInternal()
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialText.value = ""
        }
    }

    private fun cancelWatchdog() {
        endOfSpeechWatchdog?.let { mainHandler.removeCallbacks(it) }
        endOfSpeechWatchdog = null
    }

    private fun destroyRecognizerInternal() {
        cancelWatchdog()
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }
}

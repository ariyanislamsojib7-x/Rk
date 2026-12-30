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
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.04f, 1f)
                    _rmsLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _rmsLevel.value = 0f
                    // Snappy safety watchdog: delivers captured speech right away if OEM stalls after endOfSpeech
                    cancelWatchdog()
                    val watchdog = Runnable {
                        if (!deliveredResult && bestPartialText.length >= 2) {
                            deliverFinalOnce(bestPartialText)
                        }
                    }
                    endOfSpeechWatchdog = watchdog
                    mainHandler.postDelayed(watchdog, 1100L)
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
                    val chosen = chooseFullestTranscript(bestPartialText, recognized)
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
                        bestPartialText = mergePartialTranscript(bestPartialText, partial)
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
                // Generous continuous-speech pause thresholds so full sentences never get cut off mid-breath,
                // paired with fast 1100ms endOfSpeech watchdog for immediate reply once speaking stops.
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1900L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1450L)
            }
            runCatching {
                recognizer.startListening(intent)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to start microphone listening."
                deliverErrorOnce(SpeechRecognizer.ERROR_CLIENT, msg)
            }
        }
    }

    /**
     * Never discards opening words if Android emits a rolling/segmented partial update.
     * Merges overlapping suffix-prefix clauses seamlessly so the entire continuous sentence is preserved.
     */
    private fun mergePartialTranscript(existing: String, incoming: String): String {
        val prev = existing.trim()
        val next = incoming.trim()
        if (prev.isEmpty()) return next
        if (next.isEmpty()) return prev
        if (next.equals(prev, ignoreCase = true)) return next
        // Normal progressive extension
        if (next.startsWith(prev, ignoreCase = true) || next.contains(prev, ignoreCase = true)) {
            return next
        }
        // Short flicker backward — keep the fuller existing transcript
        if (prev.startsWith(next, ignoreCase = true) || prev.contains(next, ignoreCase = true)) {
            return prev
        }
        // Check suffix-prefix word overlap (rolling recognizer window)
        val prevWords = prev.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val nextWords = next.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val maxOverlap = minOf(prevWords.size, nextWords.size)
        for (overlap in maxOverlap downTo 1) {
            var matches = true
            for (i in 0 until overlap) {
                if (!prevWords[prevWords.size - overlap + i].equals(nextWords[i], ignoreCase = true)) {
                    matches = false
                    break
                }
            }
            if (matches) {
                val tail = nextWords.drop(overlap)
                return (prevWords + tail).joinToString(" ")
            }
        }
        // If Google corrected the whole utterance with equal/more words, take the newer one;
        // if incoming is much shorter without overlap, keep existing so opening words aren't lost.
        return if (nextWords.size >= prevWords.size) next else prev
    }

    private fun chooseFullestTranscript(bestPartial: String, finalResult: String): String {
        val partial = bestPartial.trim()
        val final = finalResult.trim()
        if (final.isEmpty()) return partial
        if (partial.isEmpty()) return final
        // If final result is a clean superset or roughly full length, trust Google's punctuated final text
        if (final.length >= partial.length || final.contains(partial, ignoreCase = true)) {
            return final
        }
        // If final result clearly truncated the start/middle of what was captured in partial, preserve the full sentence!
        val partialWords = partial.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val finalWords = final.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (partialWords.size > finalWords.size + 1) {
            partial
        } else {
            final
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

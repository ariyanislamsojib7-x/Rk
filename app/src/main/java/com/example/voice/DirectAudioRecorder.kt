package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

private const val TAG = "DirectAudioRecorder"
private const val REC_SAMPLE_RATE = 16000
private const val FRAME_BYTES = 640 // 20ms ultra-fast frame of 16kHz 16-bit mono PCM

/**
 * Adaptive-VAD raw PCM -> WAV recorder used as the rock-solid fallback whenever
 * Gemini Live WebSocket is unavailable for a given API key or network.
 * Completely bypasses Android SpeechRecognizer so zero Bengali/Banglish words are cut off!
 */
class DirectAudioRecorder {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    @Volatile
    private var job: Job? = null

    @Volatile
    private var activeRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun startRecording(
        silenceTimeoutMs: Long = 580L,
        maxDurationMs: Long = 45_000L,
        noSpeechTimeoutMs: Long = 12_000L,
        onWavReady: (ByteArray) -> Unit,
        onNoSpeech: () -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        job = scope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            val minBuf = AudioRecord.getMinBufferSize(
                REC_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_BYTES * 2)

            val record = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    REC_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf.coerceAtLeast(FRAME_BYTES * 6)
                )
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Failed to open microphone.")
                return@launch
            }
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record.release() }
                onError("Microphone initialization failed.")
                return@launch
            }

            var ns: NoiseSuppressor? = null
            runCatching {
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
                }
            }

            activeRecord = record
            _isRecording.value = true

            val pcmStream = ByteArrayOutputStream(REC_SAMPLE_RATE * 2 * 4)
            val frame = ByteArray(FRAME_BYTES)
            val preRollFrames = ArrayDeque<ByteArray>(16) // Keep 320ms BEFORE speech starts so first syllable is never lost!

            var startMs = System.currentTimeMillis()
            var noiseFloor = 220.0
            var calibratedFrames = 0
            var speechStarted = false
            var lastVoiceMs = startMs
            var consecutiveVoiceFrames = 0

            try {
                record.startRecording()
                startMs = System.currentTimeMillis()
                lastVoiceMs = startMs

                while (isActive) {
                    val now = System.currentTimeMillis()
                    if (now - startMs > maxDurationMs) break
                    if (!speechStarted && (now - startMs) > noSpeechTimeoutMs) {
                        onNoSpeech()
                        return@launch
                    }

                    val read = record.read(frame, 0, frame.size)
                    if (read <= 0) continue

                    val rms = computeRms(frame, read)
                    _rmsLevel.value = ((rms - 100.0) / 3400.0).toFloat().coerceIn(0.04f, 1f)

                    // Adaptively track room noise floor during the first ~400ms before speech starts
                    if (!speechStarted && calibratedFrames < 8) {
                        noiseFloor = if (calibratedFrames == 0) rms else (noiseFloor * 0.7 + rms * 0.3)
                        calibratedFrames++
                    }
                    val speechThreshold = (noiseFloor * 2.4).coerceIn(380.0, 1400.0)
                    val isVoice = rms >= speechThreshold

                    if (!speechStarted) {
                        preRollFrames.addLast(frame.copyOf(read))
                        if (preRollFrames.size > 16) preRollFrames.removeFirst()

                        if (isVoice) {
                            consecutiveVoiceFrames++
                            if (consecutiveVoiceFrames >= 1) {
                                speechStarted = true
                                lastVoiceMs = now
                                // Flush pre-roll frames so the opening syllable is 100% preserved!
                                while (preRollFrames.isNotEmpty()) {
                                    pcmStream.write(preRollFrames.removeFirst())
                                }
                            }
                        } else {
                            consecutiveVoiceFrames = 0
                            // Slowly track quiet background noise drift
                            noiseFloor = (noiseFloor * 0.96 + rms * 0.04).coerceIn(100.0, 600.0)
                        }
                    } else {
                        pcmStream.write(frame, 0, read)
                        if (isVoice) {
                            lastVoiceMs = now
                        } else if ((now - lastVoiceMs) >= silenceTimeoutMs) {
                            // User finished their complete continuous sentence!
                            break
                        }
                    }
                }

                val pcm = pcmStream.toByteArray()
                if (!speechStarted || pcm.size < (REC_SAMPLE_RATE * 2) / 4) {
                    onNoSpeech()
                } else {
                    Log.i(TAG, "Captured full utterance: ${pcm.size / (REC_SAMPLE_RATE * 2.0)}s (${pcm.size} bytes PCM)")
                    onWavReady(wrapPcmAsWav(pcm, REC_SAMPLE_RATE))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Audio recording failed.")
            } finally {
                runCatching { ns?.release() }
                runCatching { record.stop() }
                runCatching { record.release() }
                if (activeRecord === record) activeRecord = null
                _isRecording.value = false
                _rmsLevel.value = 0f
            }
        }
    }

    private fun computeRms(data: ByteArray, length: Int): Double {
        val count = length / 2
        if (count == 0) return 0.0
        var sumSq = 0.0
        for (i in 0 until count) {
            val lo = data[i * 2].toInt() and 0xFF
            val hi = data[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += sample.toDouble() * sample.toDouble()
        }
        return sqrt(sumSq / count)
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcm.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort()) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcm.size)
        }.array()
        return header + pcm
    }

    fun stop() {
        job?.cancel()
        job = null
        val rec = activeRecord
        activeRecord = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        _isRecording.value = false
        _rmsLevel.value = 0f
    }
}

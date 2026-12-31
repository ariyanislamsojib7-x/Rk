package com.example.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class RecorderVoiceMode(val label: String, val bnLabel: String) {
    NONE("None", "আসল কণ্ঠ"),
    MALE("Male", "ছেলে"),
    FEMALE("Female", "মেয়ে"),
    IMPORTED("Imported", "স্টোরেজ"),
    CARTESIA("Cartesia AI", "কার্টেসিয়া")
}

data class BuiltInVoiceProfile(
    val id: String,
    val name: String,
    val bnSubtitle: String,
    val isMale: Boolean,
    val pitchFactor: Float,
    val warmthGain: Float,    // >1 boosts bass/chest warmth, <1 thins slightly
    val brightnessGain: Float // >1 boosts upper-mid clarity/air
)

val BUILT_IN_MALE_VOICES = listOf(
    BuiltInVoiceProfile("male_deep", "Deep Male", "ভারী পুরুষ কণ্ঠ", true, 0.72f, 1.38f, 0.85f),
    BuiltInVoiceProfile("male_natural", "Natural Male", "স্বাভাবিক পুরুষ কণ্ঠ", true, 0.80f, 1.22f, 0.94f),
    BuiltInVoiceProfile("male_young", "Young Male", "তরুণ ছেলে কণ্ঠ", true, 0.89f, 1.12f, 1.04f),
    BuiltInVoiceProfile("male_radio", "Radio Bass", "গভীর রেডিও বেস", true, 0.65f, 1.50f, 0.88f)
)

val BUILT_IN_FEMALE_VOICES = listOf(
    BuiltInVoiceProfile("female_soft", "Soft Female", "নরম মেয়ে কণ্ঠ", false, 1.22f, 0.78f, 1.18f),
    BuiltInVoiceProfile("female_sweet", "Sweet Girl", "মিষ্টি মেয়ে কণ্ঠ", false, 1.34f, 0.70f, 1.26f),
    BuiltInVoiceProfile("female_clear", "Clear Female", "স্পষ্ট মেয়ে কণ্ঠ", false, 1.16f, 0.84f, 1.14f),
    BuiltInVoiceProfile("female_anime", "Bright High", "হাই পিচ কণ্ঠ", false, 1.46f, 0.66f, 1.30f)
)

data class CustomImportedVoice(
    val id: String,
    val name: String,
    val isMale: Boolean,
    val filePath: String,
    val estimatedPitchHz: Float,
    val addedAtMs: Long
)

object CustomVoiceStore {
    private fun customDir(context: Context): File =
        File(context.filesDir, "custom_voices").apply { mkdirs() }

    private fun indexFile(context: Context): File =
        File(customDir(context), "voices.json")

    fun loadVoices(context: Context): List<CustomImportedVoice> {
        val f = indexFile(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val path = o.optString("filePath")
                    if (path.isNotBlank() && File(path).exists()) {
                        add(
                            CustomImportedVoice(
                                id = o.optString("id"),
                                name = o.optString("name", "Custom Voice"),
                                isMale = o.optBoolean("isMale", false),
                                filePath = path,
                                estimatedPitchHz = o.optDouble("estimatedPitchHz", 160.0).toFloat(),
                                addedAtMs = o.optLong("addedAtMs", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }.sortedByDescending { it.addedAtMs }
        }.getOrDefault(emptyList())
    }

    private fun saveVoices(context: Context, list: List<CustomImportedVoice>) {
        val arr = JSONArray()
        list.forEach { v ->
            arr.put(JSONObject().apply {
                put("id", v.id)
                put("name", v.name)
                put("isMale", v.isMale)
                put("filePath", v.filePath)
                put("estimatedPitchHz", v.estimatedPitchHz.toDouble())
                put("addedAtMs", v.addedAtMs)
            })
        }
        indexFile(context).writeText(arr.toString())
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        displayName: String,
        isMale: Boolean
    ): Result<CustomImportedVoice> = withContext(Dispatchers.IO) {
        runCatching {
            val id = UUID.randomUUID().toString().take(8)
            val ext = resolveExtension(context, uri)
            val dest = File(customDir(context), "voice_${id}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Could not read selected audio file.")

            val pitchHz = estimateFilePitchHz(dest)
                ?: if (isMale) 115f else 225f

            val cleanName = displayName.trim().take(36).ifBlank {
                queryDisplayName(context, uri).substringBeforeLast('.').take(36).ifBlank {
                    if (isMale) "Male Voice $id" else "Female Voice $id"
                }
            }
            val voice = CustomImportedVoice(
                id = id,
                name = cleanName,
                isMale = isMale,
                filePath = dest.absolutePath,
                estimatedPitchHz = pitchHz,
                addedAtMs = System.currentTimeMillis()
            )
            val current = loadVoices(context).toMutableList()
            current.add(0, voice)
            saveVoices(context, current)
            voice
        }
    }

    fun deleteVoice(context: Context, voiceId: String) {
        val current = loadVoices(context)
        current.firstOrNull { it.id == voiceId }?.let { v ->
            runCatching { File(v.filePath).delete() }
        }
        saveVoices(context, current.filterNot { it.id == voiceId })
    }

    private fun resolveExtension(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        return when {
            mime.contains("wav") -> "wav"
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("ogg") -> "ogg"
            mime.contains("flac") -> "flac"
            mime.contains("aac") -> "aac"
            else -> "m4a"
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    /**
     * Uses MediaExtractor + MediaCodec to decode up to 4 seconds of the imported audio file
     * and estimates its median vocal fundamental frequency (F0) via autocorrelation.
     */
    private fun estimateFilePitchHz(file: File): Float? {
        return runCatching {
            val extractor = MediaExtractor()
            extractor.setDataSource(file.absolutePath)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = f
                    break
                }
            }
            if (audioTrack < 0 || format == null) {
                extractor.release()
                return null
            }
            extractor.selectTrack(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 1

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val targetSamples = sampleRate * 4
            val mono = ArrayList<Short>(targetSamples)
            val info = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos && mono.size < targetSamples) {
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)!!
                    if (info.size > 0) {
                        val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frames = info.size / (2 * channels)
                        for (fr in 0 until frames) {
                            if (mono.size >= targetSamples) break
                            val s = sb.get(fr * channels)
                            mono.add(s)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) sawOutputEos = true
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (sawInputEos) break
                }
            }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { extractor.release() }

            if (mono.size < sampleRate / 4) return null
            val arr = ShortArray(mono.size) { mono[it] }
            VoiceDspEngine.estimateMedianPitchHz(arr, sampleRate)
        }.getOrNull()
    }
}

/**
 * Pure-Kotlin PCM recorder + time-preserving granular pitch/formant voice changer.
 * Zero external native libraries needed; fast on all Android phones (API 24+).
 */
class WavPcmRecorder {
    private val sampleRate = 16000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var activeRecord: AudioRecord? = null
    @Volatile private var stopRequested = false
    private val pcmBuffer = ByteArrayOutputStream()

    @Volatile var currentAmplitude: Float = 0f
        private set

    @SuppressLint("MissingPermission")
    fun start(onError: (String) -> Unit) {
        cancel()
        stopRequested = false
        synchronized(pcmBuffer) { pcmBuffer.reset() }
        job = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val record = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Microphone unavailable.")
                return@launch
            }
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record.release() }
                onError("Failed to initialize microphone.")
                return@launch
            }
            activeRecord = record
            val chunk = ByteArray(1280)
            try {
                record.startRecording()
                while (isActive && !stopRequested) {
                    val read = record.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        synchronized(pcmBuffer) { pcmBuffer.write(chunk, 0, read) }
                        currentAmplitude = VoiceDspEngine.computeNormalizedRms(chunk, read)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Recording error.")
            } finally {
                currentAmplitude = 0f
                runCatching { record.stop() }
                runCatching { record.release() }
                if (activeRecord === record) activeRecord = null
            }
        }
    }

    suspend fun stopAndGetPcm(): ShortArray = withContext(Dispatchers.IO) {
        stopRequested = true
        job?.join()
        job = null
        val bytes = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        val count = bytes.size / 2
        val out = ShortArray(count)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(out)
        out
    }

    fun getSampleRate(): Int = sampleRate

    fun cancel() {
        stopRequested = true
        job?.cancel()
        job = null
        activeRecord?.let { r ->
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        activeRecord = null
        currentAmplitude = 0f
    }
}

object VoiceDspEngine {

    fun computeNormalizedRms(pcmBytes: ByteArray, length: Int): Float {
        val count = length / 2
        if (count == 0) return 0f
        var sumSq = 0.0
        for (i in 0 until count) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += sample.toDouble() * sample.toDouble()
        }
        val rms = sqrt(sumSq / count)
        return (rms / 6500.0).toFloat().coerceIn(0f, 1f)
    }

    fun estimateMedianPitchHz(samples: ShortArray, sampleRate: Int): Float? {
        val minLag = (sampleRate / 380).coerceAtLeast(16)
        val maxLag = (sampleRate / 70).coerceAtMost(samples.size / 2)
        if (maxLag <= minLag) return null

        val frameSize = (sampleRate * 0.045f).roundToInt().coerceAtLeast(maxLag * 2)
        val hop = frameSize
        val estimates = mutableListOf<Float>()

        var offset = 0
        while (offset + frameSize < samples.size && estimates.size < 25) {
            // Skip silent frames
            var energy = 0.0
            for (i in 0 until frameSize) {
                val s = samples[offset + i].toDouble()
                energy += s * s
            }
            val rms = sqrt(energy / frameSize)
            if (rms > 600.0) {
                var bestLag = -1
                var bestCorr = 0.0
                for (lag in minLag..maxLag) {
                    var num = 0.0
                    var denA = 0.0
                    var denB = 0.0
                    val limit = frameSize - lag
                    for (i in 0 until limit step 2) {
                        val a = samples[offset + i].toDouble()
                        val b = samples[offset + i + lag].toDouble()
                        num += a * b
                        denA += a * a
                        denB += b * b
                    }
                    val corr = if (denA > 1.0 && denB > 1.0) num / sqrt(denA * denB) else 0.0
                    if (corr > bestCorr) {
                        bestCorr = corr
                        bestLag = lag
                    }
                }
                if (bestLag > 0 && bestCorr > 0.48) {
                    estimates.add(sampleRate.toFloat() / bestLag.toFloat())
                }
            }
            offset += hop
        }
        if (estimates.isEmpty()) return null
        estimates.sort()
        return estimates[estimates.size / 2]
    }

    /**
     * Converts recorded PCM using a pitch-preserving granular Hann-window overlap-add shifter
     * followed by warm/bright spectral tilt EQ and soft loudness normalization.
     */
    fun convertVoice(
        input: ShortArray,
        sampleRate: Int,
        pitchFactor: Float,
        warmthGain: Float,
        brightnessGain: Float
    ): ShortArray {
        if (input.isEmpty()) return input
        val clampedPitch = pitchFactor.coerceIn(0.55f, 1.85f)
        val shifted = if (abs(clampedPitch - 1.0f) < 0.02f) {
            FloatArray(input.size) { input[it] / 32768f }
        } else {
            granularPitchShift(input, sampleRate, clampedPitch)
        }

        // One-pole low-pass for bass/chest warmth + high-pass residual for air/brightness
        val alpha = 0.14f
        var lpState = 0f
        var peak = 0.01f
        val eqOut = FloatArray(shifted.size)
        for (i in shifted.indices) {
            val x = shifted[i]
            lpState += alpha * (x - lpState)
            val high = x - lpState
            val y = lpState * warmthGain + high * brightnessGain
            eqOut[i] = y
            val a = abs(y)
            if (a > peak) peak = a
        }

        // Normalize smoothly to ~88% peak (loud, clear, zero clipping)
        val normGain = (0.88f / peak).coerceAtMost(3.2f)
        return ShortArray(eqOut.size) { i ->
            val v = (eqOut[i] * normGain).coerceIn(-0.98f, 0.98f)
            (v * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /**
     * Time-preserving pitch shift via Hann-windowed dual-grain overlap-add (keeps speech duration 100% intact).
     */
    private fun granularPitchShift(input: ShortArray, sampleRate: Int, pitch: Float): FloatArray {
        val len = input.size
        val windowSize = (sampleRate * 0.036f).roundToInt().coerceIn(256, 1024)
        val hopOut = windowSize / 4 // 75% overlap for smooth artifact-free speech
        val window = FloatArray(windowSize) { i ->
            (0.5 - 0.5 * cos(2.0 * PI * i / (windowSize - 1))).toFloat()
        }
        val out = FloatArray(len)
        val norm = FloatArray(len)

        var pos = 0
        while (pos < len) {
            for (i in 0 until windowSize) {
                val outIdx = pos + i
                if (outIdx >= len) break
                val srcPos = pos + i * pitch
                val srcIdx = srcPos.toInt()
                if (srcIdx >= len - 1) break
                val frac = srcPos - srcIdx
                val s0 = input[srcIdx] / 32768f
                val s1 = input[srcIdx + 1] / 32768f
                val sample = s0 + (s1 - s0) * frac
                val w = window[i]
                out[outIdx] += sample * w
                norm[outIdx] += w
            }
            pos += hopOut
        }

        for (i in 0 until len) {
            if (norm[i] > 0.001f) out[i] /= norm[i]
        }
        return out
    }

    fun writeWavFile(pcm: ShortArray, sampleRate: Int, outFile: File): File {
        outFile.parentFile?.mkdirs()
        val dataSize = pcm.size * 2
        val byteRate = sampleRate * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort()) // PCM
            putShort(1.toShort()) // Mono
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2.toShort()) // Block align
            putShort(16.toShort()) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteArray(dataSize)
        ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)
        outFile.outputStream().use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
        }
        return outFile
    }

    fun pcmToWavBytes(pcm: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = pcm.size * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort())
            putShort(1.toShort())
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
            asShortBuffer().put(pcm)
        }
        return buf.array()
    }
}

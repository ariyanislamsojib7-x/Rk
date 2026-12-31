package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "ElevenLabsTtsPlayer"

/**
 * Optional ElevenLabs neural TTS client.
 * Requires the user's own API key stored privately in DataStore (never hardcoded).
 */
class ElevenLabsTtsPlayer(private val context: Context) {

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var cancelled = false

    suspend fun testConnection(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = apiKey.trim()
            require(clean.isNotEmpty()) { "Enter your ElevenLabs API key first." }
            val conn = (URL("https://api.elevenlabs.io/v1/user").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("xi-api-key", clean)
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code in 200..299) {
                    "ElevenLabs connected successfully (HTTP $code)."
                } else {
                    throw IllegalStateException("ElevenLabs authentication failed (HTTP $code).")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun synthesizeAndPlay(
        text: String,
        apiKey: String,
        voiceId: String,
        modelId: String = "eleven_v3",
        onStart: () -> Unit = {},
        onComplete: () -> Unit = {}
    ): Boolean {
        val cleanKey = apiKey.trim()
        val cleanVoice = voiceId.trim().ifEmpty { "EXAVITQu4vr4xnSDxMaL" }
        val cleanModel = modelId.trim().ifEmpty { "eleven_v3" }
        if (cleanKey.isEmpty() || text.isBlank()) return false
        stop()
        cancelled = false

        val mp3File = withContext(Dispatchers.IO) {
            try {
                val url = URL("https://api.elevenlabs.io/v1/text-to-speech/$cleanVoice")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 12_000
                    readTimeout = 18_000
                    setRequestProperty("xi-api-key", cleanKey)
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "audio/mpeg")
                }
                val safeText = text
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", " ")
                val body = """{"text":"$safeText","model_id":"$cleanModel"}"""
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    Log.w(TAG, "ElevenLabs TTS returned HTTP $code")
                    conn.disconnect()
                    return@withContext null
                }
                val outFile = File(context.cacheDir, "tasfia_eleven_reply.mp3")
                conn.inputStream.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                conn.disconnect()
                outFile.takeIf { it.exists() && it.length() > 100L }
            } catch (e: Exception) {
                Log.w(TAG, "ElevenLabs synthesis failed: ${e.localizedMessage}")
                null
            }
        } ?: return false

        if (cancelled) return false
        return withContext(Dispatchers.Main) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setVolume(1.0f, 1.0f)
                    setDataSource(mp3File.absolutePath)
                    setOnPreparedListener {
                        if (!cancelled) {
                            onStart()
                            it.start()
                        }
                    }
                    setOnCompletionListener {
                        it.release()
                        if (mediaPlayer === it) mediaPlayer = null
                        if (!cancelled) onComplete()
                    }
                    setOnErrorListener { mp, _, _ ->
                        mp.release()
                        if (mediaPlayer === mp) mediaPlayer = null
                        false
                    }
                    prepareAsync()
                }
                mediaPlayer = player
                true
            } catch (e: Exception) {
                Log.w(TAG, "ElevenLabs playback error: ${e.localizedMessage}")
                false
            }
        }
    }

    fun stop() {
        cancelled = true
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
    }
}

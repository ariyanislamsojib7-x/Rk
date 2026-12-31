package com.example.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.voice.WakeWordEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class ForegroundAssistantService : Service() {

    private var wakeWordEngine: WakeWordEngine? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        wakeWordEngine = WakeWordEngine(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            _stopRequested.tryEmit(Unit)
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val assistantName = intent?.getStringExtra(EXTRA_ASSISTANT_NAME) ?: "Tasfia"
        val wakeWord = intent?.getStringExtra(EXTRA_WAKE_WORD) ?: "Hey Tasfia"
        val localeTag = intent?.getStringExtra(EXTRA_LOCALE_TAG) ?: "bn-BD"
        val alwaysListen = intent?.getBooleanExtra(EXTRA_HANDS_FREE_MODE, false) ?: false
        val startPaused = intent?.getBooleanExtra(EXTRA_START_PAUSED, false) ?: false
        val keepAliveOnly = intent?.getBooleanExtra(EXTRA_KEEP_ALIVE_ONLY, false) ?: false

        val subtitle = when {
            keepAliveOnly -> "Gemini Live active in background — listening & ready"
            alwaysListen -> "Hands-free listening active — tap notification to open"
            else -> wakeWord
        }
        val notification = buildNotification(assistantName, subtitle)
        val startedFg = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            Log.w("ForegroundAssistantSvc", "startForeground failed: ${err.message}")
        }.isSuccess
        if (!startedFg) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireLocks()
        activeInstance = this
        _isServiceRunning.value = true

        if (keepAliveOnly) {
            // Live WebSocket owns the microphone — keep foreground privilege & wake lock alive without stealing the mic!
            wakeWordEngine?.stop()
        } else {
            wakeWordEngine?.start(
                phrase = wakeWord,
                localeTag = localeTag,
                assistantName = assistantName,
                alwaysListen = alwaysListen,
                startPaused = startPaused
            ) { heard ->
                _wakeTriggers.tryEmit(heard)
                if (!alwaysListen) {
                    val openIntent = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(EXTRA_WAKE_TRIGGERED, heard)
                    }
                    runCatching { startActivity(openIntent) }
                }
            }
        }

        return START_STICKY
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock?.isHeld != true) {
                val pm = getSystemService(PowerManager::class.java)
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tasfia:live_voice_wakelock")?.apply {
                    setReferenceCounted(false)
                    acquire(4 * 60 * 60 * 1000L) // Up to 4 hours continuous background voice session
                }
            }
        }
        runCatching {
            if (wifiLock?.isHeld != true) {
                val wm = applicationContext.getSystemService(WifiManager::class.java)
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "tasfia:live_voice_wifilock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        }
        wifiLock = null
    }

    override fun onDestroy() {
        wakeWordEngine?.stop()
        releaseLocks()
        if (activeInstance === this) activeInstance = null
        _isServiceRunning.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopSelfCleanly() {
        wakeWordEngine?.stop()
        releaseLocks()
        if (activeInstance === this) activeInstance = null
        _isServiceRunning.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.fgs_channel_description)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(assistantName: String, subtitle: String): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, ForegroundAssistantService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.fgs_notification_title, assistantName))
            .setContentText(subtitle)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.fgs_action_stop), stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "jarvis_foreground_mic"
        const val NOTIFICATION_ID = 4107
        const val ACTION_START = "com.example.action.START_ASSISTANT"
        const val ACTION_STOP = "com.example.action.STOP_ASSISTANT"
        const val EXTRA_ASSISTANT_NAME = "extra_assistant_name"
        const val EXTRA_WAKE_WORD = "extra_wake_word"
        const val EXTRA_LOCALE_TAG = "extra_locale_tag"
        const val EXTRA_HANDS_FREE_MODE = "extra_hands_free_mode"
        const val EXTRA_START_PAUSED = "extra_start_paused"
        const val EXTRA_KEEP_ALIVE_ONLY = "extra_keep_alive_only"
        const val EXTRA_WAKE_TRIGGERED = "extra_wake_triggered"

        @Volatile
        private var activeInstance: ForegroundAssistantService? = null

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _wakeTriggers = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val wakeTriggers: SharedFlow<String> = _wakeTriggers.asSharedFlow()

        private val _stopRequested = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
        val stopRequested: SharedFlow<Unit> = _stopRequested.asSharedFlow()

        fun setPaused(paused: Boolean) {
            activeInstance?.wakeWordEngine?.setPaused(paused)
        }

        fun updateNotificationSubtitle(assistantName: String, subtitle: String) {
            val svc = activeInstance ?: return
            runCatching {
                val nm = svc.getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIFICATION_ID, svc.buildNotification(assistantName, subtitle))
            }
        }

        fun start(
            context: Context,
            assistantName: String,
            wakeWord: String,
            localeTag: String,
            handsFreeMode: Boolean = false,
            startPaused: Boolean = false,
            keepAliveOnly: Boolean = false
        ) {
            val intent = Intent(context, ForegroundAssistantService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ASSISTANT_NAME, assistantName)
                putExtra(EXTRA_WAKE_WORD, wakeWord)
                putExtra(EXTRA_LOCALE_TAG, localeTag)
                putExtra(EXTRA_HANDS_FREE_MODE, handsFreeMode)
                putExtra(EXTRA_START_PAUSED, startPaused)
                putExtra(EXTRA_KEEP_ALIVE_ONLY, keepAliveOnly)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Log.w("ForegroundAssistantSvc", "Could not start foreground service: ${err.message}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ForegroundAssistantService::class.java))
            activeInstance = null
            _isServiceRunning.value = false
        }
    }
}

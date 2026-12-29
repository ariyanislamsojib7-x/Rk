package com.example.services

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NotificationDigest(
    val key: String,
    val appPackage: String,
    val title: String,
    val preview: String,
    val timestamp: Long,
    val fullPackage: String = "",
    val isIncomingCall: Boolean = false
)

/**
 * Optional read-only Notification Listener active only when the user explicitly enables it
 * inside Android System Settings > Notification access. Filters out sensitive OTP messages.
 */
class JarvisNotificationListenerService : NotificationListenerService() {

    private val sensitiveTokens = listOf("otp", "verification code", "passcode", "one-time", "pin ")

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
        if (sbn == null || sbn.packageName == packageName) return
        val notification = sbn.notification ?: return
        val isCall = notification.category == Notification.CATEGORY_CALL
        if (sbn.isOngoing && !isCall) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val combined = "$title $text".lowercase()
        if (title.isEmpty() && text.isEmpty()) return
        val isSensitive = sensitiveTokens.any { combined.contains(it) }
        val safeText = if (isSensitive) "[Sensitive code hidden for privacy]" else text.take(160)
        val appLabel = sbn.packageName.substringAfterLast('.')
        val important = isCall || listOf("urgent", "important", "missed call", "payment", "alert", "due").any { combined.contains(it) }
        val digest = NotificationDigest(
            key = sbn.key,
            appPackage = appLabel,
            title = title.ifEmpty { "Notification" },
            preview = safeText,
            timestamp = sbn.postTime,
            fullPackage = sbn.packageName,
            isIncomingCall = isCall
        )
        _incomingEvents.tryEmit(digest)
        runCatching {
            val dao = com.example.data.JarvisDatabase.getInstance(applicationContext).notificationLogDao()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                dao.insert(
                    com.example.data.NotificationLogEntity(
                        appName = appLabel,
                        packageName = sbn.packageName,
                        title = digest.title,
                        preview = safeText,
                        isImportant = important,
                        timestamp = sbn.postTime
                    )
                )
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    private fun refreshNotifications() {
        val current = runCatching { activeNotifications }.getOrNull() ?: return
        val items = current
            .filter { it.packageName != packageName && !it.isOngoing }
            .mapNotNull { sbn ->
                val extras = sbn.notification.extras
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                val combined = "$title $text".lowercase()
                if (title.isEmpty() && text.isEmpty()) return@mapNotNull null
                val safeText = if (sensitiveTokens.any { combined.contains(it) }) {
                    "[Sensitive code hidden for privacy]"
                } else {
                    text.take(120)
                }
                NotificationDigest(
                    key = sbn.key,
                    appPackage = sbn.packageName.substringAfterLast('.'),
                    title = title.ifEmpty { "Notification" },
                    preview = safeText,
                    timestamp = sbn.postTime,
                    fullPackage = sbn.packageName,
                    isIncomingCall = sbn.notification.category == Notification.CATEGORY_CALL
                )
            }
            .sortedByDescending { it.timestamp }
            .take(10)
        _activeDigest.value = items
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activeDigest = MutableStateFlow<List<NotificationDigest>>(emptyList())
        val activeDigest: StateFlow<List<NotificationDigest>> = _activeDigest.asStateFlow()

        private val _incomingEvents = MutableSharedFlow<NotificationDigest>(extraBufferCapacity = 8)
        val incomingEvents: SharedFlow<NotificationDigest> = _incomingEvents.asSharedFlow()
    }
}

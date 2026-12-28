package com.example.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.accessibility.JarvisAccessibilityService
import com.example.services.ForegroundAssistantService
import com.example.services.JarvisNotificationListenerService

data class PermissionStatusItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val granted: Boolean,
    val isSystemSetting: Boolean = false,
    val runtimePermission: String? = null
)

class PermissionManager(private val context: Context) {

    fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasMicrophone(): Boolean = isGranted(Manifest.permission.RECORD_AUDIO)
    fun hasContacts(): Boolean = isGranted(Manifest.permission.READ_CONTACTS)
    fun hasCallPhone(): Boolean = isGranted(Manifest.permission.CALL_PHONE)
    fun hasNotifications(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

    fun hasAccessibility(): Boolean = JarvisAccessibilityService.isConnected.value
    fun hasNotificationAccess(): Boolean = JarvisNotificationListenerService.isConnected.value
    fun isForegroundListening(): Boolean = ForegroundAssistantService.isServiceRunning.value

    fun getAllStatuses(): List<PermissionStatusItem> = listOf(
        PermissionStatusItem(
            id = "mic",
            title = "Microphone",
            subtitle = "Voice commands and user-enabled wake word listening",
            granted = hasMicrophone(),
            runtimePermission = Manifest.permission.RECORD_AUDIO
        ),
        PermissionStatusItem(
            id = "contacts",
            title = "Contacts",
            subtitle = "Find contacts by name or kinship alias (e.g., বাবা / Father)",
            granted = hasContacts(),
            runtimePermission = Manifest.permission.READ_CONTACTS
        ),
        PermissionStatusItem(
            id = "call",
            title = "Phone Call",
            subtitle = "Direct calling only after your explicit confirmation",
            granted = hasCallPhone(),
            runtimePermission = Manifest.permission.CALL_PHONE
        ),
        PermissionStatusItem(
            id = "notif",
            title = "Post Notifications",
            subtitle = "Required for persistent listening indicator on Android 13+",
            granted = hasNotifications(),
            runtimePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.POST_NOTIFICATIONS
            } else null
        ),
        PermissionStatusItem(
            id = "accessibility",
            title = "Accessibility Control",
            subtitle = "Optional screen reading, scrolling, and safe UI taps",
            granted = hasAccessibility(),
            isSystemSetting = true
        ),
        PermissionStatusItem(
            id = "notif_listener",
            title = "Notification Access",
            subtitle = "Optional read-only notification summary (OTP redacted)",
            granted = hasNotificationAccess(),
            isSystemSetting = true
        )
    )
}

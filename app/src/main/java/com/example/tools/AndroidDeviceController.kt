package com.example.tools

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.net.URLEncoder

class AndroidDeviceController(
    private val context: Context,
    private val appLauncher: AppLauncher
) {

    fun collectTelemetry(): DeviceTelemetry =
        collectBaseTelemetry(installedAppCount = appLauncher.getLaunchableApps().size)

    fun collectQuickTelemetry(cachedAppCount: Int): DeviceTelemetry =
        collectBaseTelemetry(installedAppCount = cachedAppCount)

    private fun collectBaseTelemetry(installedAppCount: Int): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val networkType = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val availStorageGb = stat.availableBytes / (1024f * 1024f * 1024f)
        val totalStorageGb = stat.totalBytes / (1024f * 1024f * 1024f)

        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val availRamGb = memInfo.availMem / (1024f * 1024f * 1024f)
        val totalRamGb = memInfo.totalMem / (1024f * 1024f * 1024f)

        val audioManager = context.getSystemService(AudioManager::class.java)
        val mediaActive = audioManager?.isMusicActive == true

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempC = tempTenths / 10f,
            networkType = networkType,
            availableStorageGb = availStorageGb,
            totalStorageGb = totalStorageGb,
            availableRamGb = availRamGb,
            totalRamGb = totalRamGb,
            installedAppCount = installedAppCount,
            mediaActive = mediaActive,
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    fun openCamera(mode: String = "photo", facing: String = "rear"): ToolExecutionResult {
        val intent = if (mode.lowercase().contains("video")) {
            Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)
        } else {
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        }.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (facing.lowercase().contains("front") || facing.lowercase().contains("selfie")) {
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
            }
        }
        return startIntent(
            intent,
            toolName = "open_camera",
            successMsg = "Opened the $facing camera in $mode mode."
        )
    }

    fun openGallery(): ToolExecutionResult {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            type = "image/*"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(intent, "open_gallery", "Opened the gallery app.")
    }

    fun controlMedia(action: String): ToolExecutionResult {
        val audioManager = context.getSystemService(AudioManager::class.java)
            ?: return ToolExecutionResult("media_control", ExecutionStatus.FAILED, "AudioManager unavailable.")
        val keyCode = when (action.lowercase()) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause", "stop" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "toggle", "play_pause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return try {
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            ToolExecutionResult(
                toolName = "media_control",
                status = ExecutionStatus.SUCCESS,
                message = "Sent media \"$action\" command to active media session."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "media_control",
                status = ExecutionStatus.FAILED,
                message = "Media control failed: ${e.localizedMessage ?: "no active player"}"
            )
        }
    }

    fun searchGoogle(query: String): ToolExecutionResult {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=$encoded")
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(intent, "search_google", "Opened Google search for \"$query\".")
    }

    fun openWebsite(rawUrl: String): ToolExecutionResult {
        val url = rawUrl.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        if (parsed == null || (scheme != "https" && scheme != "http")) {
            return ToolExecutionResult(
                toolName = "open_website",
                status = ExecutionStatus.FAILED,
                message = "Only http/https websites can be opened safely."
            )
        }
        val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(intent, "open_website", "Opened $url.")
    }

    fun shareText(text: String, title: String = "Share via"): ToolExecutionResult {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(chooser, "share_text", "Opened the Android share sheet.")
    }

    fun openDialer(phoneNumber: String): ToolExecutionResult {
        val cleaned = phoneNumber.replace(Regex("[^+0-9]"), "")
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(intent, "open_dialer", "Opened phone dialer for $cleaned.")
    }

    fun placeCallConfirmed(phoneNumber: String): ToolExecutionResult {
        val cleaned = phoneNumber.replace(Regex("[^+0-9]"), "")
        if (cleaned.isEmpty()) {
            return ToolExecutionResult("call_phone", ExecutionStatus.FAILED, "Missing phone number.")
        }
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        return if (hasCallPermission) {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$cleaned")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startIntent(intent, "call_phone", "Placing call to $cleaned.")
        } else {
            openDialer(cleaned).copy(
                message = "CALL_PHONE permission is not granted, so I opened the dialer with $cleaned ready.",
                requiredPermission = Manifest.permission.CALL_PHONE
            )
        }
    }

    fun openSms(phoneNumber: String, body: String): ToolExecutionResult {
        val cleaned = phoneNumber.replace(Regex("[^+0-9]"), "")
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleaned")).apply {
            putExtra("sms_body", body)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(
            intent,
            "prepare_sms",
            "Opened SMS composer with your draft message ready for review."
        )
    }

    fun openEmail(to: String, subject: String, body: String): ToolExecutionResult {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to)}")).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(
            intent,
            "prepare_email",
            "Opened email composer with your draft ready to review and send."
        )
    }

    fun openDownloads(): ToolExecutionResult {
        val candidates = listOf(
            Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS),
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(
                    android.provider.DocumentsContract.buildRootUri(
                        "com.android.externalstorage.documents",
                        "primary"
                    ),
                    android.provider.DocumentsContract.Document.MIME_TYPE_DIR
                )
            },
            Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching { context.startActivity(intent) }.isSuccess
            if (launched) {
                return ToolExecutionResult(
                    toolName = "open_downloads",
                    status = ExecutionStatus.OPENED,
                    message = "Opened Downloads & browser download history. Tap any APK to install it."
                )
            }
        }
        return ToolExecutionResult(
            toolName = "open_downloads",
            status = ExecutionStatus.FAILED,
            message = "Could not open Downloads folder on this device."
        )
    }

    fun openSettingsScreen(section: String): ToolExecutionResult {
        val key = section.lowercase().trim()
        val action = when (key) {
            "wifi", "wi-fi", "internet" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume", "audio" -> Settings.ACTION_SOUND_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "notification", "notifications", "notification_listener" ->
                "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "apps", "applications", "manage_apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "security" -> Settings.ACTION_SECURITY_SETTINGS
            "language", "locale" -> Settings.ACTION_LOCALE_SETTINGS
            "date", "time" -> Settings.ACTION_DATE_SETTINGS
            "network", "wireless" -> Settings.ACTION_WIRELESS_SETTINGS
            "permissions", "app_info", "app" -> {
                val appIntent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                return startIntent(appIntent, "open_settings", "Opened Tasfiya Ai app permission settings.")
            }
            "airplane", "flight" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "hotspot", "tethering", "wifi_hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
            "data", "mobile_data", "cellular" -> Settings.ACTION_DATA_ROAMING_SETTINGS
            "battery_saver", "power_saver" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "developer", "dev_options" -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "unknown_apps", "unknown_sources", "install_apps" -> {
                val unknownIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                return startIntent(unknownIntent, "open_settings", "Opened Install Unknown Apps setting for Tasfiya Ai.")
            }
            "about", "about_phone", "device_info", "phone_info" -> Settings.ACTION_DEVICE_INFO_SETTINGS
            "privacy" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.ACTION_PRIVACY_SETTINGS else Settings.ACTION_SECURITY_SETTINGS
            "vpn" -> Settings.ACTION_VPN_SETTINGS
            "nfc" -> Settings.ACTION_NFC_SETTINGS
            "cast" -> Settings.ACTION_CAST_SETTINGS
            "sim", "network_operator", "carrier" -> Settings.ACTION_NETWORK_OPERATOR_SETTINGS
            "keyboard", "input" -> Settings.ACTION_INPUT_METHOD_SETTINGS
            "default_apps" -> Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS
            "home_app", "launcher" -> Settings.ACTION_HOME_SETTINGS
            "accounts", "sync" -> Settings.ACTION_SYNC_SETTINGS
            "battery_optimization", "ignore_battery" -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            "overlay", "draw_over" -> {
                val ovIntent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                return startIntent(ovIntent, "open_settings", "Opened Display Over Other Apps settings.")
            }
            "usage", "usage_access" -> Settings.ACTION_USAGE_ACCESS_SETTINGS
            "downloads", "files", "download" -> return openDownloads()
            "main", "all", "settings", "general", "" -> Settings.ACTION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        val note = if (key in listOf("wifi", "wi-fi", "bluetooth", "airplane", "hotspot", "data")) {
            "Android restricts silent toggling of $section, so I opened official $section settings."
        } else {
            "Opened Android ${section.ifBlank { "main" }} settings."
        }
        return startIntent(intent, "open_settings", note)
    }

    fun installApkFromUri(uri: Uri, displayName: String = "app.apk"): ToolExecutionResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                )
            }
            return ToolExecutionResult(
                toolName = "install_apk",
                status = ExecutionStatus.NEEDS_PERMISSION,
                message = "Allow \"Install unknown apps\" for Tasfiya Ai, then pick \"$displayName\" again to install."
            )
        }
        return try {
            val installUri = try {
                val testIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(testIntent)
                return ToolExecutionResult(
                    toolName = "install_apk",
                    status = ExecutionStatus.OPENED,
                    message = "Opened Android Package Installer for \"$displayName\". Confirm Install on screen."
                )
            } catch (_: Exception) {
                // Copy browser/document URI into app cache and serve via FileProvider
                val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "pending_install.apk" }
                val apkFile = java.io.File(context.cacheDir, "apk_install/$safeName").apply {
                    parentFile?.mkdirs()
                }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    apkFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Cannot read APK file stream.")
                androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
            }
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(installUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            ToolExecutionResult(
                toolName = "install_apk",
                status = ExecutionStatus.OPENED,
                message = "Opened Android Package Installer for \"$displayName\". Confirm Install on screen."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "install_apk",
                status = ExecutionStatus.FAILED,
                message = "Could not launch APK installer: ${e.localizedMessage ?: "Unsupported file"}"
            )
        }
    }

    fun runSmartRoutine(preset: String): ToolExecutionResult {
        return when (preset.lowercase()) {
            "night", "sleep", "bedtime" -> {
                setTorch(false)
                setRingerMode("vibrate")
                controlBrightness("min")
                controlVolume("set", 15)
                ToolExecutionResult("smart_routine", ExecutionStatus.SUCCESS, "Night mode active: Vibrate, low brightness, torch off, volume 15%.")
            }
            "meeting", "silent", "focus" -> {
                setRingerMode("vibrate")
                controlVolume("mute")
                controlBrightness("set", 35)
                ToolExecutionResult("smart_routine", ExecutionStatus.SUCCESS, "Meeting mode active: Vibrate, media muted, brightness 35%.")
            }
            "outdoor", "outside", "bright" -> {
                setRingerMode("normal")
                controlVolume("set", 85)
                controlBrightness("max")
                ToolExecutionResult("smart_routine", ExecutionStatus.SUCCESS, "Outdoor mode active: Normal ringer, volume 85%, max brightness.")
            }
            else -> ToolExecutionResult("smart_routine", ExecutionStatus.FAILED, "Unknown routine: $preset. Try night, meeting, or outdoor.")
        }
    }

    fun createAlarm(hour: Int, minute: Int, label: String): ToolExecutionResult {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, safeHour)
            putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Jarvis Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(
            intent,
            "create_alarm",
            "Prepared alarm for %02d:%02d (%s).".format(safeHour, safeMinute, label.ifBlank { "Jarvis Alarm" })
        )
    }

    fun createTimer(seconds: Int, label: String): ToolExecutionResult {
        val safeSeconds = seconds.coerceIn(1, 86400)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Jarvis Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(
            intent,
            "create_timer",
            "Prepared timer for ${safeSeconds}s (${label.ifBlank { "Jarvis Timer" }})."
        )
    }

    fun createCalendarEvent(title: String, description: String, startMillis: Long?): ToolExecutionResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Reminder" })
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            if (startMillis != null && startMillis > 0L) {
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 3_600_000L)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(
            intent,
            "create_calendar_event",
            "Opened calendar to save event \"$title\"."
        )
    }

    fun openCalculator(): ToolExecutionResult {
        val calcIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startIntent(calcIntent, "open_calculator", "Opened the Calculator app.")
    }

    fun setTorch(enabled: Boolean): ToolExecutionResult {
        return try {
            val cm = context.getSystemService(CameraManager::class.java)
                ?: return ToolExecutionResult("toggle_flashlight", ExecutionStatus.FAILED, "CameraManager unavailable.")
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolExecutionResult("toggle_flashlight", ExecutionStatus.FAILED, "No camera flash found on this device.")
            cm.setTorchMode(cameraId, enabled)
            ToolExecutionResult(
                toolName = "toggle_flashlight",
                status = ExecutionStatus.SUCCESS,
                message = if (enabled) "Flashlight turned ON." else "Flashlight turned OFF."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "toggle_flashlight",
                status = ExecutionStatus.FAILED,
                message = "Flashlight control failed: ${e.localizedMessage ?: "busy"}"
            )
        }
    }

    fun controlVolume(action: String, levelPercent: Int? = null): ToolExecutionResult {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return ToolExecutionResult("set_volume", ExecutionStatus.FAILED, "AudioManager unavailable.")
        val stream = AudioManager.STREAM_MUSIC
        val maxVol = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        return try {
            when (action.lowercase()) {
                "up", "increase", "raise" -> {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult("set_volume", ExecutionStatus.SUCCESS, "Volume increased.")
                }
                "down", "decrease", "lower" -> {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult("set_volume", ExecutionStatus.SUCCESS, "Volume decreased.")
                }
                "max", "full" -> {
                    am.setStreamVolume(stream, maxVol, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult("set_volume", ExecutionStatus.SUCCESS, "Media volume set to maximum.")
                }
                "mute", "zero" -> {
                    am.setStreamVolume(stream, 0, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult("set_volume", ExecutionStatus.SUCCESS, "Media volume muted.")
                }
                "unmute" -> {
                    am.setStreamVolume(stream, (maxVol * 0.6f).toInt().coerceAtLeast(1), AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult("set_volume", ExecutionStatus.SUCCESS, "Media volume restored.")
                }
                "set" -> {
                    val pct = (levelPercent ?: 60).coerceIn(0, 100)
                    val target = ((pct / 100f) * maxVol).toInt().coerceIn(0, maxVol)
                    am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult("set_volume", ExecutionStatus.SUCCESS, "Media volume set to $pct%.")
                }
                else -> ToolExecutionResult("set_volume", ExecutionStatus.FAILED, "Unknown volume action: $action.")
            }
        } catch (e: Exception) {
            ToolExecutionResult("set_volume", ExecutionStatus.FAILED, "Volume control failed: ${e.localizedMessage}")
        }
    }

    fun controlBrightness(action: String, levelPercent: Int? = null): ToolExecutionResult {
        if (!Settings.System.canWrite(context)) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                        .apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                )
            }
            return ToolExecutionResult(
                toolName = "set_brightness",
                status = ExecutionStatus.NEEDS_PERMISSION,
                message = "Allow \"Modify System Settings\" so Tasfiya Ai can adjust brightness by voice."
            )
        }
        return try {
            val cr = context.contentResolver
            val current = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
            val next = when (action.lowercase()) {
                "up", "increase" -> (current + 52).coerceAtMost(255)
                "down", "decrease" -> (current - 52).coerceAtLeast(12)
                "max", "full" -> 255
                "min", "low" -> 18
                "set" -> (((levelPercent ?: 60).coerceIn(5, 100) / 100f) * 255f).toInt()
                else -> current
            }
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, next)
            val pct = ((next / 255f) * 100f).toInt()
            ToolExecutionResult("set_brightness", ExecutionStatus.SUCCESS, "Screen brightness set to $pct%.")
        } catch (e: Exception) {
            ToolExecutionResult("set_brightness", ExecutionStatus.FAILED, "Brightness change failed: ${e.localizedMessage}")
        }
    }

    fun setRingerMode(mode: String): ToolExecutionResult {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return ToolExecutionResult("set_ringer_mode", ExecutionStatus.FAILED, "AudioManager unavailable.")
        val nm = context.getSystemService(NotificationManager::class.java)
        return try {
            when (mode.lowercase()) {
                "normal", "ring", "sound" -> {
                    am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    ToolExecutionResult("set_ringer_mode", ExecutionStatus.SUCCESS, "Ringer set to Normal.")
                }
                "vibrate" -> {
                    am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    ToolExecutionResult("set_ringer_mode", ExecutionStatus.SUCCESS, "Ringer set to Vibrate.")
                }
                "silent", "mute" -> {
                    if (nm?.isNotificationPolicyAccessGranted == true) {
                        am.ringerMode = AudioManager.RINGER_MODE_SILENT
                        ToolExecutionResult("set_ringer_mode", ExecutionStatus.SUCCESS, "Phone set to Silent mode.")
                    } else {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
                        }
                        ToolExecutionResult("set_ringer_mode", ExecutionStatus.NEEDS_PERMISSION, "Allow Do Not Disturb access for Silent mode.")
                    }
                }
                else -> ToolExecutionResult("set_ringer_mode", ExecutionStatus.FAILED, "Use normal, vibrate, or silent.")
            }
        } catch (e: Exception) {
            ToolExecutionResult("set_ringer_mode", ExecutionStatus.FAILED, "Ringer mode failed: ${e.localizedMessage}")
        }
    }

    fun setAutoRotate(enabled: Boolean): ToolExecutionResult {
        if (!Settings.System.canWrite(context)) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                        .apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                )
            }
            return ToolExecutionResult(
                toolName = "set_auto_rotate",
                status = ExecutionStatus.NEEDS_PERMISSION,
                message = "Allow \"Modify System Settings\" to toggle screen auto-rotate."
            )
        }
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (enabled) 1 else 0
            )
            ToolExecutionResult("set_auto_rotate", ExecutionStatus.SUCCESS, if (enabled) "Auto-rotate enabled." else "Auto-rotate locked.")
        }.getOrElse { err ->
            ToolExecutionResult("set_auto_rotate", ExecutionStatus.FAILED, "Could not update auto-rotate: ${err.localizedMessage}")
        }
    }

    fun openPlayStoreSearch(query: String): ToolExecutionResult {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$q")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val launched = runCatching { context.startActivity(marketIntent) }.isSuccess
        if (launched) {
            return ToolExecutionResult("search_play_store", ExecutionStatus.OPENED, "Opened Play Store search for \"$query\".")
        }
        return openWebsite("https://play.google.com/store/search?q=$q")
    }

    private fun startIntent(intent: Intent, toolName: String, successMsg: String): ToolExecutionResult {
        return try {
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = toolName,
                status = ExecutionStatus.OPENED,
                message = successMsg
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = toolName,
                status = ExecutionStatus.FAILED,
                message = "Could not complete $toolName: ${e.localizedMessage ?: "No compatible app found."}"
            )
        }
    }
}

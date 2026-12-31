package com.example.tools

import android.Manifest
import com.example.accessibility.AccessibilityController
import com.example.data.MemoryManager
import com.example.data.NoteDao
import com.example.data.NoteEntity
import org.json.JSONArray
import org.json.JSONObject

class ToolRegistry(
    private val appLauncher: AppLauncher,
    private val contactManager: ContactManager,
    private val whatsAppController: WhatsAppController,
    private val youTubeController: YouTubeController,
    private val deviceController: AndroidDeviceController,
    private val accessibilityController: AccessibilityController,
    private val memoryManager: MemoryManager,
    private val noteDao: NoteDao,
    private val onRequestScreenInspect: suspend (String) -> ToolExecutionResult,
    private val onRequestFilePicker: (String) -> ToolExecutionResult,
    private val onRequestPhotoPicker: () -> ToolExecutionResult,
    private val onRequestApkPicker: () -> ToolExecutionResult
) {
    private val tools = linkedMapOf<String, JarvisTool>()

    init {
        registerDefaults()
    }

    fun register(tool: JarvisTool) {
        tools[tool.name] = tool
    }

    fun getTool(name: String): JarvisTool? = tools[name]

    fun getAllTools(): List<JarvisTool> = tools.values.toList()

    fun buildPromptCatalog(): String = buildString {
        tools.values.forEach { tool ->
            val params = tool.parameters.joinToString(",") { "${it.name}${if (it.required) "*" else ""}" }
            val confirm = if (tool.isSensitive) " [CONFIRM]" else ""
            append("- ${tool.name}")
            if (params.isNotEmpty()) append("($params)")
            append("$confirm: ${tool.description.substringBefore('.')}\n")
        }
    }

    /**
     * Generates official Gemini Live BidiGenerateContent `functionDeclarations`
     * for full A-to-Z voice control over the Android phone.
     */
    fun buildGeminiLiveToolsJson(): JSONArray {
        val declarations = JSONArray()
        tools.values.forEach { tool ->
            val properties = JSONObject()
            val required = JSONArray()
            tool.parameters.forEach { p ->
                properties.put(p.name, JSONObject().apply {
                    put("type", "STRING")
                    put("description", p.description)
                })
                if (p.required) required.put(p.name)
            }
            val schema = JSONObject().apply {
                put("type", "OBJECT")
                put("properties", properties)
                if (required.length() > 0) {
                    put("required", required)
                }
            }
            declarations.put(JSONObject().apply {
                put("name", tool.name)
                put("description", tool.description)
                if (tool.parameters.isNotEmpty()) {
                    put("parameters", schema)
                }
            })
        }
        return JSONArray().apply {
            put(JSONObject().apply {
                put("functionDeclarations", declarations)
            })
        }
    }

    private fun registerDefaults() {
        // A. App Control
        register(
            JarvisTool(
                name = "open_app",
                description = "Launch an installed Android application by English or Bengali name or package name.",
                category = ToolCategory.APPS,
                parameters = listOf(ToolParameter("app_name", "App name e.g. Facebook, WhatsApp, YouTube, Chrome", true)),
                execute = { params -> appLauncher.launchApp(params["app_name"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "go_home",
                description = "Return to the Android home screen.",
                category = ToolCategory.APPS,
                execute = { appLauncher.goHome() }
            )
        )

        // B. Camera & Media
        register(
            JarvisTool(
                name = "open_camera",
                description = "Open the device camera in photo or video mode, front or rear facing.",
                category = ToolCategory.CAMERA_MEDIA,
                parameters = listOf(
                    ToolParameter("mode", "photo or video", false),
                    ToolParameter("facing", "rear or front", false)
                ),
                execute = { params ->
                    deviceController.openCamera(
                        mode = params["mode"].orEmpty().ifBlank { "photo" },
                        facing = params["facing"].orEmpty().ifBlank { "rear" }
                    )
                }
            )
        )
        register(
            JarvisTool(
                name = "open_gallery",
                description = "Open the Android gallery app to view photos.",
                category = ToolCategory.CAMERA_MEDIA,
                execute = { deviceController.openGallery() }
            )
        )
        register(
            JarvisTool(
                name = "pick_photo",
                description = "Open the zero-permission Android Photo Picker so the user can choose a photo for viewing or AI analysis.",
                category = ToolCategory.CAMERA_MEDIA,
                execute = { onRequestPhotoPicker() }
            )
        )
        register(
            JarvisTool(
                name = "media_control",
                description = "Control active media playback session (play, pause, toggle, next, previous).",
                category = ToolCategory.CAMERA_MEDIA,
                parameters = listOf(ToolParameter("action", "play, pause, toggle, next, or previous", true)),
                execute = { params -> deviceController.controlMedia(params["action"].orEmpty().ifBlank { "toggle" }) }
            )
        )

        // C. Communication (Safe confirmation required!)
        register(
            JarvisTool(
                name = "find_contact",
                description = "Search authorized Android contacts by name or kinship alias (father/বাবা, mother/মা, etc.).",
                category = ToolCategory.COMMUNICATION,
                requiredPermission = Manifest.permission.READ_CONTACTS,
                parameters = listOf(ToolParameter("query", "Contact name or relationship", true)),
                execute = { params ->
                    if (!contactManager.hasReadContactsPermission()) {
                        ToolExecutionResult(
                            toolName = "find_contact",
                            status = ExecutionStatus.NEEDS_PERMISSION,
                            message = "Contacts permission is needed to search your contacts.",
                            requiredPermission = Manifest.permission.READ_CONTACTS
                        )
                    } else {
                        val matches = contactManager.findContacts(params["query"].orEmpty())
                        if (matches.isEmpty()) {
                            ToolExecutionResult(
                                toolName = "find_contact",
                                status = ExecutionStatus.FAILED,
                                message = "No contacts matched \"${params["query"].orEmpty()}\"."
                            )
                        } else {
                            ToolExecutionResult(
                                toolName = "find_contact",
                                status = ExecutionStatus.SUCCESS,
                                message = "Found ${matches.size} matching contact(s): ${matches.joinToString { "${it.name} (${it.phoneNumber})" }}",
                                matchingContacts = matches
                            )
                        }
                    }
                }
            )
        )
        register(
            JarvisTool(
                name = "prepare_whatsapp",
                description = "Prepare a WhatsApp message to a contact or phone number for user review and sending (never auto-sends).",
                category = ToolCategory.COMMUNICATION,
                isSensitive = true,
                parameters = listOf(
                    ToolParameter("recipient", "Contact name, relationship, or phone number", true),
                    ToolParameter("message", "Draft message text", true),
                    ToolParameter("phone", "Resolved phone number if already known", false)
                ),
                execute = { params ->
                    whatsAppController.openChatPrepared(
                        phoneNumber = params["phone"]?.ifBlank { null },
                        message = params["message"].orEmpty(),
                        recipientName = params["recipient"]
                    )
                }
            )
        )
        register(
            JarvisTool(
                name = "call_phone",
                description = "Initiate a phone call to a contact or number ONLY after explicit user confirmation.",
                category = ToolCategory.COMMUNICATION,
                requiredPermission = Manifest.permission.CALL_PHONE,
                isSensitive = true,
                parameters = listOf(
                    ToolParameter("recipient", "Contact name or relationship", true),
                    ToolParameter("phone", "Phone number to call", false)
                ),
                execute = { params ->
                    val number = params["phone"].orEmpty().ifBlank { params["recipient"].orEmpty() }
                    deviceController.placeCallConfirmed(number)
                }
            )
        )
        register(
            JarvisTool(
                name = "open_dialer",
                description = "Open the phone dialer prefilled with a number (safe, does not place the call).",
                category = ToolCategory.COMMUNICATION,
                parameters = listOf(ToolParameter("phone", "Phone number", false)),
                execute = { params -> deviceController.openDialer(params["phone"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "prepare_sms",
                description = "Open the SMS app with recipient and draft text ready for review.",
                category = ToolCategory.COMMUNICATION,
                isSensitive = true,
                parameters = listOf(
                    ToolParameter("phone", "Phone number or recipient", false),
                    ToolParameter("message", "SMS draft text", true)
                ),
                execute = { params ->
                    deviceController.openSms(params["phone"].orEmpty(), params["message"].orEmpty())
                }
            )
        )
        register(
            JarvisTool(
                name = "prepare_email",
                description = "Open the email composer with recipient, subject, and body ready to review.",
                category = ToolCategory.COMMUNICATION,
                isSensitive = true,
                parameters = listOf(
                    ToolParameter("to", "Recipient email address", false),
                    ToolParameter("subject", "Email subject", false),
                    ToolParameter("body", "Email message body", true)
                ),
                execute = { params ->
                    deviceController.openEmail(
                        to = params["to"].orEmpty(),
                        subject = params["subject"].orEmpty(),
                        body = params["body"].orEmpty()
                    )
                }
            )
        )

        // D. Internet & Search
        register(
            JarvisTool(
                name = "search_google",
                description = "Search Google in the browser.",
                category = ToolCategory.INTERNET,
                parameters = listOf(ToolParameter("query", "Search query", true)),
                execute = { params -> deviceController.searchGoogle(params["query"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "search_youtube",
                description = "Search YouTube for a video or song (supports Bengali and English queries).",
                category = ToolCategory.INTERNET,
                parameters = listOf(ToolParameter("query", "Song or video search query", true)),
                execute = { params -> youTubeController.searchYouTube(params["query"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "open_website",
                description = "Open an http/https website URL in the browser.",
                category = ToolCategory.INTERNET,
                parameters = listOf(ToolParameter("url", "Website URL", true)),
                execute = { params -> deviceController.openWebsite(params["url"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "share_text",
                description = "Open Android share sheet to share text or a link with another app.",
                category = ToolCategory.INTERNET,
                parameters = listOf(ToolParameter("text", "Text or URL to share", true)),
                execute = { params -> deviceController.shareText(params["text"].orEmpty()) }
            )
        )

        // E. Device Settings & Telemetry
        register(
            JarvisTool(
                name = "open_settings",
                description = "Open any official Android settings screen: main, wifi, bluetooth, display, sound, accessibility, notification, storage, battery, battery_saver, apps, permissions, security, privacy, about, language, date, network, airplane, location, hotspot, data, vpn, nfc, sim, cast, keyboard, default_apps, home_app, accounts, developer, unknown_apps, downloads, overlay, usage, battery_optimization.",
                category = ToolCategory.SETTINGS,
                parameters = listOf(ToolParameter("section", "Settings section name", true)),
                execute = { params -> deviceController.openSettingsScreen(params["section"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "get_battery_status",
                description = "Read real device battery percentage, charging status, temperature, RAM, and storage.",
                category = ToolCategory.SETTINGS,
                execute = {
                    val t = deviceController.collectTelemetry()
                    ToolExecutionResult(
                        toolName = "get_battery_status",
                        status = ExecutionStatus.SUCCESS,
                        message = "Battery ${t.batteryPercent}% (${if (t.isCharging) "Charging" else "Discharging"}, ${t.batteryTempC}°C) • Network: ${t.networkType} • Free storage: %.1f GB • Free RAM: %.1f GB.".format(
                            t.availableStorageGb,
                            t.availableRamGb
                        )
                    )
                }
            )
        )

        // F. Productivity
        register(
            JarvisTool(
                name = "create_alarm",
                description = "Prepare an Android alarm via Clock app.",
                category = ToolCategory.PRODUCTIVITY,
                parameters = listOf(
                    ToolParameter("hour", "Hour 0-23", true),
                    ToolParameter("minute", "Minute 0-59", false),
                    ToolParameter("label", "Alarm label", false)
                ),
                execute = { params ->
                    val hour = params["hour"]?.toIntOrNull() ?: 7
                    val minute = params["minute"]?.toIntOrNull() ?: 0
                    deviceController.createAlarm(hour, minute, params["label"].orEmpty())
                }
            )
        )
        register(
            JarvisTool(
                name = "create_timer",
                description = "Prepare a countdown timer via Clock app.",
                category = ToolCategory.PRODUCTIVITY,
                parameters = listOf(
                    ToolParameter("seconds", "Duration in seconds", true),
                    ToolParameter("label", "Timer label", false)
                ),
                execute = { params ->
                    val seconds = params["seconds"]?.toIntOrNull() ?: 60
                    deviceController.createTimer(seconds, params["label"].orEmpty())
                }
            )
        )
        register(
            JarvisTool(
                name = "create_calendar_event",
                description = "Open Calendar prefilled with a new event/reminder.",
                category = ToolCategory.PRODUCTIVITY,
                parameters = listOf(
                    ToolParameter("title", "Event title", true),
                    ToolParameter("description", "Event details", false)
                ),
                execute = { params ->
                    deviceController.createCalendarEvent(
                        title = params["title"].orEmpty(),
                        description = params["description"].orEmpty(),
                        startMillis = null
                    )
                }
            )
        )
        register(
            JarvisTool(
                name = "open_calculator",
                description = "Launch the Calculator app.",
                category = ToolCategory.PRODUCTIVITY,
                execute = { deviceController.openCalculator() }
            )
        )
        register(
            JarvisTool(
                name = "open_file_picker",
                description = "Open the Android Storage Access Framework document picker (e.g., for PDFs or text documents) without broad storage permissions.",
                category = ToolCategory.PRODUCTIVITY,
                parameters = listOf(ToolParameter("mime_type", "e.g. application/pdf or */*", false)),
                execute = { params ->
                    onRequestFilePicker(params["mime_type"].orEmpty().ifBlank { "application/pdf" })
                }
            )
        )
        register(
            JarvisTool(
                name = "save_note",
                description = "Save a private local note inside Jarvis Ultimate.",
                category = ToolCategory.MEMORY,
                parameters = listOf(
                    ToolParameter("title", "Short title", false),
                    ToolParameter("body", "Note content", true)
                ),
                execute = { params ->
                    val body = params["body"].orEmpty().trim()
                    if (body.isEmpty()) {
                        ToolExecutionResult("save_note", ExecutionStatus.FAILED, "Note text cannot be empty.")
                    } else {
                        val title = params["title"].orEmpty().trim().ifBlank { "Quick Note" }
                        noteDao.insert(NoteEntity(title = title, body = body))
                        ToolExecutionResult("save_note", ExecutionStatus.SUCCESS, "Saved note \"$title\".")
                    }
                }
            )
        )
        register(
            JarvisTool(
                name = "save_memory",
                description = "Save a user-approved preference or alias to local long-term memory.",
                category = ToolCategory.MEMORY,
                isSensitive = true,
                parameters = listOf(
                    ToolParameter("category", "Preference, Contact Alias, Routine, or Personal", false),
                    ToolParameter("content", "Concise fact to remember", true)
                ),
                execute = { params ->
                    val content = params["content"].orEmpty().trim()
                    if (content.isEmpty()) {
                        ToolExecutionResult("save_memory", ExecutionStatus.FAILED, "Memory text cannot be empty.")
                    } else {
                        memoryManager.saveApprovedMemory(params["category"].orEmpty(), content)
                        ToolExecutionResult("save_memory", ExecutionStatus.SUCCESS, "Remembered: $content")
                    }
                }
            )
        )

        // G. Accessibility & Screen Understanding
        register(
            JarvisTool(
                name = "inspect_screen",
                description = "Analyze visible on-screen content via user-enabled AccessibilityService or attached image using Gemini.",
                category = ToolCategory.SCREEN,
                parameters = listOf(ToolParameter("question", "What the user wants to know about the screen", false)),
                execute = { params -> onRequestScreenInspect(params["question"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "screen_scroll",
                description = "Scroll the active app screen up or down using AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                parameters = listOf(ToolParameter("direction", "up or down", true)),
                execute = { params -> accessibilityController.scroll(params["direction"].orEmpty().ifBlank { "down" }) }
            )
        )
        register(
            JarvisTool(
                name = "screen_tap",
                description = "Tap a visible non-sensitive button or item by its text label via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                isSensitive = true,
                parameters = listOf(ToolParameter("label", "Visible button or control text", true)),
                execute = { params -> accessibilityController.tapControl(params["label"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "screen_type",
                description = "Enter text into a visible non-password input field via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                isSensitive = true,
                parameters = listOf(
                    ToolParameter("field_label", "Optional input field hint/label", false),
                    ToolParameter("text", "Text to enter", true)
                ),
                execute = { params ->
                    accessibilityController.enterText(
                        fieldLabel = params["field_label"].orEmpty(),
                        text = params["text"].orEmpty()
                    )
                }
            )
        )
        register(
            JarvisTool(
                name = "system_nav",
                description = "Perform global Android action via AccessibilityService: back, home, recents, notifications, quick_settings, lock_screen, screenshot, power_dialog, split_screen.",
                category = ToolCategory.ACCESSIBILITY,
                parameters = listOf(ToolParameter("action", "back, home, recents, notifications, quick_settings, lock_screen, screenshot, power_dialog, split_screen", true)),
                execute = { params -> accessibilityController.systemNav(params["action"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "toggle_flashlight",
                description = "Turn phone flashlight/torch ON or OFF directly.",
                category = ToolCategory.SETTINGS,
                parameters = listOf(ToolParameter("enabled", "true or false", true)),
                execute = { params ->
                    val on = params["enabled"].orEmpty().lowercase() in listOf("true", "on", "1", "yes")
                    deviceController.setTorch(on)
                }
            )
        )
        register(
            JarvisTool(
                name = "set_volume",
                description = "Control phone media volume: up, down, max, mute, unmute, or set percentage.",
                category = ToolCategory.SETTINGS,
                parameters = listOf(
                    ToolParameter("action", "up, down, max, mute, unmute, set", true),
                    ToolParameter("level", "0-100 percent when action=set", false)
                ),
                execute = { params ->
                    deviceController.controlVolume(params["action"].orEmpty(), params["level"]?.toIntOrNull())
                }
            )
        )
        register(
            JarvisTool(
                name = "set_brightness",
                description = "Control screen brightness: up, down, max, min, or set percentage.",
                category = ToolCategory.SETTINGS,
                parameters = listOf(
                    ToolParameter("action", "up, down, max, min, set", true),
                    ToolParameter("level", "5-100 percent when action=set", false)
                ),
                execute = { params ->
                    deviceController.controlBrightness(params["action"].orEmpty(), params["level"]?.toIntOrNull())
                }
            )
        )
        register(
            JarvisTool(
                name = "set_ringer_mode",
                description = "Switch phone ringer mode: normal, vibrate, or silent.",
                category = ToolCategory.SETTINGS,
                parameters = listOf(ToolParameter("mode", "normal, vibrate, silent", true)),
                execute = { params -> deviceController.setRingerMode(params["mode"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "screen_swipe",
                description = "Perform a real touch swipe gesture (up, down, left, right) via AccessibilityService — great for Reels, Shorts, TikTok, or any app.",
                category = ToolCategory.ACCESSIBILITY,
                parameters = listOf(ToolParameter("direction", "up, down, left, right", true)),
                execute = { params -> accessibilityController.swipe(params["direction"].orEmpty().ifBlank { "up" }) }
            )
        )
        register(
            JarvisTool(
                name = "screen_long_press",
                description = "Long-press a visible non-sensitive control by text label via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                isSensitive = true,
                parameters = listOf(ToolParameter("label", "Visible text or button label", true)),
                execute = { params -> accessibilityController.longPress(params["label"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "screen_tap_xy",
                description = "Tap screen coordinates given as percentage (0-100) via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                isSensitive = true,
                parameters = listOf(
                    ToolParameter("x_percent", "0-100", true),
                    ToolParameter("y_percent", "0-100", true)
                ),
                execute = { params ->
                    val x = params["x_percent"]?.toFloatOrNull() ?: 50f
                    val y = params["y_percent"]?.toFloatOrNull() ?: 50f
                    accessibilityController.tapPercent(x, y)
                }
            )
        )
        register(
            JarvisTool(
                name = "press_enter_or_send",
                description = "Press keyboard Enter/Search or tap the visible Send button on screen.",
                category = ToolCategory.ACCESSIBILITY,
                execute = { accessibilityController.pressEnterOrSend() }
            )
        )
        register(
            JarvisTool(
                name = "take_screenshot",
                description = "Take an Android screenshot immediately via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                execute = { accessibilityController.systemNav("screenshot") }
            )
        )
        register(
            JarvisTool(
                name = "lock_screen",
                description = "Lock the phone screen immediately via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                execute = { accessibilityController.systemNav("lock_screen") }
            )
        )
        register(
            JarvisTool(
                name = "install_apk",
                description = "Open the APK file picker from phone storage or Downloads and launch Android's official Package Installer so the user can install any APK app.",
                category = ToolCategory.APPS,
                execute = { onRequestApkPicker() }
            )
        )
        register(
            JarvisTool(
                name = "open_downloads",
                description = "Open the phone's Downloads folder and browser download history so the user can view or install downloaded APKs and files.",
                category = ToolCategory.APPS,
                execute = { deviceController.openDownloads() }
            )
        )
        register(
            JarvisTool(
                name = "smart_routine",
                description = "Apply a multi-step phone routine immediately: night (vibrate, low brightness, torch off, vol 15%), meeting (vibrate, mute, brightness 35%), or outdoor (normal, vol 85%, max brightness).",
                category = ToolCategory.SETTINGS,
                parameters = listOf(ToolParameter("preset", "night, meeting, or outdoor", true)),
                execute = { params -> deviceController.runSmartRoutine(params["preset"].orEmpty()) }
            )
        )
        register(
            JarvisTool(
                name = "screen_toggle_switch",
                description = "Toggle any visible Android Settings or app switch ON/OFF by its English or Bengali label via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                parameters = listOf(
                    ToolParameter("label", "Visible setting/switch label", true),
                    ToolParameter("enabled", "true for ON, false for OFF, empty to toggle", false)
                ),
                execute = { params ->
                    val raw = params["enabled"].orEmpty().lowercase().trim()
                    val desired = when (raw) {
                        "true", "on", "1", "yes" -> true
                        "false", "off", "0", "no" -> false
                        else -> null
                    }
                    accessibilityController.toggleSwitch(params["label"].orEmpty(), desired)
                }
            )
        )
        register(
            JarvisTool(
                name = "quick_settings_toggle",
                description = "Pull down Quick Settings and tap a tile (Wi-Fi, Bluetooth, Mobile data, Hotspot, Airplane mode, Dark mode, Location, Auto-rotate, Flashlight) via AccessibilityService.",
                category = ToolCategory.ACCESSIBILITY,
                parameters = listOf(
                    ToolParameter("tile", "Quick Settings tile name", true),
                    ToolParameter("enabled", "true for ON, false for OFF, empty to toggle", false)
                ),
                execute = { params ->
                    val raw = params["enabled"].orEmpty().lowercase().trim()
                    val desired = when (raw) {
                        "true", "on", "1", "yes" -> true
                        "false", "off", "0", "no" -> false
                        else -> null
                    }
                    accessibilityController.quickSettingsToggle(params["tile"].orEmpty(), desired)
                }
            )
        )
        register(
            JarvisTool(
                name = "read_screen_text",
                description = "Read concise visible text and buttons currently on the user's screen via AccessibilityService.",
                category = ToolCategory.SCREEN,
                execute = { accessibilityController.readScreenText() }
            )
        )
        register(
            JarvisTool(
                name = "set_auto_rotate",
                description = "Enable or lock Android screen auto-rotation.",
                category = ToolCategory.SETTINGS,
                parameters = listOf(ToolParameter("enabled", "true or false", true)),
                execute = { params ->
                    val on = params["enabled"].orEmpty().lowercase() in listOf("true", "on", "1", "yes")
                    deviceController.setAutoRotate(on)
                }
            )
        )
        register(
            JarvisTool(
                name = "search_play_store",
                description = "Open Google Play Store search for an app name.",
                category = ToolCategory.APPS,
                parameters = listOf(ToolParameter("query", "App name to search", true)),
                execute = { params -> deviceController.openPlayStoreSearch(params["query"].orEmpty()) }
            )
        )
    }
}

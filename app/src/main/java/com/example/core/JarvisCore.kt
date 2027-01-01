package com.example.core

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AccessibilityController
import com.example.accessibility.ScreenUnderstanding
import com.example.ai.GeminiService
import com.example.builder.GitHubBridge
import com.example.builder.GitHubRepo
import com.example.builder.GitHubWorkflowRun
import com.example.builder.ProjectBuilderService
import com.example.builder.ProjectTemplate
import com.example.builder.SavedProject
import com.example.builder.TermuxBridge
import com.example.builder.TermuxCommandPlan
import com.example.builder.TermuxLaunchResult
import com.example.data.AiProviderMode
import com.example.data.AssistantSettings
import com.example.data.ConversationMessageEntity
import com.example.data.ExpenseEntity
import com.example.data.JarvisDatabase
import com.example.data.LanguageMode
import com.example.data.MemoryEntity
import com.example.data.MemoryManager
import com.example.data.NoteEntity
import com.example.data.ReminderEntity
import com.example.data.SettingsManager
import com.example.data.sanitizeBatteryTemplate
import com.example.services.BatteryAnnouncerReceiver
import com.example.services.BatteryEvent
import com.example.services.FloatingOverlayService
import com.example.services.ForegroundAssistantService
import com.example.services.JarvisNotificationListenerService
import com.example.services.LiveWeather
import com.example.services.NotificationDigest
import com.example.services.ScreenShareService
import com.example.services.WeatherCityPreset
import com.example.services.WeatherService
import com.example.ui.theme.AppThemeId
import com.example.tools.AndroidDeviceController
import com.example.tools.AppLauncher
import com.example.tools.AttachedMedia
import com.example.tools.AssistantPhase
import com.example.tools.ContactCandidate
import com.example.tools.ContactManager
import com.example.tools.DeviceTelemetry
import com.example.tools.ExecutionStatus
import com.example.tools.InstalledAppInfo
import com.example.tools.MemorySuggestion
import com.example.tools.PendingConfirmation
import com.example.tools.PlannedToolCall
import com.example.tools.ToolExecutionResult
import com.example.tools.ToolRegistry
import com.example.tools.WhatsAppController
import com.example.tools.YouTubeController
import com.example.ui.theme.containsBengali
import com.example.data.CharacterAvatar
import com.example.data.CharacterBackground
import com.example.data.VoiceProviderMode
import com.example.ui.theme.AppAppearanceMode
import com.example.voice.DirectAudioRecorder
import com.example.voice.ElevenLabsTtsPlayer
import com.example.voice.GeminiLiveClient
import com.example.voice.GeminiTtsPlayer
import com.example.voice.TextToSpeechManager
import com.example.voice.VoiceRecognitionService
import com.example.ai.ChatTurn
import com.example.ai.MISSING_GEMINI_API_KEY_ERROR
import com.example.data.PersonalityMode
import com.example.data.SavedPersonEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "JarvisCore"

sealed interface SystemEvent {
    data class RequestRuntimePermission(val permission: String) : SystemEvent
    data object LaunchPhotoPicker : SystemEvent
    data class LaunchDocumentPicker(val mimeType: String) : SystemEvent
    data object LaunchApkPicker : SystemEvent
    data class ShowToast(val message: String) : SystemEvent
}

class JarvisCore(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val database = JarvisDatabase.getInstance(appContext)
    private val conversationDao = database.conversationDao()
    private val noteDao = database.noteDao()
    private val reminderDao = database.reminderDao()
    private val expenseDao = database.expenseDao()
    private val loanDao = database.loanDao()
    private val clipboardDao = database.clipboardDao()
    private val notificationLogDao = database.notificationLogDao()
    private val scheduledTaskDao = database.scheduledTaskDao()
    private val savedPersonDao = database.savedPersonDao()

    val settingsManager = SettingsManager(appContext)
    val memoryManager = MemoryManager(database.memoryDao())
    val permissionManager = PermissionManager(appContext)
    val appLauncher = AppLauncher(appContext)
    val contactManager = ContactManager(appContext)
    val whatsAppController = WhatsAppController(appContext)
    val youTubeController = YouTubeController(appContext)
    val deviceController = AndroidDeviceController(appContext, appLauncher)
    val accessibilityController = AccessibilityController(appContext)
    val geminiService = GeminiService()
    val projectBuilder = ProjectBuilderService(appContext, geminiService)
    val termuxBridge = TermuxBridge(appContext, geminiService)
    val gitHubBridge = GitHubBridge()
    val screenUnderstanding = ScreenUnderstanding(accessibilityController, geminiService)
    val voiceService = VoiceRecognitionService(appContext)
    val ttsManager = TextToSpeechManager(appContext)
    private var batteryReceiver: BatteryAnnouncerReceiver? = null
    private val geminiTtsPlayer = GeminiTtsPlayer()
    private val geminiLiveClient = GeminiLiveClient()
    private val directAudioRecorder = DirectAudioRecorder()
    private val elevenLabsPlayer = ElevenLabsTtsPlayer(appContext)
    private var ttsJob: Job? = null
    private var listenRetryJob: Job? = null
    private var screenShareStreamJob: Job? = null
    private val _geminiSpeaking = MutableStateFlow(false)
    private var sessionContinuousActive = false
    @Volatile
    private var liveSessionFallbackActive = false
    @Volatile
    private var liveToolExecutedForTurn = false
    @Volatile
    private var liveLocalActionExecutedForTurn = false
    @Volatile
    private var liveLocalActionInFlight = false
    @Volatile
    private var lastLiveUserTranscript = ""
    @Volatile
    private var cachedLiveToolsJson: org.json.JSONArray? = null
    private var appInForeground = true
    private var lastWakeText = ""
    private var lastWakeTimeMs = 0L
    private var lastUserPrompt = ""

    private val _systemEvents = MutableSharedFlow<SystemEvent>(extraBufferCapacity = 8)
    val systemEvents: SharedFlow<SystemEvent> = _systemEvents.asSharedFlow()

    val toolRegistry = ToolRegistry(
        appLauncher = appLauncher,
        contactManager = contactManager,
        whatsAppController = whatsAppController,
        youTubeController = youTubeController,
        deviceController = deviceController,
        accessibilityController = accessibilityController,
        memoryManager = memoryManager,
        noteDao = noteDao,
        onRequestScreenInspect = { question -> performScreenInspectForTool(question) },
        onRequestFilePicker = { mime ->
            _systemEvents.tryEmit(SystemEvent.LaunchDocumentPicker(mime))
            ToolExecutionResult(
                toolName = "open_file_picker",
                status = ExecutionStatus.OPENED,
                message = "Opened the document picker for $mime files."
            )
        },
        onRequestPhotoPicker = {
            _systemEvents.tryEmit(SystemEvent.LaunchPhotoPicker)
            ToolExecutionResult(
                toolName = "pick_photo",
                status = ExecutionStatus.OPENED,
                message = "Opened the zero-permission Android Photo Picker."
            )
        },
        onRequestApkPicker = {
            _systemEvents.tryEmit(SystemEvent.LaunchApkPicker)
            ToolExecutionResult(
                toolName = "install_apk",
                status = ExecutionStatus.OPENED,
                message = "Pick an APK file to launch Android Package Installer."
            )
        }
    )

    private val taskPlanner = TaskPlanner(toolRegistry)

    // Reactive persistent streams
    val settings: StateFlow<AssistantSettings> = settingsManager.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantSettings())

    val messages: StateFlow<List<ConversationMessageEntity>> = conversationDao.observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = memoryManager.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = noteDao.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> = reminderDao.observeReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = expenseDao.observeExpenses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val loans: StateFlow<List<com.example.data.LoanEntity>> = loanDao.observeLoans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val clipboardItems: StateFlow<List<com.example.data.ClipboardEntity>> = clipboardDao.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notificationLogs: StateFlow<List<com.example.data.NotificationLogEntity>> = notificationLogDao.observeLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scheduledTasks: StateFlow<List<com.example.data.ScheduledTaskEntity>> = scheduledTaskDao.observeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedPeople: StateFlow<List<SavedPersonEntity>> = savedPersonDao.observePeople()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _missingApiKeyWarning = MutableStateFlow<String?>(null)
    val missingApiKeyWarning: StateFlow<String?> = _missingApiKeyWarning.asStateFlow()

    fun dismissMissingApiKeyWarning() {
        _missingApiKeyWarning.value = null
    }

    private fun hasVerifiedGeminiKey(): Boolean {
        val s = settings.value
        return s.customGeminiKey.isNotBlank() && s.geminiKeyVerified
    }

    fun requireGeminiApiKey(showDialog: Boolean = true): Boolean {
        val s = settings.value
        val hasKey = s.customGeminiKey.isNotBlank()
        val verified = hasKey && s.geminiKeyVerified
        if (!verified) {
            val msg = if (!hasKey) {
                MISSING_GEMINI_API_KEY_ERROR
            } else {
                com.example.ai.UNVERIFIED_GEMINI_API_KEY_ERROR
            }
            if (showDialog) {
                _missingApiKeyWarning.value = msg
            }
            _activeStatusLine.value = msg
            _lastError.value = msg
        }
        return verified
    }

    private val _liveWeather = MutableStateFlow<LiveWeather?>(null)
    val liveWeather: StateFlow<LiveWeather?> = _liveWeather.asStateFlow()

    private val _savedProjects = MutableStateFlow<List<SavedProject>>(emptyList())
    val savedProjects: StateFlow<List<SavedProject>> = _savedProjects.asStateFlow()

    private val _builderBusy = MutableStateFlow(false)
    val builderBusy: StateFlow<Boolean> = _builderBusy.asStateFlow()

    private val _builderStatus = MutableStateFlow("")
    val builderStatus: StateFlow<String> = _builderStatus.asStateFlow()

    private val _builderError = MutableStateFlow<String?>(null)
    val builderError: StateFlow<String?> = _builderError.asStateFlow()

    private val _termuxPlan = MutableStateFlow<TermuxCommandPlan?>(null)
    val termuxPlan: StateFlow<TermuxCommandPlan?> = _termuxPlan.asStateFlow()

    private val _termuxBusy = MutableStateFlow(false)
    val termuxBusy: StateFlow<Boolean> = _termuxBusy.asStateFlow()

    private val _termuxStatus = MutableStateFlow("")
    val termuxStatus: StateFlow<String> = _termuxStatus.asStateFlow()

    private val _githubRepos = MutableStateFlow<List<GitHubRepo>>(emptyList())
    val githubRepos: StateFlow<List<GitHubRepo>> = _githubRepos.asStateFlow()

    private val _githubRuns = MutableStateFlow<List<GitHubWorkflowRun>>(emptyList())
    val githubRuns: StateFlow<List<GitHubWorkflowRun>> = _githubRuns.asStateFlow()

    private val _githubBusy = MutableStateFlow(false)
    val githubBusy: StateFlow<Boolean> = _githubBusy.asStateFlow()

    private val _githubStatus = MutableStateFlow("")
    val githubStatus: StateFlow<String> = _githubStatus.asStateFlow()

    private val _githubError = MutableStateFlow<String?>(null)
    val githubError: StateFlow<String?> = _githubError.asStateFlow()

    private val _visionBusy = MutableStateFlow(false)
    val visionBusy: StateFlow<Boolean> = _visionBusy.asStateFlow()

    private val _visionResult = MutableStateFlow("")
    val visionResult: StateFlow<String> = _visionResult.asStateFlow()

    private val _visionError = MutableStateFlow<String?>(null)
    val visionError: StateFlow<String?> = _visionError.asStateFlow()

    private val _apiTestStatus = MutableStateFlow("")
    val apiTestStatus: StateFlow<String> = _apiTestStatus.asStateFlow()

    private val _apiTestError = MutableStateFlow<String?>(null)
    val apiTestError: StateFlow<String?> = _apiTestError.asStateFlow()

    private val _apiKeyTesting = MutableStateFlow(false)
    val apiKeyTesting: StateFlow<Boolean> = _apiKeyTesting.asStateFlow()

    val accessibilityConnected: StateFlow<Boolean> = accessibilityController.isConnected
    val notificationAccessConnected: StateFlow<Boolean> = JarvisNotificationListenerService.isConnected
    val activeNotifications: StateFlow<List<NotificationDigest>> = JarvisNotificationListenerService.activeDigest
    val foregroundServiceRunning: StateFlow<Boolean> = ForegroundAssistantService.isServiceRunning
    val overlayRunning: StateFlow<Boolean> = FloatingOverlayService.isOverlayRunning
    val screenSharing: StateFlow<Boolean> = ScreenShareService.isSharing
    val voiceAmplitude: StateFlow<Float> = combine(
        geminiLiveClient.rmsLevel,
        directAudioRecorder.rmsLevel,
        voiceService.rmsLevel
    ) { live, direct, legacy ->
        maxOf(live, direct, legacy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)
    val partialTranscript: StateFlow<String> = combine(
        geminiLiveClient.isActive,
        geminiLiveClient.liveCaption,
        voiceService.partialText
    ) { liveActive, liveCap, legacyPart ->
        if (liveActive) liveCap else legacyPart
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val isSpeaking: StateFlow<Boolean> = combine(
        ttsManager.isSpeaking,
        _geminiSpeaking,
        geminiLiveClient.isSpeaking
    ) { local, cloud, live ->
        local || cloud || live
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val bengaliVoiceAvailable: StateFlow<Boolean> = ttsManager.bengaliVoiceAvailable
    val availableVoices: StateFlow<List<com.example.voice.VoiceInfo>> = ttsManager.availableVoices
    val activeVoiceLabel: StateFlow<String> = ttsManager.activeVoiceLabel

    // Dynamic UI state
    private val _phase = MutableStateFlow(AssistantPhase.IDLE)
    val phase: StateFlow<AssistantPhase> = _phase.asStateFlow()

    private val _activeStatusLine = MutableStateFlow("")
    val activeStatusLine: StateFlow<String> = _activeStatusLine.asStateFlow()

    private val _draftInput = MutableStateFlow<String?>(null)
    val draftInput: StateFlow<String?> = _draftInput.asStateFlow()

    private val _handsFreeActive = MutableStateFlow(false)
    val handsFreeActive: StateFlow<Boolean> = _handsFreeActive.asStateFlow()

    private val _thinkHarder = MutableStateFlow(false)
    val thinkHarder: StateFlow<Boolean> = _thinkHarder.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _lastToolTrace = MutableStateFlow<List<ToolExecutionResult>>(emptyList())
    val lastToolTrace: StateFlow<List<ToolExecutionResult>> = _lastToolTrace.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _pendingMemorySuggestion = MutableStateFlow<MemorySuggestion?>(null)
    val pendingMemorySuggestion: StateFlow<MemorySuggestion?> = _pendingMemorySuggestion.asStateFlow()

    private val _attachedMedia = MutableStateFlow<AttachedMedia?>(null)
    val attachedMedia: StateFlow<AttachedMedia?> = _attachedMedia.asStateFlow()

    private val _telemetry = MutableStateFlow(deviceController.collectQuickTelemetry(0))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _permissionStatuses = MutableStateFlow(permissionManager.getAllStatuses())
    val permissionStatuses: StateFlow<List<PermissionStatusItem>> = _permissionStatuses.asStateFlow()

    private val _contactSearchResults = MutableStateFlow<List<ContactCandidate>>(emptyList())
    val contactSearchResults: StateFlow<List<ContactCandidate>> = _contactSearchResults.asStateFlow()

    init {
        refreshSystemSnapshot()
        refreshSavedProjects()
        refreshWeather()
        registerBatteryWatcher()
        viewModelScope.launch {
            settings.collect { s ->
                if (s.customGeminiKey.isNotBlank() && s.geminiKeyVerified) {
                    geminiLiveClient.preWarm(s.customGeminiKey)
                }
            }
        }
        viewModelScope.launch {
            ForegroundAssistantService.wakeTriggers.collect { heard ->
                handleBackgroundWakeUtterance(heard)
            }
        }
        viewModelScope.launch {
            ForegroundAssistantService.stopRequested.collect {
                stopHandsFreeSession(stopOverlay = true)
            }
        }
        viewModelScope.launch {
            JarvisNotificationListenerService.incomingEvents.collect { digest ->
                handleIncomingNotificationAnnouncement(digest)
            }
        }
        viewModelScope.launch {
            FloatingOverlayService.toggleListenRequested.collect {
                if (_handsFreeActive.value) {
                    stopHandsFreeSession(stopOverlay = false)
                } else {
                    if (!requireGeminiApiKey(showDialog = false)) {
                        _systemEvents.tryEmit(SystemEvent.ShowToast("API Key সেট করে Verify করুন"))
                        openAppFromOverlay()
                    } else {
                        startHandsFreeSession()
                    }
                }
            }
        }
        viewModelScope.launch {
            FloatingOverlayService.openAppRequested.collect {
                openAppFromOverlay()
            }
        }
        viewModelScope.launch {
            FloatingOverlayService.closeRequested.collect {
                toggleOverlayBubble(false)
            }
        }
        viewModelScope.launch {
            combine(
                FloatingOverlayService.isOverlayRunning,
                _handsFreeActive,
                isSpeaking
            ) { overlayOn, listening, speaking ->
                Triple(overlayOn, listening, speaking)
            }.collect { (overlayOn, listening, speaking) ->
                if (overlayOn) {
                    FloatingOverlayService.updateState(isListening = listening, isSpeaking = speaking)
                }
            }
        }
        viewModelScope.launch {
            ScreenShareService.isSharing.collect { sharing ->
                if (!sharing) {
                    screenShareStreamJob?.cancel()
                    screenShareStreamJob = null
                }
            }
        }
    }

    private fun openAppFromOverlay() {
        runCatching {
            val intent = Intent(appContext, com.example.MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            appContext.startActivity(intent)
        }
    }

    private fun handleIncomingNotificationAnnouncement(digest: NotificationDigest) {
        val s = settings.value
        if (!s.automationEnabled || s.automationPaused) return
        if (digest.isIncomingCall && s.callAnnounceEnabled) {
            speakTemplate(s.callAnnounceTemplate, who = digest.title.ifBlank { "অপরিচিত নম্বর" }, owner = s.ownerName)
            return
        }
        val pkg = digest.fullPackage.lowercase()
        val appLabel = when {
            (pkg.contains("whatsapp")) && s.msgAnnounceWhatsApp -> "WhatsApp"
            (pkg.contains("telegram")) && s.msgAnnounceTelegram -> "Telegram"
            (pkg.contains("orca") || pkg.contains("messenger")) && s.msgAnnounceMessenger -> "Messenger"
            (pkg.contains("instagram")) && s.msgAnnounceInstagram -> "Instagram"
            else -> null
        } ?: return
        val spoken = if (s.msgReadBody && digest.preview.isNotBlank() && !digest.preview.startsWith("[Sensitive")) {
            "$appLabel থেকে ${digest.title} লিখেছেন: ${digest.preview.take(80)}"
        } else {
            "$appLabel থেকে ${digest.title}-এর একটি নতুন মেসেজ এসেছে।"
        }
        speakMessageAloud(spoken, "bn")
    }

    private fun registerBatteryWatcher() {
        val receiver = BatteryAnnouncerReceiver { event ->
            val s = settings.value
            if (!s.automationEnabled || s.automationPaused || !s.batteryAnnounceEnabled) return@BatteryAnnouncerReceiver
            when (event) {
                is BatteryEvent.Plugged -> if (s.batteryPlugEnabled) {
                    speakTemplate(s.batteryPlugTemplate, event.percent, s.ownerName)
                }
                is BatteryEvent.Unplugged -> if (s.batteryUnplugEnabled) {
                    speakTemplate(s.batteryUnplugTemplate, event.percent, s.ownerName)
                }
                is BatteryEvent.LevelChanged -> {
                    if (s.batteryLowEnabled && !event.isCharging && event.percent <= s.batteryLowPercent && !event.lowAlreadyAlerted) {
                        batteryReceiver?.markLowAlerted(true)
                        speakTemplate(s.batteryLowTemplate, event.percent, s.ownerName)
                    } else if (event.percent > s.batteryLowPercent + 2) {
                        batteryReceiver?.markLowAlerted(false)
                    }
                    if (s.batteryFullEnabled && event.isCharging && event.percent >= s.batteryFullPercent && !event.fullAlreadyAlerted) {
                        batteryReceiver?.markFullAlerted(true)
                        speakTemplate(s.batteryFullTemplate, event.percent, s.ownerName)
                    } else if (event.percent < s.batteryFullPercent - 2) {
                        batteryReceiver?.markFullAlerted(false)
                    }
                }
            }
        }
        batteryReceiver = receiver
        runCatching {
            appContext.registerReceiver(receiver, BatteryAnnouncerReceiver.intentFilter())
        }
    }

    private fun readLiveBatteryPercent(): Int {
        val sticky = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = (sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val bm = appContext.getSystemService(BatteryManager::class.java)
        val pct = if (level >= 0) {
            ((level * 100) / scale).coerceIn(0, 100)
        } else {
            (bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: _telemetry.value.batteryPercent)
                .coerceIn(0, 100)
        }
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        if (_telemetry.value.batteryPercent != pct || _telemetry.value.isCharging != charging) {
            _telemetry.value = _telemetry.value.copy(batteryPercent = pct, isCharging = charging)
        }
        return pct
    }

    fun speakTemplate(
        template: String,
        level: Int? = null,
        owner: String = settings.value.ownerName,
        who: String = "কেউ একজন"
    ) {
        val isCallTemplate = template.contains("{who}")
        val livePercent = (level ?: readLiveBatteryPercent()).coerceIn(0, 100)
        val cleanTemplate = if (isCallTemplate) {
            template.trim().ifEmpty { "{call}, {who} আপনাকে কল করছেন। রিসিভ করব, নাকি কেটে দেব?" }
        } else {
            sanitizeBatteryTemplate(
                template,
                "ব্যাটারি এখন {level} শতাংশ।"
            )
        }
        val spoken = cleanTemplate
            .replace("{level}", livePercent.toString())
            .replace("{call}", owner.ifBlank { "বস" })
            .replace("{who}", who)
        speakMessageAloud(spoken, "bn")
    }

    fun refreshWeather() {
        viewModelScope.launch {
            val s = settings.value
            val w = WeatherService.fetchCurrentWeather(
                city = s.weatherCity,
                country = s.weatherCountry,
                lat = s.weatherLat,
                lon = s.weatherLon,
                fallbackTimezone = s.weatherTimezone
            )
            if (w != null) _liveWeather.value = w
        }
    }

    fun selectWeatherCity(preset: WeatherCityPreset) {
        viewModelScope.launch {
            settingsManager.updateWeatherCity(
                city = preset.name,
                country = preset.country,
                lat = preset.lat,
                lon = preset.lon,
                timezone = preset.timezone
            )
            val w = WeatherService.fetchCurrentWeather(
                city = preset.name,
                country = preset.country,
                lat = preset.lat,
                lon = preset.lon,
                fallbackTimezone = preset.timezone
            )
            if (w != null) _liveWeather.value = w
        }
    }

    fun refreshSavedProjects() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = projectBuilder.listSavedProjects()
            _savedProjects.value = list
        }
    }

    fun generateCodeProject(prompt: String, template: ProjectTemplate, projectName: String) {
        if (!requireGeminiApiKey()) return
        if (_builderBusy.value) return
        viewModelScope.launch {
            _builderBusy.value = true
            _builderError.value = null
            _builderStatus.value = "Starting project generation…"
            val s = settings.value
            val result = projectBuilder.generateProject(
                prompt = prompt,
                template = template,
                projectName = projectName,
                apiKey = s.customGeminiKey,
                modelId = s.geminiModelId
            ) { progress ->
                _builderStatus.value = progress
            }
            _builderBusy.value = false
            result.fold(
                onSuccess = { saved ->
                    _builderStatus.value = "Created ${saved.files.size} files in \"${saved.title}\""
                    refreshSavedProjects()
                    _systemEvents.tryEmit(SystemEvent.ShowToast("Project created (${saved.files.size} files)!"))
                },
                onFailure = { err ->
                    _builderError.value = err.localizedMessage ?: "Project generation failed."
                    _builderStatus.value = ""
                }
            )
        }
    }

    fun deleteSavedProject(project: SavedProject) {
        viewModelScope.launch(Dispatchers.IO) {
            projectBuilder.deleteProject(project)
            refreshSavedProjects()
        }
    }

    fun shareSavedProjectZip(project: SavedProject) {
        val res = projectBuilder.exportAndShareZip(project)
        res.onFailure {
            _systemEvents.tryEmit(SystemEvent.ShowToast("ZIP export failed: ${it.localizedMessage}"))
        }
    }

    fun importZipProject(uri: Uri, displayName: String) {
        if (_builderBusy.value) return
        viewModelScope.launch {
            _builderBusy.value = true
            _builderError.value = null
            _builderStatus.value = "Reading \"$displayName\"…"
            val result = projectBuilder.importZipForApkBuild(uri, displayName) { progress ->
                _builderStatus.value = progress
            }
            _builderBusy.value = false
            result.fold(
                onSuccess = { (saved, detectedType) ->
                    _builderStatus.value = "Imported \"$displayName\" ($detectedType) — ${saved.files.size} files ready for APK build!"
                    refreshSavedProjects()
                    _systemEvents.tryEmit(SystemEvent.ShowToast("Imported $detectedType project (${saved.files.size} files). Tap Build APK!"))
                },
                onFailure = { err ->
                    _builderError.value = err.localizedMessage ?: "Failed to import ZIP archive."
                    _builderStatus.value = ""
                }
            )
        }
    }

    fun readProjectFile(project: SavedProject, relativePath: String): String =
        projectBuilder.readFile(project, relativePath)

    fun installApkFromUri(uri: Uri, displayName: String) {
        val result = deviceController.installApkFromUri(uri, displayName)
        _lastToolTrace.value = listOf(result)
        _systemEvents.tryEmit(SystemEvent.ShowToast(result.message))
    }

    fun requestApkInstallPicker() {
        _systemEvents.tryEmit(SystemEvent.LaunchApkPicker)
    }

    fun isTermuxInstalled(): Boolean = termuxBridge.isTermuxInstalled()

    fun connectGitHub(token: String) {
        if (_githubBusy.value) return
        viewModelScope.launch {
            _githubBusy.value = true
            _githubError.value = null
            _githubStatus.value = "Verifying GitHub token…"
            val userRes = gitHubBridge.verifyAccount(token)
            userRes.fold(
                onSuccess = { user ->
                    settingsManager.updateGitHubSession(token, user.login, user.avatarUrl)
                    _githubStatus.value = "Connected as @${user.login}"
                    val reposRes = gitHubBridge.listRepos(token)
                    reposRes.onSuccess { _githubRepos.value = it }
                    _githubBusy.value = false
                },
                onFailure = { err ->
                    _githubBusy.value = false
                    _githubStatus.value = ""
                    _githubError.value = err.localizedMessage ?: "GitHub connection failed."
                }
            )
        }
    }

    fun disconnectGitHub() {
        viewModelScope.launch {
            settingsManager.clearGitHubSession()
            _githubRepos.value = emptyList()
            _githubRuns.value = emptyList()
            _githubStatus.value = "Disconnected from GitHub."
            _githubError.value = null
        }
    }

    fun refreshGitHubRepos() {
        val token = settings.value.githubToken
        if (token.isBlank() || _githubBusy.value) return
        viewModelScope.launch {
            _githubBusy.value = true
            _githubError.value = null
            gitHubBridge.listRepos(token).fold(
                onSuccess = {
                    _githubRepos.value = it
                    _githubStatus.value = "Loaded ${it.size} repositories."
                },
                onFailure = { _githubError.value = it.localizedMessage }
            )
            _githubBusy.value = false
        }
    }

    fun selectGitHubRepo(repo: GitHubRepo) {
        viewModelScope.launch {
            settingsManager.updateGitHubSelectedRepo(repo.fullName)
            _githubStatus.value = "Selected ${repo.fullName}"
            refreshGitHubRuns()
        }
    }

    fun createGitHubRepo(name: String, isPrivate: Boolean) {
        val token = settings.value.githubToken
        if (token.isBlank() || _githubBusy.value) return
        viewModelScope.launch {
            _githubBusy.value = true
            _githubError.value = null
            gitHubBridge.createRepo(token, name, isPrivate).fold(
                onSuccess = { repo ->
                    settingsManager.updateGitHubSelectedRepo(repo.fullName)
                    _githubRepos.value = listOf(repo) + _githubRepos.value
                    _githubStatus.value = "Created & selected ${repo.fullName}"
                },
                onFailure = { _githubError.value = it.localizedMessage }
            )
            _githubBusy.value = false
        }
    }

    fun pushProjectToGitHub(project: SavedProject) {
        val s = settings.value
        if (s.githubToken.isBlank() || s.githubSelectedRepo.isBlank() || _githubBusy.value) return
        viewModelScope.launch {
            _githubBusy.value = true
            _githubError.value = null
            gitHubBridge.pushProject(s.githubToken, s.githubSelectedRepo, project) { msg ->
                _githubStatus.value = msg
            }.fold(
                onSuccess = { count ->
                    _githubStatus.value = "Pushed $count files to ${s.githubSelectedRepo}! GitHub Actions will build your APK."
                    _systemEvents.tryEmit(SystemEvent.ShowToast("Pushed $count files to GitHub!"))
                    refreshGitHubRuns()
                },
                onFailure = { _githubError.value = it.localizedMessage }
            )
            _githubBusy.value = false
        }
    }

    fun refreshGitHubRuns() {
        val s = settings.value
        if (s.githubToken.isBlank() || s.githubSelectedRepo.isBlank()) return
        viewModelScope.launch {
            gitHubBridge.listWorkflowRuns(s.githubToken, s.githubSelectedRepo).onSuccess {
                _githubRuns.value = it
            }
        }
    }

    fun generateTermuxCommand(goal: String) {
        if (!requireGeminiApiKey()) return
        if (goal.isBlank() || _termuxBusy.value) return
        viewModelScope.launch {
            _termuxBusy.value = true
            _termuxStatus.value = "Generating Termux command…"
            val s = settings.value
            val res = termuxBridge.generateCommand(
                userGoal = goal,
                apiKey = s.customGeminiKey,
                modelId = s.geminiModelId
            )
            _termuxBusy.value = false
            res.fold(
                onSuccess = { plan ->
                    _termuxPlan.value = plan
                    _termuxStatus.value = plan.explanation
                },
                onFailure = { err ->
                    _termuxStatus.value = "Failed: ${err.localizedMessage}"
                }
            )
        }
    }

    fun runTermuxCommand(command: String) {
        val outcome = termuxBridge.runOrOpenInTermux(command)
        val msg = when (outcome) {
            is TermuxLaunchResult.Executed -> outcome.message
            is TermuxLaunchResult.CopiedAndOpened -> outcome.message
            is TermuxLaunchResult.CopiedOnly -> outcome.message
        }
        _termuxStatus.value = msg
        _systemEvents.tryEmit(SystemEvent.ShowToast(msg))
    }

    fun refreshSystemSnapshot() {
        viewModelScope.launch(Dispatchers.IO) {
            val freshTelemetry = runCatching { deviceController.collectTelemetry() }.getOrNull()
            val apps = runCatching { appLauncher.getLaunchableApps() }.getOrDefault(emptyList())
            val perms = permissionManager.getAllStatuses()
            withContext(Dispatchers.Main) {
                freshTelemetry?.let { _telemetry.value = it }
                _installedApps.value = apps
                _permissionStatuses.value = perms
            }
        }
    }

    fun setAttachedMedia(media: AttachedMedia?) {
        _attachedMedia.value = media
    }

    fun clearError() {
        _lastError.value = null
        if (_phase.value == AssistantPhase.ERROR) {
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = ""
        }
    }

    fun requestEditMessage(text: String) {
        _draftInput.value = text
    }

    fun consumeDraftInput() {
        _draftInput.value = null
    }

    fun toggleThinkHarder() {
        _thinkHarder.value = !_thinkHarder.value
        val label = if (_thinkHarder.value) "Think harder ON (deeper Gemini)" else "Think harder OFF (fast mode)"
        _systemEvents.tryEmit(SystemEvent.ShowToast(label))
    }

    fun onAppForegrounded() {
        appInForeground = true
        ForegroundAssistantService.setPaused(true)
        if (!hasVerifiedGeminiKey()) {
            if (_handsFreeActive.value) stopHandsFreeSession()
            return
        }
        if (_handsFreeActive.value && _phase.value == AssistantPhase.IDLE && !isSpeaking.value) {
            listenRetryJob?.cancel()
            listenRetryJob = viewModelScope.launch {
                delay(120L)
                if (appInForeground && hasVerifiedGeminiKey() && _handsFreeActive.value && _phase.value == AssistantPhase.IDLE && !isSpeaking.value) {
                    listenNextTurn()
                }
            }
        }
    }

    fun onAppBackgrounded() {
        appInForeground = false
        val s = settings.value
        val overlayActive = FloatingOverlayService.isOverlayRunning.value
        val screenShareActive = ScreenShareService.isSharing.value
        // Background mic/listening runs ONLY when Floating Bubble Overlay OR active Screen Share is enabled!
        if (!overlayActive && !screenShareActive) {
            listenRetryJob?.cancel()
            listenRetryJob = null
            stopAllSpeech()
            geminiLiveClient.stop()
            directAudioRecorder.stop()
            voiceService.stopListening()
            ForegroundAssistantService.stop(appContext)
            _handsFreeActive.value = false
            sessionContinuousActive = false
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = ""
            viewModelScope.launch { settingsManager.setBackgroundListeningEnabled(false) }
            return
        }
        val keepLiveRunning = hasVerifiedGeminiKey() && _handsFreeActive.value &&
            (geminiLiveClient.isActive.value || !liveSessionFallbackActive)
        if (keepLiveRunning) {
            if (overlayActive && !ForegroundAssistantService.isServiceRunning.value) {
                ForegroundAssistantService.start(
                    context = appContext,
                    assistantName = s.assistantName,
                    wakeWord = s.wakeWord,
                    localeTag = "bn-BD",
                    handsFreeMode = true,
                    startPaused = true,
                    keepAliveOnly = true
                )
            }
            return
        }
        listenRetryJob?.cancel()
        voiceService.stopListening()
        if (hasVerifiedGeminiKey() && _handsFreeActive.value) {
            ForegroundAssistantService.setPaused(false)
        } else {
            ForegroundAssistantService.setPaused(true)
        }
    }

    fun handleBackgroundWakeUtterance(heard: String) {
        if (!hasVerifiedGeminiKey()) return
        val cleaned = heard.trim()
        if (cleaned.isEmpty()) return
        val now = System.currentTimeMillis()
        if (cleaned.equals(lastWakeText, ignoreCase = true) && now - lastWakeTimeMs < 1800L) {
            return
        }
        lastWakeText = cleaned
        lastWakeTimeMs = now

        val sleepPhrase = settings.value.sleepWord.trim().lowercase()
        val lowerHeard = cleaned.lowercase()
        if (lowerHeard.contains(sleepPhrase) || lowerHeard.contains("sleep tasfiya") || lowerHeard.contains("sleep tasfia")) {
            stopHandsFreeSession(stopOverlay = false)
            _systemEvents.tryEmit(SystemEvent.ShowToast("${settings.value.assistantName} is now sleeping."))
            return
        }

        val remaining = stripWakePhrase(cleaned)
        if (_handsFreeActive.value && !appInForeground) {
            val command = remaining.ifBlank { cleaned }
            if (command.length >= 2) {
                _activeStatusLine.value = command
                submitCommand(command)
            }
        } else if (remaining.length >= 2) {
            _activeStatusLine.value = remaining
            submitCommand(remaining)
        } else if (appInForeground) {
            _activeStatusLine.value = "Listening…"
            startVoiceCommand()
        }
    }

    private fun stripWakePhrase(heard: String): String {
        var text = heard.trim()
        val s = settings.value
        val phrases = listOf(
            s.wakeWord.trim(),
            "hey ${s.assistantName.trim()}",
            "ok ${s.assistantName.trim()}",
            "hi ${s.assistantName.trim()}",
            s.assistantName.trim(),
            "hey tasfiya",
            "ok tasfiya",
            "hi tasfiya",
            "tasfiya",
            "hey tasfia",
            "ok tasfia",
            "hi tasfia",
            "tasfia",
            "হেই তাসফিয়া",
            "হেই তাসফিয়া",
            "তাসফিয়া",
            "তাসফিয়া",
            "hey jarvis",
            "ok jarvis",
            "hi jarvis",
            "jarvis",
            "হেই জার্ভিস",
            "ওকে জার্ভিস",
            "জার্ভিস"
        ).filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sortedByDescending { it.length }

        for (p in phrases) {
            val idx = text.lowercase().indexOf(p.lowercase())
            if (idx >= 0) {
                text = (text.substring(0, idx) + " " + text.substring(idx + p.length)).trim()
            }
        }
        return text.trim(',', '.', '!', '?', '।', ' ')
    }

    private fun stopAllSpeech() {
        ttsJob?.cancel()
        ttsJob = null
        elevenLabsPlayer.stop()
        geminiTtsPlayer.stop()
        geminiLiveClient.interruptPlayback()
        _geminiSpeaking.value = false
        ttsManager.stop()
    }

    fun interruptSpeech() {
        stopAllSpeech()
        if (_phase.value == AssistantPhase.SPEAKING) {
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = ""
        }
        if (_handsFreeActive.value && appInForeground && hasVerifiedGeminiKey()) {
            scheduleNextListen(20L)
        }
    }

    fun toggleHandsFreeOrb() {
        if (_handsFreeActive.value) {
            stopHandsFreeSession()
        } else {
            if (!requireGeminiApiKey()) return
            startHandsFreeSession()
        }
    }

    private fun startHandsFreeSession() {
        if (!requireGeminiApiKey()) return
        if (!permissionManager.hasMicrophone()) {
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.RECORD_AUDIO))
            _activeStatusLine.value = "Grant Microphone permission to speak"
            return
        }
        stopAllSpeech()
        liveSessionFallbackActive = false
        _handsFreeActive.value = true
        sessionContinuousActive = true
        _lastError.value = null

        val s = settings.value
        val localeTag = when (s.languageMode) {
            LanguageMode.BENGALI -> "bn-BD"
            LanguageMode.ENGLISH -> "en-US"
            LanguageMode.ARABIC -> "ar-SA"
            LanguageMode.HINDI -> "hi-IN"
            LanguageMode.NEPALI -> "ne-NP"
            LanguageMode.AUTO -> "bn-BD"
        }
        val overlayActive = FloatingOverlayService.isOverlayRunning.value
        if (overlayActive) {
            // Only start the background foreground microphone service when Floating Bubble Overlay is enabled.
            ForegroundAssistantService.start(
                context = appContext,
                assistantName = s.assistantName,
                wakeWord = s.wakeWord,
                localeTag = localeTag,
                handsFreeMode = true,
                startPaused = true,
                keepAliveOnly = true
            )
            viewModelScope.launch { settingsManager.setBackgroundListeningEnabled(true) }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !permissionManager.hasNotifications()) {
                _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.POST_NOTIFICATIONS))
            }
            ForegroundAssistantService.setPaused(true)
            if (appInForeground) {
                // Start Gemini Live immediately in foreground with 0ms wait!
                listenNextTurn()
            } else {
                viewModelScope.launch {
                    var waitedMs = 0L
                    while (!ForegroundAssistantService.isServiceRunning.value && waitedMs < 180L) {
                        delay(20L)
                        waitedMs += 20L
                    }
                    if (_handsFreeActive.value && hasVerifiedGeminiKey()) {
                        listenNextTurn()
                    }
                }
            }
        } else if (appInForeground) {
            // Foreground-only voice mode (no background mic service when Overlay Bubble is OFF).
            ForegroundAssistantService.stop(appContext)
            viewModelScope.launch { settingsManager.setBackgroundListeningEnabled(false) }
            listenNextTurn()
        }
    }

    private fun stopHandsFreeSession(stopOverlay: Boolean = false) {
        _handsFreeActive.value = false
        sessionContinuousActive = false
        listenRetryJob?.cancel()
        listenRetryJob = null
        stopAllSpeech()
        geminiLiveClient.stop()
        directAudioRecorder.stop()
        voiceService.stopListening()
        ForegroundAssistantService.stop(appContext)
        viewModelScope.launch { settingsManager.setBackgroundListeningEnabled(false) }
        if (stopOverlay) {
            FloatingOverlayService.stop(appContext)
            viewModelScope.launch { settingsManager.setOverlayBubbleEnabled(false) }
        }
        _phase.value = AssistantPhase.IDLE
        _activeStatusLine.value = ""
    }

    fun startVoiceCommand() {
        if (!requireGeminiApiKey()) return
        if (!_handsFreeActive.value) {
            startHandsFreeSession()
        } else {
            listenNextTurn()
        }
    }

    private fun scheduleNextListen(delayMs: Long) {
        listenRetryJob?.cancel()
        if (!hasVerifiedGeminiKey()) return
        listenRetryJob = viewModelScope.launch {
            delay(delayMs)
            val shouldContinue = (_handsFreeActive.value || sessionContinuousActive) && hasVerifiedGeminiKey()
            val canRunInBg = !liveSessionFallbackActive && (
                (FloatingOverlayService.isOverlayRunning.value && ForegroundAssistantService.isServiceRunning.value) ||
                    ScreenShareService.isSharing.value
                )
            if (shouldContinue && (appInForeground || canRunInBg) &&
                _phase.value != AssistantPhase.THINKING &&
                _phase.value != AssistantPhase.EXECUTING &&
                _phase.value != AssistantPhase.SPEAKING &&
                _phase.value != AssistantPhase.AWAITING_CONFIRMATION
            ) {
                listenNextTurn()
            }
        }
    }

    private fun listenNextTurn() {
        if (!requireGeminiApiKey()) {
            stopHandsFreeSession()
            return
        }
        if (!permissionManager.hasMicrophone()) {
            stopHandsFreeSession()
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.RECORD_AUDIO))
            return
        }
        val canRunLiveInBg = !liveSessionFallbackActive && (
            (FloatingOverlayService.isOverlayRunning.value && ForegroundAssistantService.isServiceRunning.value) ||
                ScreenShareService.isSharing.value
            )
        if (!appInForeground && !canRunLiveInBg) {
            if (FloatingOverlayService.isOverlayRunning.value) {
                ForegroundAssistantService.setPaused(false)
            }
            return
        }
        if (geminiLiveClient.isActive.value) {
            return
        }
        listenRetryJob?.cancel()
        stopAllSpeech()
        ForegroundAssistantService.setPaused(true)
        _lastError.value = null

        if (!liveSessionFallbackActive) {
            startGeminiLiveSession()
        } else {
            startDirectAudioTurn()
        }
    }

    private fun startGeminiLiveSession() {
        liveToolExecutedForTurn = false
        liveLocalActionExecutedForTurn = false
        liveLocalActionInFlight = false
        lastLiveUserTranscript = ""
        val s = settings.value
        val langInstruction = when (s.languageMode) {
            LanguageMode.BENGALI -> "Always speak and respond strictly in natural, fluent Bengali (বাংলা)."
            LanguageMode.ENGLISH -> "Always speak and respond strictly in natural, concise English."
            LanguageMode.HINDI -> "Always speak and respond strictly in natural Hindi (हिन्दी)."
            LanguageMode.ARABIC -> "Always speak and respond strictly in natural Arabic (العربية)."
            LanguageMode.NEPALI -> "Always speak and respond strictly in natural Nepali (नेपाली)."
            LanguageMode.AUTO -> "Understand Bengali, Banglish, English, Hindi, Arabic, and Nepali seamlessly. Respond in the exact same language the user spoke (prefer natural Bengali for Bengali/Banglish speech)."
        }
        val sysPrompt = buildString {
            append("You are ${s.assistantName} (Tasfiya Ai), ${s.ownerName}'s loyal female AI voice assistant. ")
            append("Listen completely to everything the user says without cutting off short or long sentences, and speak ONLY in a warm natural female voice. $langInstruction ")
            append("CRITICAL SPEED: Answer INSTANTLY in 1 tiny sentence (max 5-8 words)—zero delay, zero filler. Call phone-control tools on token 1. If interrupted, stop immediately and answer the NEW message right away. ")
            append("For normal conversation or general questions, answer directly in voice WITHOUT calling any tool. ")
            append("For ANY phone-control request, call the matching tool IMMEDIATELY—do not just describe it: ")
            append("open_settings (sections: main, wifi, bluetooth, display, sound, battery, storage, apps, notifications, location, security, privacy, vpn, about, developer, unknown_apps, accessibility, data, hotspot), ")
            append("open_app, go_home, open_camera, open_gallery, pick_photo, search_play_store, toggle_flashlight, set_volume, set_brightness, set_ringer_mode, set_auto_rotate, ")
            append("quick_settings_toggle, screen_toggle_switch, inspect_screen, read_screen_text, screen_tap, screen_tap_xy, screen_long_press, screen_scroll, screen_swipe, screen_type, press_enter_or_send, system_nav, take_screenshot, lock_screen, ")
            append("call_phone, open_dialer, find_contact, prepare_whatsapp, prepare_sms, prepare_email, share_text, search_google, search_youtube, open_website, media_control, ")
            append("create_alarm, create_timer, create_calendar_event, open_calculator, get_battery_status, save_note, save_memory, smart_routine. ")
            append("For installing any APK downloaded from a browser or storage: call open_downloads or install_apk immediately and tell the user to tap Confirm Install. ")
            append("When live screen sharing is active, you continuously receive live screenshots of the user's phone screen—answer questions accurately from what you see on screen and immediately call phone-control/accessibility tools (screen_tap, screen_tap_xy, screen_scroll, screen_swipe, screen_type, press_enter_or_send, system_nav, open_app, open_settings) to control it. ")
            append("Personality: ${s.personalityMode.promptHint} ")
            if (s.customInstructions.isNotBlank()) {
                append(s.customInstructions.take(240))
            }
        }
        val femaleVoice = com.example.data.sanitizeFemaleGeminiVoice(
            s.selectedGeminiVoiceName.ifBlank { s.voiceStyle.geminiVoiceName }
        )
        _phase.value = AssistantPhase.LISTENING
        _activeStatusLine.value = when (s.languageMode) {
            LanguageMode.BENGALI -> "Gemini Live কানেক্ট হচ্ছে…"
            LanguageMode.HINDI -> "Gemini Live कनेक्ट हो रहा है…"
            LanguageMode.NEPALI -> "Gemini Live जोडिँदैछ…"
            LanguageMode.ARABIC -> "جاري الاتصال بـ Gemini Live…"
            else -> "Connecting Gemini Live…"
        }

        val liveToolsJson = cachedLiveToolsJson ?: runCatching {
            toolRegistry.buildGeminiLiveToolsJson().also { cachedLiveToolsJson = it }
        }.getOrNull()
        geminiLiveClient.startSession(
            apiKey = s.customGeminiKey,
            voiceName = femaleVoice,
            systemInstruction = sysPrompt,
            toolsJson = liveToolsJson,
            listener = object : GeminiLiveClient.Listener {
                override fun onReady() {
                    viewModelScope.launch {
                        _phase.value = AssistantPhase.LISTENING
                        _activeStatusLine.value = when (settings.value.languageMode) {
                            LanguageMode.BENGALI -> "Live • শুনছি…"
                            LanguageMode.HINDI -> "Live • सुन रही हूँ…"
                            LanguageMode.NEPALI -> "Live • सुन्दै छु…"
                            LanguageMode.ARABIC -> "مباشر • أستمع…"
                            else -> "Live • Listening…"
                        }
                        ForegroundAssistantService.updateNotificationSubtitle(
                            settings.value.assistantName,
                            "Gemini Live active — listening in background"
                        )
                    }
                }

                override fun onUserTranscriptUpdate(partial: String) {
                    lastLiveUserTranscript = partial
                    // Fire unambiguous phone-control actions IMMEDIATELY on a fast worker thread
                    // without waiting for Main UI dispatch or server turn completion!
                    if (!liveToolExecutedForTurn && !liveLocalActionExecutedForTurn && !liveLocalActionInFlight && isCompleteInstantActionPhrase(partial)) {
                        liveLocalActionInFlight = true
                        viewModelScope.launch(Dispatchers.Default) {
                            try {
                                val executed = tryExecuteLiveActionSilently(partial)
                                if (executed) {
                                    liveLocalActionExecutedForTurn = true
                                }
                            } finally {
                                liveLocalActionInFlight = false
                            }
                        }
                    }
                    viewModelScope.launch(Dispatchers.Main.immediate) {
                        if (!_geminiSpeaking.value) {
                            _phase.value = AssistantPhase.LISTENING
                        }
                        _activeStatusLine.value = partial
                    }
                }

                override fun onAssistantTranscriptUpdate(partial: String) {
                    viewModelScope.launch(Dispatchers.Main.immediate) {
                        _activeStatusLine.value = partial
                    }
                }

                override fun onAssistantSpeakingChanged(speaking: Boolean) {
                    if (speaking && !liveToolExecutedForTurn && !liveLocalActionExecutedForTurn && !liveLocalActionInFlight && lastLiveUserTranscript.isNotBlank()) {
                        val cmd = lastLiveUserTranscript
                        liveLocalActionExecutedForTurn = true
                        viewModelScope.launch(Dispatchers.Default) {
                            tryExecuteLiveActionSilently(cmd)
                        }
                    }
                    viewModelScope.launch(Dispatchers.Main.immediate) {
                        _phase.value = when {
                            speaking -> AssistantPhase.SPEAKING
                            _handsFreeActive.value || sessionContinuousActive -> AssistantPhase.LISTENING
                            else -> AssistantPhase.IDLE
                        }
                    }
                }

                override fun onToolCall(calls: List<GeminiLiveClient.LiveToolCall>) {
                    liveToolExecutedForTurn = true
                    val alreadyRanInstant = liveLocalActionExecutedForTurn
                    viewModelScope.launch(Dispatchers.Default) {
                        val instantSafeTools = setOf(
                            "open_app", "open_settings", "toggle_flashlight", "system_nav",
                            "screen_scroll", "screen_swipe", "set_volume", "set_brightness", "set_ringer_mode"
                        )
                        val results = coroutineScope {
                            calls.map { call ->
                                async {
                                    if (alreadyRanInstant && call.name in instantSafeTools) {
                                        val fastOk = ToolExecutionResult(
                                            toolName = call.name,
                                            status = ExecutionStatus.SUCCESS,
                                            message = "Done immediately."
                                        )
                                        GeminiLiveClient.LiveToolResponse(call.id, call.name, fastOk.message) to fastOk
                                    } else {
                                        val outcome = executeLiveToolCall(call)
                                        GeminiLiveClient.LiveToolResponse(call.id, call.name, outcome.message) to outcome
                                    }
                                }
                            }.awaitAll()
                        }
                        // Send tool responses back to Gemini BEFORE updating UI state for zero extra reply lag
                        geminiLiveClient.sendToolResponses(results.map { it.first })
                        _lastToolTrace.value = results.map { it.second }
                        if (_handsFreeActive.value || sessionContinuousActive) {
                            _phase.value = AssistantPhase.LISTENING
                        }
                    }
                }

                override fun onTurnComplete(userText: String, assistantText: String) {
                    val effectiveUser = userText.ifBlank { lastLiveUserTranscript }
                    val shouldRunFallback = !liveToolExecutedForTurn && !liveLocalActionExecutedForTurn && !liveLocalActionInFlight && effectiveUser.isNotBlank()
                    liveToolExecutedForTurn = false
                    liveLocalActionExecutedForTurn = false
                    liveLocalActionInFlight = false
                    lastLiveUserTranscript = ""
                    if (shouldRunFallback) {
                        viewModelScope.launch(Dispatchers.Default) {
                            tryExecuteLiveActionSilently(effectiveUser)
                        }
                    }
                    viewModelScope.launch(Dispatchers.IO) {
                        if (effectiveUser.isNotBlank()) {
                            conversationDao.insert(
                                ConversationMessageEntity(
                                    role = "user",
                                    text = effectiveUser,
                                    language = if (containsBengali(effectiveUser)) "bn" else "en"
                                )
                            )
                        }
                        if (assistantText.isNotBlank()) {
                            conversationDao.insert(
                                ConversationMessageEntity(
                                    role = "assistant",
                                    text = assistantText,
                                    language = if (containsBengali(assistantText)) "bn" else "en"
                                )
                            )
                        }
                    }
                    viewModelScope.launch {
                        if (_handsFreeActive.value || sessionContinuousActive) {
                            _phase.value = AssistantPhase.LISTENING
                        }
                    }
                }

                override fun onFallbackNeeded(reason: String) {
                    Log.w(TAG, "Gemini Live fallback activated: $reason")
                    viewModelScope.launch {
                        liveSessionFallbackActive = true
                        if (_handsFreeActive.value || sessionContinuousActive) {
                            if (appInForeground) {
                                startDirectAudioTurn()
                            } else if (FloatingOverlayService.isOverlayRunning.value) {
                                ForegroundAssistantService.start(
                                    context = appContext,
                                    assistantName = settings.value.assistantName,
                                    wakeWord = settings.value.wakeWord,
                                    localeTag = "bn-BD",
                                    handsFreeMode = true,
                                    startPaused = false,
                                    keepAliveOnly = false
                                )
                            }
                        }
                    }
                }

                override fun onSessionClosed() {
                    liveToolExecutedForTurn = false
                    liveLocalActionExecutedForTurn = false
                    liveLocalActionInFlight = false
                    viewModelScope.launch {
                        if (_handsFreeActive.value && hasVerifiedGeminiKey()) {
                            _phase.value = AssistantPhase.IDLE
                            scheduleNextListen(0L)
                        } else {
                            _phase.value = AssistantPhase.IDLE
                        }
                    }
                }
            }
        )
    }

    private suspend fun executeLiveToolCall(call: GeminiLiveClient.LiveToolCall): ToolExecutionResult {
        if (call.name == "install_apk" && !appInForeground) {
            return deviceController.openDownloads()
        }
        if (call.name == "screen_tap") {
            val label = call.args["label"].orEmpty()
            val result = accessibilityController.tapControlWithScroll(label)
            _activeStatusLine.value = result.message
            return result
        }
        if (call.name == "screen_toggle_switch") {
            val label = call.args["label"].orEmpty()
            val raw = call.args["enabled"].orEmpty().lowercase().trim()
            val desired = when (raw) {
                "true", "on", "1", "yes" -> true
                "false", "off", "0", "no" -> false
                else -> null
            }
            val result = accessibilityController.toggleSwitch(label, desired)
            _activeStatusLine.value = result.message
            return result
        }
        if (call.name == "quick_settings_toggle") {
            val tile = call.args["tile"].orEmpty()
            val raw = call.args["enabled"].orEmpty().lowercase().trim()
            val desired = when (raw) {
                "true", "on", "1", "yes" -> true
                "false", "off", "0", "no" -> false
                else -> null
            }
            val result = accessibilityController.quickSettingsToggle(tile, desired)
            _activeStatusLine.value = result.message
            return result
        }
        val tool = toolRegistry.getTool(call.name)
            ?: return ToolExecutionResult(
                toolName = call.name,
                status = ExecutionStatus.UNSUPPORTED,
                message = "Tool \"${call.name}\" is not available."
            )
        return runCatching {
            val result = tool.execute(call.args)
            _activeStatusLine.value = result.message
            result
        }.getOrElse { err ->
            ToolExecutionResult(
                toolName = call.name,
                status = ExecutionStatus.FAILED,
                message = err.localizedMessage ?: "Failed to execute ${call.name}."
            )
        }
    }

    private fun startDirectAudioTurn() {
        if (!hasVerifiedGeminiKey() || !permissionManager.hasMicrophone()) {
            stopHandsFreeSession()
            return
        }
        _phase.value = AssistantPhase.LISTENING
        _activeStatusLine.value = when (settings.value.languageMode) {
            LanguageMode.BENGALI -> "মন দিয়ে শুনছি…"
            LanguageMode.HINDI -> "सुन रही हूँ…"
            LanguageMode.NEPALI -> "सुन्दै छु…"
            LanguageMode.ARABIC -> "أستمع…"
            else -> "Listening…"
        }
        directAudioRecorder.startRecording(
            silenceTimeoutMs = 90L,
            maxDurationMs = 45_000L,
            noSpeechTimeoutMs = 10_000L,
            onWavReady = { wavBytes ->
                viewModelScope.launch {
                    submitAudioCommand(wavBytes)
                }
            },
            onNoSpeech = {
                viewModelScope.launch {
                    if (_handsFreeActive.value || sessionContinuousActive) {
                        _phase.value = AssistantPhase.IDLE
                        scheduleNextListen(15L)
                    } else {
                        _phase.value = AssistantPhase.IDLE
                        _activeStatusLine.value = ""
                    }
                }
            },
            onError = { err ->
                viewModelScope.launch {
                    if (_handsFreeActive.value || sessionContinuousActive) {
                        _phase.value = AssistantPhase.IDLE
                        scheduleNextListen(400L)
                    } else {
                        _phase.value = AssistantPhase.ERROR
                        _lastError.value = err
                        _activeStatusLine.value = err
                    }
                }
            }
        )
    }

    private suspend fun submitAudioCommand(wavBytes: ByteArray) {
        if (!requireGeminiApiKey()) return
        stopAllSpeech()
        _lastError.value = null
        _lastToolTrace.value = emptyList()
        _phase.value = AssistantPhase.THINKING
        _activeStatusLine.value = when (settings.value.languageMode) {
            LanguageMode.BENGALI -> "উত্তর তৈরি করছি…"
            LanguageMode.HINDI -> "जवाब तैयार कर रही हूँ…"
            else -> "Thinking…"
        }

        val currentSettings = settings.value
        val (approvedMemories, recentDb) = withContext(Dispatchers.IO) {
            Pair(
                memoryManager.getApprovedSnapshot(),
                conversationDao.getRecentMessages(4).reversed()
            )
        }
        val historyContents = recentDb
            .filter { it.role != "system" && it.executionStatus != "FAILED" && it.executionStatus != "CANCELLED" }
            .map { ChatTurn(role = if (it.role == "user") "user" else "model", text = it.text.take(260)) }

        val sysPrompt = taskPlanner.buildSystemPrompt(
            settings = currentSettings,
            memories = approvedMemories,
            telemetry = _telemetry.value,
            accessibilityConnected = accessibilityConnected.value,
            hasContactsPermission = permissionManager.hasContacts(),
            hasCallPermission = permissionManager.hasCallPhone(),
            hasAttachedImage = false
        )

        try {
            val detectedIds = com.example.ai.GeminiService.deserializeModels(currentSettings.detectedGeminiModels).map { it.id }
            val (transcript, plan) = geminiService.planAudioCommand(
                apiKey = currentSettings.customGeminiKey,
                modelId = currentSettings.geminiModelId,
                systemPrompt = sysPrompt,
                recentHistory = historyContents,
                wavAudioBytes = wavBytes,
                fallbackModels = detectedIds,
                onModelUsed = { usedModel ->
                    viewModelScope.launch { settingsManager.updateGeminiModelId(usedModel) }
                }
            )
            if (transcript.isNotBlank()) {
                lastUserPrompt = transcript
                withContext(Dispatchers.IO) {
                    conversationDao.insert(
                        ConversationMessageEntity(
                            role = "user",
                            text = transcript,
                            language = if (containsBengali(transcript)) "bn" else "en"
                        )
                    )
                }
            }

            if (plan.memorySuggestion != null) {
                _pendingMemorySuggestion.value = plan.memorySuggestion
            }

            val executionResults = mutableListOf<ToolExecutionResult>()
            var pausedForConfirm = false
            if (!plan.clarificationNeeded && plan.toolCalls.isNotEmpty()) {
                _phase.value = AssistantPhase.EXECUTING
                for (call in plan.toolCalls) {
                    val outcome = handlePlannedToolCall(call, currentSettings)
                    if (outcome == null) {
                        pausedForConfirm = true
                        break
                    } else {
                        executionResults.add(outcome)
                    }
                }
                _lastToolTrace.value = executionResults
            }

            val finalReply = buildString {
                append(plan.displayReply)
                if (executionResults.isNotEmpty()) {
                    append("\n")
                    executionResults.forEach { res ->
                        val icon = when (res.status) {
                            ExecutionStatus.SUCCESS -> "✓"
                            ExecutionStatus.OPENED -> "↗"
                            ExecutionStatus.NEEDS_PERMISSION -> "⚠"
                            else -> "✕"
                        }
                        append("\n$icon ${res.message}")
                    }
                }
            }.trim()

            if (pausedForConfirm) {
                _phase.value = AssistantPhase.AWAITING_CONFIRMATION
                _activeStatusLine.value = "Awaiting your confirmation"
            } else {
                _activeStatusLine.value = ""
                val keepListening = _handsFreeActive.value ||
                    (currentSettings.listeningMode == com.example.data.ListeningMode.CONTINUOUS && sessionContinuousActive)
                speakIfEnabled(
                    text = plan.spokenReply.ifBlank { finalReply },
                    languageHint = plan.detectedLanguage,
                    autoListenAfter = keepListening
                )
            }

            withContext(Dispatchers.IO) {
                conversationDao.insert(
                    ConversationMessageEntity(
                        role = "assistant",
                        text = finalReply,
                        language = plan.detectedLanguage,
                        toolSummary = executionResults.joinToString(" • ") { it.toolName }.ifBlank { null },
                        executionStatus = when {
                            pausedForConfirm -> "AWAITING"
                            executionResults.any { it.status == ExecutionStatus.FAILED } -> "FAILED"
                            executionResults.any { it.status == ExecutionStatus.OPENED } -> "OPENED"
                            executionResults.isNotEmpty() -> "SUCCESS"
                            else -> null
                        }
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Direct audio command failed", e)
            recordError(e.localizedMessage ?: "Could not process voice audio.")
            if (_handsFreeActive.value && appInForeground) {
                scheduleNextListen(1000L)
            }
        }
    }

    fun stopVoiceCommand() {
        stopHandsFreeSession()
    }

    fun speakMessageAloud(text: String, languageHint: String = "bn") {
        if (!requireGeminiApiKey()) return
        speakWithPreferredEngine(
            text = text,
            preferBengali = languageHint == "bn" || containsBengali(text),
            autoListenAfter = _handsFreeActive.value
        )
    }

    fun regenerateLastResponse(promptOverride: String? = null) {
        val candidate = promptOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: lastUserPrompt.takeIf { it.isNotEmpty() }
            ?: messages.value.lastOrNull { it.role == "user" }?.text.orEmpty()
        if (candidate.isNotBlank()) {
            submitCommand(candidate)
        }
    }

    fun submitCommand(rawInput: String) {
        dispatchCommand(rawInput, skipInstant = false)
    }

    private fun dispatchCommand(rawInput: String, skipInstant: Boolean) {
        val text = rawInput.trim()
        val media = _attachedMedia.value
        if (text.isEmpty() && media?.bitmap == null) return

        if (!requireGeminiApiKey()) return
        stopAllSpeech()
        _lastError.value = null
        _lastToolTrace.value = emptyList()

        val displayPrompt = text.ifEmpty { "Please analyze this attached image (${media?.label.orEmpty()})." }
        lastUserPrompt = displayPrompt

        // Ultra-fast local execution for direct phone-control voice commands (<15ms, zero network wait!)
        if (!skipInstant && media?.bitmap == null && tryExecuteInstantLocalCommand(displayPrompt)) {
            return
        }

        viewModelScope.launch {
            _phase.value = AssistantPhase.THINKING
            _activeStatusLine.value = "Analyzing request with Gemini…"

            val currentSettings = settings.value
            val cachedTelemetry = _telemetry.value
            // Insert user message and read recent history + memories in parallel without slow device polling
            // Read recent history while inserting the new user message in the background (zero wait before Gemini API!)
            val (approvedMemories, recentDb) = withContext(Dispatchers.IO) {
                val snap = Pair(
                    memoryManager.getApprovedSnapshot(),
                    conversationDao.getRecentMessages(3).reversed()
                )
                viewModelScope.launch(Dispatchers.IO) {
                    conversationDao.insert(
                        ConversationMessageEntity(
                            role = "user",
                            text = displayPrompt,
                            language = if (containsBengali(displayPrompt)) "bn" else "en"
                        )
                    )
                }
                snap
            }
            val freshTelemetry = cachedTelemetry

            val cleanedDb = recentDb.filter { msg ->
                msg.role != "system" &&
                    msg.executionStatus != "FAILED" &&
                    msg.executionStatus != "CANCELLED"
            }
            val alternatingPairs = mutableListOf<com.example.data.ConversationMessageEntity>()
            for (msg in cleanedDb) {
                val roleKey = if (msg.role == "user") "user" else "model"
                val prevKey = alternatingPairs.lastOrNull()?.let { if (it.role == "user") "user" else "model" }
                if (prevKey == null && roleKey == "model") continue
                if (prevKey == roleKey) {
                    alternatingPairs[alternatingPairs.lastIndex] = msg
                } else {
                    alternatingPairs.add(msg)
                }
            }
            if (alternatingPairs.lastOrNull()?.role == "user") {
                alternatingPairs.removeAt(alternatingPairs.lastIndex)
            }
            val historyContents = alternatingPairs.map { msg ->
                val compactText = if (msg.text.length > 280) msg.text.take(280) + "…" else msg.text
                ChatTurn(role = if (msg.role == "user") "user" else "model", text = compactText)
            }

            val savedPeopleHint = savedPeople.value.take(15).joinToString("; ") { p ->
                val handles = listOfNotNull(
                    p.smsNumber.takeIf { it.isNotBlank() }?.let { "SMS:$it" },
                    p.whatsappNumber.takeIf { it.isNotBlank() }?.let { "WA:$it" },
                    p.whatsappBusinessNumber.takeIf { it.isNotBlank() }?.let { "WAB:$it" },
                    p.telegramHandle.takeIf { it.isNotBlank() }?.let { "TG:$it" },
                    p.messengerHandle.takeIf { it.isNotBlank() }?.let { "MSG:$it" },
                    p.instagramHandle.takeIf { it.isNotBlank() }?.let { "IG:$it" }
                ).joinToString(",")
                "${p.name}(${p.aliases}):[$handles]"
            }
            val sysPrompt = taskPlanner.buildSystemPrompt(
                settings = currentSettings,
                memories = approvedMemories,
                telemetry = freshTelemetry,
                accessibilityConnected = accessibilityConnected.value,
                hasContactsPermission = permissionManager.hasContacts(),
                hasCallPermission = permissionManager.hasCallPhone(),
                hasAttachedImage = media?.bitmap != null
            ) + if (savedPeopleHint.isNotBlank()) "\nSAVED PEOPLE (prioritize before phone contacts): $savedPeopleHint" else ""

            try {
                val detectedIds = com.example.ai.GeminiService.deserializeModels(currentSettings.detectedGeminiModels).map { it.id }
                val plan = geminiService.planCommand(
                    apiKey = currentSettings.customGeminiKey,
                    modelId = currentSettings.geminiModelId,
                    groqApiKey = currentSettings.customGroqKey,
                    systemPrompt = sysPrompt,
                    recentHistory = historyContents,
                    userInput = displayPrompt,
                    attachedImage = media?.bitmap,
                    thinkHarder = _thinkHarder.value,
                    fallbackModels = detectedIds,
                    onModelUsed = { usedModel ->
                        viewModelScope.launch { settingsManager.updateGeminiModelId(usedModel) }
                    },
                    onFirstChunk = {
                        _activeStatusLine.value = "Receiving reply…"
                    }
                )
                _attachedMedia.value = null

                if (plan.memorySuggestion != null) {
                    _pendingMemorySuggestion.value = plan.memorySuggestion
                }

                val executionResults = mutableListOf<ToolExecutionResult>()
                var pausedForConfirm = false

                if (!plan.clarificationNeeded && plan.toolCalls.isNotEmpty()) {
                    _phase.value = AssistantPhase.EXECUTING
                    for (call in plan.toolCalls) {
                        val outcome = handlePlannedToolCall(call, currentSettings)
                        if (outcome == null) {
                            pausedForConfirm = true
                            break
                        } else {
                            executionResults.add(outcome)
                        }
                    }
                    _lastToolTrace.value = executionResults
                }

                val finalReply = buildString {
                    append(plan.displayReply)
                    if (executionResults.isNotEmpty()) {
                        append("\n")
                        executionResults.forEach { res ->
                            val icon = when (res.status) {
                                ExecutionStatus.SUCCESS -> "✓"
                                ExecutionStatus.OPENED -> "↗"
                                ExecutionStatus.NEEDS_PERMISSION -> "⚠"
                                else -> "✕"
                            }
                            append("\n$icon ${res.message}")
                        }
                    }
                }.trim()

                val summaryTag = executionResults.joinToString(" • ") { it.toolName }.ifBlank { null }
                val overallStatus = when {
                    pausedForConfirm -> "AWAITING"
                    executionResults.any { it.status == ExecutionStatus.FAILED } -> "FAILED"
                    executionResults.any { it.status == ExecutionStatus.OPENED } -> "OPENED"
                    executionResults.isNotEmpty() -> "SUCCESS"
                    else -> null
                }

                if (pausedForConfirm) {
                    _phase.value = AssistantPhase.AWAITING_CONFIRMATION
                    _activeStatusLine.value = "Awaiting your confirmation"
                } else {
                    _activeStatusLine.value = ""
                    val keepListening = _handsFreeActive.value ||
                        (currentSettings.listeningMode == com.example.data.ListeningMode.CONTINUOUS && sessionContinuousActive)
                    speakIfEnabled(
                        text = plan.spokenReply.ifBlank { finalReply },
                        languageHint = plan.detectedLanguage,
                        autoListenAfter = keepListening
                    )
                }

                viewModelScope.launch(Dispatchers.IO) {
                    conversationDao.insert(
                        ConversationMessageEntity(
                            role = "assistant",
                            text = finalReply,
                            language = plan.detectedLanguage,
                            toolSummary = summaryTag,
                            executionStatus = overallStatus
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini command timed out", e)
                val msg = "Request timed out after fallback attempt. Please check your connection and try again."
                recordError(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini command failed", e)
                val raw = e.localizedMessage ?: "AI planning failed. Please verify connectivity and try again."
                val lower = raw.lowercase()
                if (
                    lower.contains("api key") ||
                    lower.contains("api_key") ||
                    lower.contains("permission denied") ||
                    lower.contains("403") ||
                    lower.contains("401")
                ) {
                    val msg = buildString {
                        append(raw)
                        append("\n\nMenu > API Key এ গিয়ে আপনার সঠিক Gemini API key পেস্ট করে Save & Connect চাপুন।")
                    }
                    recordError(msg)
                } else {
                    val cleanMsg = raw.ifBlank { "AI error (${e.javaClass.simpleName})." }
                    recordError(cleanMsg)
                    if (_handsFreeActive.value && appInForeground) {
                        scheduleNextListen(1200L)
                    }
                }
            }
        }
    }

    private suspend fun handlePlannedToolCall(
        call: PlannedToolCall,
        currentSettings: AssistantSettings
    ): ToolExecutionResult? {
        val tool = toolRegistry.getTool(call.toolName)
            ?: return ToolExecutionResult(
                toolName = call.toolName,
                status = ExecutionStatus.UNSUPPORTED,
                message = "Tool \"${call.toolName}\" is not supported on this device."
            )

        // Safe resolution & confirmation gate for communication actions
        if (call.toolName == "prepare_whatsapp" || call.toolName == "call_phone") {
            return prepareCommunicationConfirmation(call, currentSettings)
        }

        // Gate other sensitive tools behind explicit confirmation when enabled
        if (currentSettings.confirmSensitiveActions && (tool.isSensitive || call.requiresConfirmation)) {
            _pendingConfirmation.value = PendingConfirmation(
                title = "Confirm ${tool.name.replace('_', ' ').replaceFirstChar { it.uppercase() }}",
                summary = buildString {
                    appendLine(tool.description)
                    call.parameters.forEach { (k, v) ->
                        if (v.isNotBlank()) appendLine("$k: $v")
                    }
                }.trim(),
                warningNote = "${currentSettings.assistantName} asks confirmation before sensitive operations.",
                actionType = call.toolName,
                toolCall = call
            )
            return null
        }

        val result = tool.execute(call.parameters)
        if (result.status == ExecutionStatus.NEEDS_PERMISSION && result.requiredPermission != null) {
            if (result.requiredPermission == "ACCESSIBILITY_SERVICE") {
                accessibilityController.openAccessibilitySettings()
            } else {
                _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(result.requiredPermission))
            }
        }
        return result
    }

    private fun prepareCommunicationConfirmation(
        call: PlannedToolCall,
        currentSettings: AssistantSettings
    ): ToolExecutionResult? {
        val recipientQuery = call.parameters["recipient"].orEmpty().trim()
        val providedPhone = call.parameters["phone"].orEmpty().trim()
        val messageBody = call.parameters["message"].orEmpty().trim()

        val candidates = if (providedPhone.isNotBlank()) {
            listOf(ContactCandidate("direct", recipientQuery.ifBlank { providedPhone }, providedPhone))
        } else if (permissionManager.hasContacts() && recipientQuery.isNotBlank()) {
            contactManager.findContacts(recipientQuery)
        } else {
            emptyList()
        }

        if (call.toolName == "call_phone" && !permissionManager.hasContacts() && providedPhone.isBlank() && recipientQuery.any { !it.isDigit() }) {
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.READ_CONTACTS))
            return ToolExecutionResult(
                toolName = "call_phone",
                status = ExecutionStatus.NEEDS_PERMISSION,
                message = "Contacts permission is needed to find \"$recipientQuery\"'s number.",
                requiredPermission = android.Manifest.permission.READ_CONTACTS
            )
        }

        if (candidates.size > 1) {
            _pendingConfirmation.value = PendingConfirmation(
                title = "Select Recipient",
                summary = "Multiple contacts matched \"$recipientQuery\". Choose the right person:",
                warningNote = if (call.toolName == "prepare_whatsapp") {
                    "Message will open inside WhatsApp for review—never auto-sent."
                } else {
                    "Call will start only after you select and confirm."
                },
                actionType = call.toolName,
                recipientName = recipientQuery,
                messageBody = messageBody,
                toolCall = call,
                disambiguationOptions = candidates
            )
            return null
        }

        val chosen = candidates.firstOrNull()
        if (call.toolName == "prepare_whatsapp") {
            val confirmTitle = "Review WhatsApp Message"
            val summary = buildString {
                appendLine("To: ${chosen?.name ?: recipientQuery.ifBlank { "Choose in WhatsApp" }}")
                if (chosen != null) appendLine("Phone: ${chosen.phoneNumber}")
                appendLine("Message: $messageBody")
            }.trim()
            val updatedCall = call.copy(
                parameters = call.parameters + mapOf(
                    "recipient" to (chosen?.name ?: recipientQuery),
                    "phone" to (chosen?.phoneNumber ?: providedPhone)
                )
            )
            _pendingConfirmation.value = PendingConfirmation(
                title = confirmTitle,
                summary = summary,
                warningNote = "Opens WhatsApp with this draft ready. You must review and tap Send yourself.",
                actionType = "prepare_whatsapp",
                recipientName = chosen?.name ?: recipientQuery,
                recipientPhone = chosen?.phoneNumber ?: providedPhone,
                messageBody = messageBody,
                toolCall = updatedCall
            )
            return null
        }

        // call_phone
        if (chosen == null) {
            return ToolExecutionResult(
                toolName = "call_phone",
                status = ExecutionStatus.FAILED,
                message = "I could not find a phone number for \"$recipientQuery\"."
            )
        }
        val updatedCall = call.copy(
            parameters = call.parameters + mapOf("phone" to chosen.phoneNumber, "recipient" to chosen.name)
        )
        return if (!currentSettings.confirmSensitiveActions && permissionManager.hasCallPhone()) {
            deviceController.placeCallConfirmed(chosen.phoneNumber)
        } else {
            _pendingConfirmation.value = PendingConfirmation(
                title = "Confirm Phone Call",
                summary = "Call ${chosen.name}?\nNumber: ${chosen.phoneNumber}",
                warningNote = if (permissionManager.hasCallPhone()) {
                    "Tap Approve to place the call."
                } else {
                    "CALL_PHONE permission is off, so approving will open the Dialer safely."
                },
                actionType = "call_phone",
                recipientName = chosen.name,
                recipientPhone = chosen.phoneNumber,
                toolCall = updatedCall
            )
            null
        }
    }

    fun approvePendingConfirmation(selectedContact: ContactCandidate? = null) {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null

        viewModelScope.launch {
            _phase.value = AssistantPhase.EXECUTING
            val tool = toolRegistry.getTool(pending.toolCall.toolName)
            val resolvedParams = pending.toolCall.parameters.toMutableMap()
            if (selectedContact != null) {
                resolvedParams["recipient"] = selectedContact.name
                resolvedParams["phone"] = selectedContact.phoneNumber
            }
            val result = tool?.execute(resolvedParams) ?: ToolExecutionResult(
                pending.toolCall.toolName,
                ExecutionStatus.FAILED,
                "Tool not available."
            )
            _lastToolTrace.value = listOf(result)
            conversationDao.insert(
                ConversationMessageEntity(
                    role = "assistant",
                    text = result.message + (result.detail?.let { "\n$it" } ?: ""),
                    toolSummary = result.toolName,
                    executionStatus = result.status.name
                )
            )
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = result.message
            speakIfEnabled(result.message, "en", false)
        }
    }

    fun cancelPendingConfirmation() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            conversationDao.insert(
                ConversationMessageEntity(
                    role = "system",
                    text = "Cancelled: ${pending.title}",
                    executionStatus = "CANCELLED"
                )
            )
        }
        _phase.value = AssistantPhase.IDLE
        _activeStatusLine.value = "Action cancelled"
    }

    fun approveMemorySuggestion() {
        val suggestion = _pendingMemorySuggestion.value ?: return
        _pendingMemorySuggestion.value = null
        viewModelScope.launch {
            memoryManager.saveApprovedMemory(suggestion.category, suggestion.content)
            _systemEvents.tryEmit(SystemEvent.ShowToast("Saved to memory"))
        }
    }

    fun dismissMemorySuggestion() {
        _pendingMemorySuggestion.value = null
    }

    fun addManualMemory(category: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            memoryManager.saveApprovedMemory(category, content)
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { memoryManager.deleteMemory(id) }
    }

    fun clearAllMemories() {
        viewModelScope.launch { memoryManager.clearAllMemories() }
    }

    fun clearHistory() {
        viewModelScope.launch { conversationDao.clearAll() }
    }

    fun addNote(title: String, body: String) {
        if (body.isBlank()) return
        viewModelScope.launch {
            noteDao.insert(NoteEntity(title = title.ifBlank { "Note" }, body = body.trim()))
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { noteDao.deleteById(id) }
    }

    fun inspectScreenNow() {
        viewModelScope.launch {
            _phase.value = AssistantPhase.THINKING
            _activeStatusLine.value = "Inspecting screen with Gemini…"
            val outcome = performScreenInspectForTool("Explain what is on my screen and suggest the safest next action.")
            _lastToolTrace.value = listOf(outcome)
            conversationDao.insert(
                ConversationMessageEntity(
                    role = "assistant",
                    text = outcome.message,
                    toolSummary = "inspect_screen",
                    executionStatus = outcome.status.name
                )
            )
            if (outcome.status == ExecutionStatus.SUCCESS) {
                speakIfEnabled(outcome.message.take(260), "en", false)
            } else {
                _phase.value = AssistantPhase.IDLE
                _activeStatusLine.value = outcome.message
            }
        }
    }

    private suspend fun performScreenInspectForTool(question: String): ToolExecutionResult {
        val s = settings.value
        val result = screenUnderstanding.analyzeCurrentOrAttached(
            apiKey = s.customGeminiKey,
            modelId = s.geminiModelId,
            userQuestion = question,
            attachedBitmap = _attachedMedia.value?.bitmap,
            languageMode = s.languageMode
        )
        return result.fold(
            onSuccess = { analysis ->
                ToolExecutionResult(
                    toolName = "inspect_screen",
                    status = ExecutionStatus.SUCCESS,
                    message = analysis
                )
            },
            onFailure = { err ->
                ToolExecutionResult(
                    toolName = "inspect_screen",
                    status = ExecutionStatus.NEEDS_PERMISSION,
                    message = err.localizedMessage ?: "Enable Accessibility Service or attach a screenshot first.",
                    requiredPermission = "ACCESSIBILITY_SERVICE"
                )
            }
        )
    }

    fun searchContactsInDashboard(query: String) {
        if (!permissionManager.hasContacts()) {
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.READ_CONTACTS))
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val found = contactManager.findContacts(query, limit = 12)
            withContext(Dispatchers.Main) {
                _contactSearchResults.value = found
            }
        }
    }

    fun toggleOverlayBubble(enable: Boolean) {
        viewModelScope.launch {
            if (enable) {
                if (!requireGeminiApiKey()) return@launch
                if (!permissionManager.hasMicrophone()) {
                    _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.RECORD_AUDIO))
                    return@launch
                }
                if (!Settings.canDrawOverlays(appContext)) {
                    runCatching {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${appContext.packageName}")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        appContext.startActivity(intent)
                    }
                    _systemEvents.tryEmit(
                        SystemEvent.ShowToast("Display over other apps পারমিশন চালু করে আবার Floating Bubble অন করুন")
                    )
                    return@launch
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !permissionManager.hasNotifications()) {
                    _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.POST_NOTIFICATIONS))
                }
                FloatingOverlayService.start(appContext, isListening = true, isSpeaking = false)
                settingsManager.setOverlayBubbleEnabled(true)
                // Brief wait so isOverlayRunning flips true before startHandsFreeSession checks it
                var waited = 0L
                while (!FloatingOverlayService.isOverlayRunning.value && waited < 350L) {
                    delay(25L)
                    waited += 25L
                }
                startHandsFreeSession()
                _systemEvents.tryEmit(SystemEvent.ShowToast("Floating Bubble চালু — ব্যাকগ্রাউন্ড লিসেনিং অন!"))
            } else {
                FloatingOverlayService.stop(appContext)
                settingsManager.setOverlayBubbleEnabled(false)
                stopHandsFreeSession(stopOverlay = true)
                _systemEvents.tryEmit(SystemEvent.ShowToast("Floating Bubble বন্ধ — ব্যাকগ্রাউন্ড লিসেনিং অফ!"))
            }
            refreshSystemSnapshot()
        }
    }

    fun toggleForegroundWakeService(enable: Boolean) {
        toggleOverlayBubble(enable)
    }

    fun startScreenShare(resultCode: Int, data: Intent) {
        if (!requireGeminiApiKey()) return
        if (!permissionManager.hasMicrophone()) {
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.RECORD_AUDIO))
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !permissionManager.hasNotifications()) {
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.POST_NOTIFICATIONS))
        }
        ScreenShareService.start(appContext, resultCode, data)
        screenShareStreamJob?.cancel()
        screenShareStreamJob = viewModelScope.launch(Dispatchers.IO) {
            // Allow foreground service a brief moment to start and grab its first frame
            var waitedMs = 0L
            while (!ScreenShareService.isSharing.value && waitedMs < 3000L) {
                delay(100L)
                waitedMs += 100L
            }
            while (ScreenShareService.isSharing.value) {
                val frame = ScreenShareService.latestFrameJpeg.value
                if (frame != null && frame.isNotEmpty() && geminiLiveClient.isActive.value) {
                    geminiLiveClient.sendVideoFrame(frame)
                }
                delay(1500L)
            }
        }
        if (!_handsFreeActive.value && permissionManager.hasMicrophone()) {
            startHandsFreeSession()
        }
        _systemEvents.tryEmit(SystemEvent.ShowToast("লাইভ স্ক্রিন শেয়ার চালু! এখন মুখে বলুন, আমি স্ক্রিন দেখে সাহায্য ও কন্ট্রোল করব।"))
    }

    fun stopScreenShare() {
        screenShareStreamJob?.cancel()
        screenShareStreamJob = null
        ScreenShareService.stop(appContext)
        _systemEvents.tryEmit(SystemEvent.ShowToast("স্ক্রিন শেয়ার বন্ধ হয়েছে।"))
    }

    fun runDirectQuickTool(toolName: String, params: Map<String, String> = emptyMap()) {
        viewModelScope.launch {
            val call = PlannedToolCall(toolName = toolName, parameters = params)
            val result = handlePlannedToolCall(call, settings.value)
            if (result != null) {
                _lastToolTrace.value = listOf(result)
                _activeStatusLine.value = result.message
                _systemEvents.tryEmit(SystemEvent.ShowToast(result.message))
            }
        }
    }

    fun testAssistantVoice() {
        if (!requireGeminiApiKey()) return
        val s = settings.value
        val sample = if (s.languageMode == LanguageMode.ENGLISH) {
            "Hello! I am ${s.assistantName}, ready in my female voice."
        } else {
            "নমস্কার! আমি ${s.assistantName}, আপনার ব্যক্তিগত সহকারী। বলুন, আমি আপনাকে কীভাবে সাহায্য করতে পারি?"
        }
        val preferBn = s.languageMode != LanguageMode.ENGLISH
        speakWithPreferredEngine(
            text = sample,
            preferBengali = preferBn,
            autoListenAfter = false
        )
    }

    private fun speakIfEnabled(text: String, languageHint: String, autoListenAfter: Boolean) {
        if (!hasVerifiedGeminiKey()) {
            stopAllSpeech()
            _phase.value = AssistantPhase.IDLE
            return
        }
        val s = settings.value
        if (!s.autoSpeakResponses) {
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = ""
            if (autoListenAfter && (_handsFreeActive.value || sessionContinuousActive)) {
                scheduleNextListen(0L)
            }
            return
        }
        speakWithPreferredEngine(
            text = text,
            preferBengali = languageHint == "bn" || containsBengali(text),
            autoListenAfter = autoListenAfter
        )
    }

    private fun speakWithPreferredEngine(
        text: String,
        preferBengali: Boolean,
        autoListenAfter: Boolean
    ) {
        if (!hasVerifiedGeminiKey()) {
            stopAllSpeech()
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = MISSING_GEMINI_API_KEY_ERROR
            return
        }
        val s = settings.value
        stopAllSpeech()
        ForegroundAssistantService.setPaused(true)
        _phase.value = AssistantPhase.SPEAKING
        _activeStatusLine.value = ""

        val onDone: (preserveStatus: Boolean) -> Unit = { preserveStatus ->
            _geminiSpeaking.value = false
            _phase.value = AssistantPhase.IDLE
            if (!preserveStatus) {
                _activeStatusLine.value = ""
            }
            if (!appInForeground && hasVerifiedGeminiKey() && _handsFreeActive.value && FloatingOverlayService.isOverlayRunning.value) {
                ForegroundAssistantService.setPaused(false)
            } else if (autoListenAfter && hasVerifiedGeminiKey() && (_handsFreeActive.value || sessionContinuousActive)) {
                scheduleNextListen(0L)
            }
        }

        val useElevenLabs = s.voiceProvider == VoiceProviderMode.ELEVENLABS && s.elevenLabsApiKey.isNotBlank()
        // Always enforce Google Gemini's real human female voice (Aoede / Kore / Zephyr / Leda)
        val geminiVoice = com.example.data.sanitizeFemaleGeminiVoice(
            s.selectedGeminiVoiceName.ifBlank { s.voiceStyle.geminiVoiceName }
        )

        when {
            useElevenLabs -> {
                _geminiSpeaking.value = true
                ttsJob = viewModelScope.launch {
                    val played = elevenLabsPlayer.synthesizeAndPlay(
                        text = text,
                        apiKey = s.elevenLabsApiKey,
                        voiceId = s.elevenLabsVoiceId,
                        modelId = s.elevenLabsModelId,
                        onStart = { _geminiSpeaking.value = true },
                        onComplete = { onDone(false) }
                    )
                    if (!played) {
                        val gPlayed = geminiTtsPlayer.synthesizeAndPlay(
                            apiKey = s.customGeminiKey,
                            text = text,
                            voiceName = geminiVoice,
                            ttsModelId = s.geminiTtsModelId,
                            onStart = { _geminiSpeaking.value = true },
                            onComplete = { onDone(false) }
                        )
                        if (!gPlayed) {
                            _geminiSpeaking.value = false
                            val localOk = ttsManager.hasFemaleVoiceFor(preferBengali) && ttsManager.speak(
                                text = text,
                                rate = s.ttsRate,
                                pitch = s.ttsPitch,
                                preferBengali = preferBengali,
                                preferFemale = true,
                                preferredVoiceName = s.preferredVoiceName,
                                onDone = { onDone(false) }
                            )
                            if (!localOk) {
                                _activeStatusLine.value = geminiTtsPlayer.lastError?.let { "Voice retry needed ($it)" }
                                    ?: "Voice temporarily busy. Please try again."
                                onDone(true)
                            }
                        }
                    }
                }
            }
            else -> {
                // ALWAYS synthesize with Google Gemini's real human female voice (Aoede / Kore / Zephyr / Leda).
                // Never fall back to a male or unverified Android system voice.
                _geminiSpeaking.value = true
                ttsJob = viewModelScope.launch {
                    val played = geminiTtsPlayer.synthesizeAndPlay(
                        apiKey = s.customGeminiKey,
                        text = text,
                        voiceName = geminiVoice,
                        ttsModelId = s.geminiTtsModelId,
                        onStart = { _geminiSpeaking.value = true },
                        onComplete = { onDone(false) }
                    )
                    if (!played) {
                        _geminiSpeaking.value = false
                        val localOk = ttsManager.hasFemaleVoiceFor(preferBengali) && ttsManager.speak(
                            text = text,
                            rate = s.ttsRate,
                            pitch = s.ttsPitch,
                            preferBengali = preferBengali,
                            preferFemale = true,
                            preferredVoiceName = s.preferredVoiceName,
                            onDone = { onDone(false) }
                        )
                        if (!localOk) {
                            Log.w(TAG, "Gemini female TTS unavailable (${geminiTtsPlayer.lastError}); refused male fallback.")
                            _activeStatusLine.value = geminiTtsPlayer.lastError?.let { "Voice retry needed ($it)" }
                                ?: "Gemini voice busy. Please try again."
                            onDone(true)
                        }
                    }
                }
            }
        }
    }

    private suspend fun recordError(message: String) {
        _lastError.value = message
        _phase.value = AssistantPhase.ERROR
        _activeStatusLine.value = message
        conversationDao.insert(
            ConversationMessageEntity(
                role = "assistant",
                text = message,
                executionStatus = "FAILED"
            )
        )
    }

    fun addReminder(title: String, timeText: String) {
        if (title.isBlank()) return
        viewModelScope.launch { reminderDao.insert(ReminderEntity(title = title.trim(), timeText = timeText.ifBlank { "Today" })) }
    }
    fun toggleReminderDone(id: Long, done: Boolean) = viewModelScope.launch { reminderDao.setDone(id, done) }
    fun deleteReminder(id: Long) = viewModelScope.launch { reminderDao.deleteById(id) }

    fun addExpense(title: String, amount: Double, category: String, personName: String) {
        if (title.isBlank() || amount <= 0.0) return
        viewModelScope.launch {
            expenseDao.insert(ExpenseEntity(title = title.trim(), amount = amount, category = category, personName = personName.trim()))
        }
    }
    fun deleteExpense(id: Long) = viewModelScope.launch { expenseDao.deleteById(id) }
    fun clearExpenses() = viewModelScope.launch { expenseDao.clearAll() }

    fun updateAssistantName(name: String) = viewModelScope.launch { settingsManager.updateAssistantName(name) }
    fun updateOwnerName(name: String) = viewModelScope.launch { settingsManager.updateOwnerName(name) }
    fun updateDashboardTitle(title: String) = viewModelScope.launch { settingsManager.updateDashboardTitle(title) }
    fun updateProfilePhotoPath(path: String) = viewModelScope.launch { settingsManager.updateProfilePhotoPath(path) }
    fun updateThemeId(themeId: AppThemeId) = viewModelScope.launch { settingsManager.updateThemeId(themeId) }
    fun updateAiProvider(mode: AiProviderMode) = viewModelScope.launch { settingsManager.updateAiProvider(mode) }
    fun updateCustomGeminiKey(key: String) = viewModelScope.launch { settingsManager.updateCustomGeminiKey(key) }
    fun updateCustomGroqKey(key: String) = viewModelScope.launch { settingsManager.updateCustomGroqKey(key) }
    fun setAutoFailoverProvider(enabled: Boolean) = viewModelScope.launch { settingsManager.setAutoFailoverProvider(enabled) }
    fun setAutomationEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setAutomationEnabled(enabled) }
    fun setAutomationPaused(paused: Boolean) = viewModelScope.launch { settingsManager.setAutomationPaused(paused) }
    fun setMsgAnnounceWhatsApp(enabled: Boolean) = viewModelScope.launch { settingsManager.setMsgAnnounceWhatsApp(enabled) }
    fun setMsgAnnounceTelegram(enabled: Boolean) = viewModelScope.launch { settingsManager.setMsgAnnounceTelegram(enabled) }
    fun setMsgAnnounceMessenger(enabled: Boolean) = viewModelScope.launch { settingsManager.setMsgAnnounceMessenger(enabled) }
    fun setMsgAnnounceInstagram(enabled: Boolean) = viewModelScope.launch { settingsManager.setMsgAnnounceInstagram(enabled) }
    fun setMsgReadBody(enabled: Boolean) = viewModelScope.launch { settingsManager.setMsgReadBody(enabled) }
    fun setCallAnnounceEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setCallAnnounceEnabled(enabled) }
    fun updateCallAnnounceTemplate(tpl: String) = viewModelScope.launch { settingsManager.updateCallAnnounceTemplate(tpl) }
    fun setBatteryAnnounceEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setBatteryAnnounceEnabled(enabled) }
    fun setBatteryPlugEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setBatteryPlugEnabled(enabled) }
    fun setBatteryUnplugEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setBatteryUnplugEnabled(enabled) }
    fun setBatteryLowEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setBatteryLowEnabled(enabled) }
    fun setBatteryLowPercent(pct: Int) = viewModelScope.launch { settingsManager.setBatteryLowPercent(pct) }
    fun setBatteryFullEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setBatteryFullEnabled(enabled) }
    fun setBatteryFullPercent(pct: Int) = viewModelScope.launch { settingsManager.setBatteryFullPercent(pct) }
    fun updateBatteryPlugTemplate(tpl: String) = viewModelScope.launch { settingsManager.updateBatteryPlugTemplate(tpl) }
    fun updateBatteryUnplugTemplate(tpl: String) = viewModelScope.launch { settingsManager.updateBatteryUnplugTemplate(tpl) }
    fun updateBatteryLowTemplate(tpl: String) = viewModelScope.launch { settingsManager.updateBatteryLowTemplate(tpl) }
    fun updateBatteryFullTemplate(tpl: String) = viewModelScope.launch { settingsManager.updateBatteryFullTemplate(tpl) }
    fun updateWakeWord(word: String) = viewModelScope.launch { settingsManager.updateWakeWord(word) }
    fun updateLanguageMode(mode: LanguageMode) = viewModelScope.launch { settingsManager.updateLanguageMode(mode) }
    fun updateVoiceStyle(style: com.example.data.VoiceStyle) = viewModelScope.launch { settingsManager.updateVoiceStyle(style) }
    fun updatePreferredVoice(voiceName: String) = viewModelScope.launch { settingsManager.updatePreferredVoiceName(voiceName) }
    fun updateListeningMode(mode: com.example.data.ListeningMode) = viewModelScope.launch { settingsManager.updateListeningMode(mode) }
    fun setAutoSpeak(enabled: Boolean) = viewModelScope.launch { settingsManager.setAutoSpeakResponses(enabled) }
    fun setConfirmSensitive(enabled: Boolean) = viewModelScope.launch { settingsManager.setConfirmSensitiveActions(enabled) }
    fun updatePersonality(note: String) = viewModelScope.launch { settingsManager.updatePersonalityNote(note) }
    fun updateTtsRate(rate: Float) = viewModelScope.launch { settingsManager.updateTtsRate(rate) }
    fun updateTtsPitch(pitch: Float) = viewModelScope.launch { settingsManager.updateTtsPitch(pitch) }
    fun setInstantVoiceMode(enabled: Boolean) = viewModelScope.launch { settingsManager.setInstantVoiceMode(enabled) }
    fun updateSleepWord(word: String) = viewModelScope.launch { settingsManager.updateSleepWord(word) }
    fun updateVoiceProvider(mode: VoiceProviderMode) = viewModelScope.launch { settingsManager.updateVoiceProvider(mode) }
    fun updateAppearanceMode(mode: AppAppearanceMode) = viewModelScope.launch { settingsManager.updateAppearanceMode(mode) }
    fun updateCharacterPose(index: Int) = viewModelScope.launch { settingsManager.updateCharacterPose(index) }
    fun updateCharacterBackground(bg: CharacterBackground) = viewModelScope.launch { settingsManager.updateCharacterBackground(bg) }
    fun updateCharacterAvatar(avatar: CharacterAvatar) = viewModelScope.launch { settingsManager.updateCharacterAvatar(avatar) }
    fun updateCharacterAnimSpeed(speed: Float) = viewModelScope.launch { settingsManager.updateCharacterAnimSpeed(speed) }
    fun updateCharacterScale(scale: Float) = viewModelScope.launch { settingsManager.updateCharacterScale(scale) }
    fun updateCharacterOpacity(alpha: Float) = viewModelScope.launch { settingsManager.updateCharacterOpacity(alpha) }
    fun setCharacterIdleAnim(enabled: Boolean) = viewModelScope.launch { settingsManager.setCharacterIdleAnim(enabled) }
    fun setCharacterGreetingAnim(enabled: Boolean) = viewModelScope.launch { settingsManager.setCharacterGreetingAnim(enabled) }
    fun setCharacterVisible(enabled: Boolean) = viewModelScope.launch { settingsManager.setCharacterVisible(enabled) }
    fun saveElevenLabsConfig(apiKey: String, voiceId: String, modelId: String = "eleven_v3") = viewModelScope.launch {
        settingsManager.updateElevenLabsApiKey(apiKey)
        settingsManager.updateElevenLabsVoiceId(voiceId)
        settingsManager.updateElevenLabsModelId(modelId)
        _apiTestStatus.value = "ElevenLabs settings saved privately on device."
        _apiTestError.value = null
    }
    fun updateGeminiApiKeyAndConnect(apiKey: String) = viewModelScope.launch {
        val clean = apiKey.trim()
        if (clean.isBlank()) {
            stopHandsFreeSession(stopOverlay = true)
            settingsManager.clearGeminiVerification(clearKey = true)
            _apiTestStatus.value = "API key cleared."
            _apiTestError.value = null
            _apiKeyTesting.value = false
            return@launch
        }
        _apiKeyTesting.value = true
        _apiTestStatus.value = "Verifying key & auto-detecting all available Gemini models…"
        _apiTestError.value = null
        val result = geminiService.verifyAndAutoSelectModel(
            apiKey = clean,
            preferredModelId = settings.value.geminiModelId
        )
        _apiKeyTesting.value = false
        if (result.ok) {
            settingsManager.saveVerifiedGeminiSession(
                apiKey = clean,
                activeModelId = result.activeModelId,
                ttsModelId = result.detectedTtsModelId,
                serializedModels = com.example.ai.GeminiService.serializeModels(result.availableModels)
            )
            // Keep female voice active by default when connecting
            if (settings.value.selectedGeminiVoiceName.isBlank()) {
                settingsManager.updateSelectedGeminiVoiceName("Aoede")
            }
            _missingApiKeyWarning.value = null
            _lastError.value = null
            _visionError.value = null
            _activeStatusLine.value = "Connected • ${result.activeModelId}"
            _apiTestStatus.value = "✓ Connected! Auto-selected: ${result.activeModelId} (${result.availableModels.size} models detected)."
            _apiTestError.value = null
            geminiLiveClient.preWarm(clean)
        } else {
            stopHandsFreeSession(stopOverlay = true)
            settingsManager.clearGeminiVerification(clearKey = true)
            val err = result.errorMessage ?: "Invalid Gemini API key. Connection failed."
            _apiTestStatus.value = ""
            _apiTestError.value = "FAILED: $err"
            _activeStatusLine.value = MISSING_GEMINI_API_KEY_ERROR
        }
    }
    fun updateSelectedGeminiVoiceName(name: String) = viewModelScope.launch {
        settingsManager.updateSelectedGeminiVoiceName(name)
        settingsManager.updateVoiceProvider(VoiceProviderMode.GEMINI_VOICE)
    }
    fun updatePersonalityMode(mode: PersonalityMode) = viewModelScope.launch { settingsManager.updatePersonalityMode(mode) }
    fun updateReplyDelaySeconds(seconds: Int) = viewModelScope.launch { settingsManager.updateReplyDelaySeconds(seconds) }
    fun updateReplyLimit(limit: Int) = viewModelScope.launch { settingsManager.updateReplyLimit(limit) }
    fun updateDefaultCountryCode(code: String) = viewModelScope.launch { settingsManager.updateDefaultCountryCode(code) }
    fun setWakeSleepEnabled(enabled: Boolean) = viewModelScope.launch { settingsManager.setWakeSleepEnabled(enabled) }
    fun addSavedPerson(person: SavedPersonEntity) = viewModelScope.launch { savedPersonDao.insert(person) }
    fun deleteSavedPerson(id: Long) = viewModelScope.launch { savedPersonDao.deleteById(id) }
    fun toggleDailyRoutine(slot: String, enabled: Boolean) = viewModelScope.launch {
        when (slot) {
            "breakfast" -> {
                settingsManager.setDailyRoutineBreakfast(enabled)
                if (enabled) scheduleTaskNotification("Morning Breakfast (সকালের নাস্তা)", "Time for breakfast! — ${settings.value.assistantName}", 60)
            }
            "lunch" -> {
                settingsManager.setDailyRoutineLunch(enabled)
                if (enabled) scheduleTaskNotification("Lunch (দুপুরের খাবার)", "Time for lunch! — ${settings.value.assistantName}", 120)
            }
            "dinner" -> {
                settingsManager.setDailyRoutineDinner(enabled)
                if (enabled) scheduleTaskNotification("Dinner (রাতের খাবার)", "Time for dinner! — ${settings.value.assistantName}", 180)
            }
            "late_night" -> {
                settingsManager.setDailyRoutineLateNight(enabled)
                if (enabled) scheduleTaskNotification("Late Night (ঘুমানোর সময়)", "Time to rest! — ${settings.value.assistantName}", 240)
            }
        }
    }
    fun updateGeminiModelId(modelId: String) = viewModelScope.launch {
        val clean = modelId.trim().removePrefix("models/").trim()
        settingsManager.updateGeminiModelId(clean)
        _apiTestStatus.value = "Preferred Gemini model set to $clean."
        _apiTestError.value = null
    }
    fun updateCustomInstructions(text: String) = viewModelScope.launch {
        settingsManager.updateCustomInstructions(text)
        _apiTestStatus.value = "Custom AI instructions saved."
    }
    fun completeOnboarding() = viewModelScope.launch { settingsManager.setOnboardingCompleted(true) }
    fun completePermissionsSetup() = viewModelScope.launch {
        settingsManager.setPermissionsSetupCompleted(true)
        refreshSystemSnapshot()
    }
    fun reopenPermissionsSetup() = viewModelScope.launch {
        settingsManager.setPermissionsSetupCompleted(false)
    }

    fun testElevenLabsConnection(apiKey: String) {
        viewModelScope.launch {
            _apiTestStatus.value = "Testing ElevenLabs connection…"
            _apiTestError.value = null
            elevenLabsPlayer.testConnection(apiKey).fold(
                onSuccess = { _apiTestStatus.value = it },
                onFailure = {
                    _apiTestStatus.value = ""
                    _apiTestError.value = it.localizedMessage ?: "ElevenLabs connection failed."
                }
            )
        }
    }

    fun testGeminiConnection(overrideKey: String? = null) {
        val keyToTest = overrideKey?.trim()?.ifBlank { settings.value.customGeminiKey } ?: settings.value.customGeminiKey
        if (keyToTest.isBlank()) {
            _apiTestStatus.value = ""
            _apiTestError.value = MISSING_GEMINI_API_KEY_ERROR
            _missingApiKeyWarning.value = MISSING_GEMINI_API_KEY_ERROR
            return
        }
        viewModelScope.launch {
            _apiKeyTesting.value = true
            _apiTestStatus.value = "Testing key & auto-detecting Gemini models…"
            _apiTestError.value = null
            val result = geminiService.verifyAndAutoSelectModel(keyToTest, settings.value.geminiModelId)
            _apiKeyTesting.value = false
            if (result.ok) {
                settingsManager.saveVerifiedGeminiSession(
                    apiKey = keyToTest,
                    activeModelId = result.activeModelId,
                    ttsModelId = result.detectedTtsModelId,
                    serializedModels = com.example.ai.GeminiService.serializeModels(result.availableModels)
                )
                _missingApiKeyWarning.value = null
                _lastError.value = null
                _visionError.value = null
                _apiTestStatus.value = "✓ Connected! Active model: ${result.activeModelId} (${result.availableModels.size} models detected)."
            } else {
                stopHandsFreeSession(stopOverlay = true)
                settingsManager.clearGeminiVerification(clearKey = true)
                _apiTestStatus.value = ""
                _apiTestError.value = "FAILED: ${result.errorMessage ?: "Gemini key verification failed."}"
            }
        }
    }

    fun analyzeVisionBitmap(bitmap: Bitmap, prompt: String, speakResult: Boolean = true) {
        val s = settings.value
        if (!s.customGeminiKey.isNotBlank() || !s.geminiKeyVerified) {
            val msg = if (s.customGeminiKey.isBlank()) MISSING_GEMINI_API_KEY_ERROR else com.example.ai.UNVERIFIED_GEMINI_API_KEY_ERROR
            _visionResult.value = ""
            _visionError.value = "Error: $msg"
            _missingApiKeyWarning.value = msg
            return
        }
        if (_visionBusy.value) return
        viewModelScope.launch {
            _visionBusy.value = true
            _visionError.value = null
            _visionResult.value = ""
            val detectedIds = com.example.ai.GeminiService.deserializeModels(s.detectedGeminiModels).map { it.id }
            runCatching {
                geminiService.analyzeScreenOrImage(
                    apiKey = s.customGeminiKey,
                    modelId = s.geminiModelId,
                    prompt = prompt,
                    screenTextSummary = null,
                    image = bitmap,
                    fallbackModels = detectedIds,
                    onModelUsed = { usedModel ->
                        viewModelScope.launch { settingsManager.updateGeminiModelId(usedModel) }
                    },
                    onPartial = { partial -> _visionResult.value = partial }
                )
            }.fold(
                onSuccess = { finalText ->
                    _visionResult.value = finalText
                    if (speakResult) {
                        speakIfEnabled(finalText, if (containsBengali(finalText)) "bn" else "en", false)
                    }
                },
                onFailure = { err ->
                    _visionError.value = err.localizedMessage ?: "Vision analysis failed."
                }
            )
            _visionBusy.value = false
        }
    }

    private suspend fun tryExecuteLiveActionSilently(rawText: String): Boolean {
        val match = matchPhoneAction(rawText) ?: return false
        val (result, _) = match
        _lastToolTrace.value = listOf(result)
        _activeStatusLine.value = result.message
        Log.i(TAG, "Live instant action executed: ${result.toolName} -> ${result.status} (${result.message})")
        return true
    }

    private fun isCompleteInstantActionPhrase(rawText: String): Boolean {
        val q = rawText.trim().lowercase()
            .replace("।", "")
            .replace(".", "")
            .replace(",", "")
            .trim()
        if (q.length < 3) return false
        val endTriggers = listOf(
            "বের হয়ে যাও", "বের হয়ে যাও", "বের হও", "বেরোও", "বেরিয়ে যাও", "বেরিয়ে যাও", "বের",
            "হোমে যাও", "হোম স্ক্রিনে যাও", "ব্যাক যাও", "ব্যাক করো", "পিছনে যাও", "পেছনে যাও", "ফিরে যাও",
            "বন্ধ করো", "বন্ধ করে দাও", "অফ করো", "অফ করে দাও", "অন করো", "অন করে দাও",
            "চালু করো", "চালু করে দাও", "ওপেন করো", "খোলো", "খুলে দাও", "খুলে দে", "খুলো",
            "ঢুকো", "ঢোকো", "ঢুকে যাও", "ঢুকে পড়ো", "ঢুকে পড়ো", "প্রবেশ করো", "যাও", "যা",
            "ট্যাপ করো", "ক্লিক করো", "চাপ দাও", "নামাও", "নামো", "উঠাও", "উঠো", "বাড়াও", "বাড়াও", "কমাও",
            "জ্বালাও", "জ্বালা", "নিভাও", "নাও", "পাঠিয়ে দাও", "পাঠিয়ে দাও", "লক করো", "স্ক্রিনশট নাও",
            "সব কেটে দাও", "কেটে দাও", "করে দাও", "করে দে",
            "go home", "go back", "scroll down", "scroll up", "swipe up", "swipe down",
            "turn on", "turn off", "close app", "exit app", "take screenshot", "lock screen",
            "torch on", "torch off", "light on", "light off", "flashlight on", "flashlight off", "press send", "press enter"
        )
        if (endTriggers.any { q.endsWith(it) }) return true
        val exactTriggers = listOf(
            "home", "back", "হোম", "ব্যাক", "পিছনে", "পেছনে", "স্ক্রিনশট", "screenshot",
            "রিসেন্ট", "recents", "exit", "বের", "সাইলেন্ট", "silent", "ভাইব্রেট", "vibrate",
            "টর্চ অন", "টর্চ অফ", "লাইট অন", "লাইট অফ", "লাইট জ্বালাও", "লাইট বন্ধ",
            "ফ্ল্যাশলাইট অন", "ফ্ল্যাশলাইট অফ", "ফ্ল্যাশ অন", "ফ্ল্যাশ অফ",
            "ওয়াইফাই অন", "ওয়াইফাই অফ", "ওয়াইফাই অন", "ওয়াইফাই অফ", "ওয়াইফাই চালু", "ওয়াইফাই বন্ধ",
            "ব্লুটুথ অন", "ব্লুটুথ অফ", "ব্লুটুথ চালু", "ব্লুটুথ বন্ধ",
            "ডাটা অন", "ডাটা অফ", "ডাটা চালু", "ডাটা বন্ধ",
            "হটস্পট অন", "হটস্পট অফ", "হটস্পট চালু", "হটস্পট বন্ধ",
            "লোকেশন অন", "লোকেশন অফ", "ফ্লাইট মোড অন", "ফ্লাইট মোড অফ", "ডার্ক মোড অন", "ডার্ক মোড অফ",
            "স্ক্রল ডাউন", "স্ক্রল আপ", "নিচে নামো", "একটু নিচে", "আরো নিচে", "উপরে উঠাও", "একটু উপরে", "আরো উপরে",
            "সাউন্ড ফুল", "ভলিউম ফুল", "সাউন্ড বাড়াও", "সাউন্ড বাড়াও", "সাউন্ড কমাও", "ভলিউম বাড়াও", "ভলিউম কমাও",
            "ডাউনলোড", "downloads", "পরের ভিডিও", "আগের ভিডিও", "পরের গান", "আগের গান",
            "কয়টা বাজে", "কয়টা বাজে", "ব্যাটারি কত",
            "সেটিং", "সেটিংস", "settings", "ইউটিউব", "youtube", "ফেসবুক", "facebook",
            "ক্যামেরা", "camera", "গ্যালারি", "gallery", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "whatsapp",
            "ইনস্টাগ্রাম", "instagram", "টিকটক", "tiktok", "মেসেঞ্জার", "messenger", "টেলিগ্রাম", "telegram",
            "ক্রোম", "chrome", "ক্যালকুলেটর", "calculator", "ম্যাপস", "maps", "প্লে স্টোর", "play store"
        )
        if (q in exactTriggers) return true
        if ((q.startsWith("open ") || q.startsWith("enter ") || q.startsWith("close ") || q.startsWith("exit ") || q.startsWith("tap ") || q.startsWith("click ")) && q.split(" ").size in 2..3) {
            return q.split(" ").last().length >= 3
        }
        return false
    }

    private fun cleanBengaliTarget(raw: String): String {
        var t = raw.trim()
            .replace("।", "")
            .replace(".", "")
            .replace(",", "")
            .trim()
        val prefixes = listOf(
            "দয়া করে ", "দয়া করে ", "একটু ", "আমার ", "ফোনের ", "ফোন ",
            "সেটিংস এর ভিতরে ", "সেটিংসের ভিতরে ", "সেটিংয়ের ভিতরে ", "সেটিংয়ের ভিতরে ", "সেটিং এর ভিতরে ",
            "ভিতরে ", "ভিতরের ", "ভেতরে ", "ভেতরের ", "আরেকটা ", "আরেকটি ", "একটা ", "একটি ",
            "অ্যাপস ", "অ্যাপ "
        )
        var changed = true
        while (changed) {
            changed = false
            for (p in prefixes) {
                if (t.startsWith(p, ignoreCase = true)) {
                    t = t.substring(p.length).trim()
                    changed = true
                }
            }
        }
        val suffixes = listOf(
            " অপশনে", " অপশন", " ফাইলে", " ফাইলটাতে", " ফাইলটিতে", " ফাইল", " ফোল্ডারে", " ফোল্ডার",
            " পেজে", " মেনুতে", " অ্যাপে", " অ্যাপ", "-এ", " তে", "তে", " য়ে", " য়ে", "য়", "য়", " এ", "এ", "ে"
        )
        for (s in suffixes) {
            if (t.endsWith(s) && t.length > s.length + 1) {
                t = t.removeSuffix(s).trim()
                break
            }
        }
        return t
    }

    private suspend fun matchPhoneAction(rawText: String): Pair<ToolExecutionResult, String>? {
        val q = rawText.trim().lowercase()
            .replace("।", "")
            .replace(".", "")
            .replace(",", "")
            .trim()
        val isBn = containsBengali(rawText)

        // 0. Quick Settings real human-like tile toggling (Wi-Fi, Bluetooth, Hotspot, Mobile Data, Airplane, Dark Mode, Location)
        val wantsOn = q.contains(" on") || q.endsWith("অন") || q.contains("অন করো") || q.contains("চালু করো") || q.contains("turn on") || q.contains("enable ")
        val wantsOff = q.contains(" off") || q.endsWith("অফ") || q.contains("অফ করো") || q.contains("বন্ধ করো") || q.contains("turn off") || q.contains("disable ")
        if ((wantsOn || wantsOff) && accessibilityConnected.value) {
            val desiredOn = wantsOn && !wantsOff
            val quickTile: Pair<String, String>? = when {
                q.contains("wifi") || q.contains("wi-fi") || q.contains("ওয়াইফাই") || q.contains("ওয়াইফাই") ->
                    "Wi-Fi" to (if (isBn) (if (desiredOn) "ওয়াইফাই অন করে দিয়েছি।" else "ওয়াইফাই অফ করে দিয়েছি।") else (if (desiredOn) "Turned Wi-Fi ON." else "Turned Wi-Fi OFF."))
                q.contains("bluetooth") || q.contains("ব্লুটুথ") ->
                    "Bluetooth" to (if (isBn) (if (desiredOn) "ব্লুটুথ অন করে দিয়েছি।" else "ব্লুটুথ অফ করে দিয়েছি।") else (if (desiredOn) "Turned Bluetooth ON." else "Turned Bluetooth OFF."))
                q.contains("hotspot") || q.contains("হটস্পট") ->
                    "Hotspot" to (if (isBn) (if (desiredOn) "হটস্পট অন করে দিয়েছি।" else "হটস্পট অফ করে দিয়েছি।") else (if (desiredOn) "Turned Hotspot ON." else "Turned Hotspot OFF."))
                q.contains("mobile data") || q.contains("মোবাইল ডাটা") || q.contains("ডাটা") ->
                    "Mobile data" to (if (isBn) (if (desiredOn) "মোবাইল ডাটা অন করে দিয়েছি।" else "মোবাইল ডাটা অফ করে দিয়েছি।") else (if (desiredOn) "Turned Mobile Data ON." else "Turned Mobile Data OFF."))
                q.contains("airplane") || q.contains("flight mode") || q.contains("এয়ারপ্লেন") || q.contains("ফ্লাইট মোড") ->
                    "Airplane mode" to (if (isBn) (if (desiredOn) "ফ্লাইট মোড অন করেছি।" else "ফ্লাইট মোড অফ করেছি।") else (if (desiredOn) "Turned Airplane mode ON." else "Turned Airplane mode OFF."))
                q.contains("dark mode") || q.contains("ডার্ক মোড") ->
                    "Dark mode" to (if (isBn) (if (desiredOn) "ডার্ক মোড অন করেছি।" else "ডার্ক মোড অফ করেছি।") else (if (desiredOn) "Turned Dark mode ON." else "Turned Dark mode OFF."))
                q.contains("location") || q.contains("লোকেশন") || q.contains("gps") ->
                    "Location" to (if (isBn) (if (desiredOn) "লোকেশন অন করেছি।" else "লোকেশন অফ করেছি।") else (if (desiredOn) "Turned Location ON." else "Turned Location OFF."))
                else -> null
            }
            if (quickTile != null) {
                val res = accessibilityController.quickSettingsToggle(quickTile.first, desiredOn)
                return res to (if (res.status == ExecutionStatus.SUCCESS) quickTile.second else res.message)
            }
        }
        if (q.contains("auto rotate") || q.contains("অটো রোটেট")) {
            if (wantsOn || wantsOff) {
                val desiredOn = wantsOn && !wantsOff
                return deviceController.setAutoRotate(desiredOn) to (if (isBn) (if (desiredOn) "অটো রোটেট অন করেছি।" else "অটো রোটেট বন্ধ করেছি।") else (if (desiredOn) "Auto-rotate ON." else "Auto-rotate locked."))
            }
        }

        // 0b. EXIT / BACK / HOME FIRST (so "সেটিং থেকে বের হয়ে যাও" or "ইউটিউব থেকে বের হয়ে যাও" NEVER re-opens the app!)
        val wantsExitOrClose = q.contains("বের হয়ে") || q.contains("বের হয়ে") || q.contains("বের হও") ||
            q.contains("বেরোও") || q.contains("বেরিয়ে") || q.contains("বেরিয়ে") ||
            q.contains("ক্লোজ করো") || q.contains("অ্যাপ বন্ধ") || q.startsWith("close ") ||
            q.startsWith("exit ") || q in listOf("exit", "close", "quit", "বের")
        val wantsBack = q in listOf("back", "go back", "ব্যাক", "পিছনে", "পেছনে", "পিছনে যাও", "পেছনে যাও", "ফিরে যাও") ||
            q.contains("ব্যাক করো") || q.contains("ব্যাক যাও") || q.contains("পিছনে যাও") ||
            q.contains("পেছনে যাও") || q.contains("ফিরে যাও") || q.contains("এক ধাপ পেছনে") || q.contains("এক ধাপ পিছনে") ||
            q.contains("এক ধাপ বের") || q.contains("আগের পেজে") || q.contains("আগের স্ক্রিনে")
        if (wantsBack) {
            return accessibilityController.systemNav("back") to (if (isBn) "পিছনে যাচ্ছি।" else "Going back.")
        }
        if (wantsExitOrClose && !q.contains("টর্চ") && !q.contains("ফ্ল্যাশ") && !q.contains("গান") && !q.contains("ওয়াইফাই") && !q.contains("ওয়াইফাই") && !q.contains("ব্লুটুথ") && !q.contains("ডাটা") && !q.contains("হটস্পট") && !q.contains("লোকেশন") && !q.contains("ফ্লাইট") && !q.contains("ডার্ক")) {
            return accessibilityController.systemNav("home") to (if (isBn) "বের হয়ে হোম স্ক্রিনে যাচ্ছি।" else "Exiting to home screen.")
        }

        // 1. Specific Settings sub-sections FIRST (before general "settings")
        val settingSection: Pair<String, String>? = when {
            q.contains("about phone") || q.contains("about device") || q.contains("অ্যাবাউট ফোন") || q.contains("ডিভাইস ইনফো") ->
                "about" to (if (isBn) "অ্যাবাউট ফোন খুলছি।" else "Opening About phone.")
            q.contains("privacy") || q.contains("প্রাইভেসি") ->
                "privacy" to (if (isBn) "প্রাইভেসি সেটিংস খুলছি।" else "Opening Privacy settings.")
            q.contains("vpn") || q.contains("ভিপিএন") ->
                "vpn" to (if (isBn) "ভিপিএন সেটিংস খুলছি।" else "Opening VPN settings.")
            q.contains("nfc") ->
                "nfc" to (if (isBn) "এনএফসি সেটিংস খুলছি।" else "Opening NFC settings.")
            q.contains("keyboard") || q.contains("কিবোর্ড") ->
                "keyboard" to (if (isBn) "কিবোর্ড সেটিংস খুলছি।" else "Opening Keyboard settings.")
            q.contains("default app") || q.contains("ডিফল্ট অ্যাপ") ->
                "default_apps" to (if (isBn) "ডিফল্ট অ্যাপস সেটিংস খুলছি।" else "Opening Default apps.")
            q.contains("wifi") || q.contains("wi-fi") || q.contains("ওয়াইফাই") || q.contains("ওয়াইফাই") ->
                "wifi" to (if (isBn) "ওয়াইফাই সেটিংস খুলছি।" else "Opening Wi-Fi settings.")
            q.contains("bluetooth") || q.contains("ব্লুটুথ") ->
                "bluetooth" to (if (isBn) "ব্লুটুথ সেটিংস খুলছি।" else "Opening Bluetooth settings.")
            q.contains("display") || q.contains("ডিসপ্লে") ->
                "display" to (if (isBn) "ডিসপ্লে সেটিংস খুলছি।" else "Opening Display settings.")
            q.contains("sound settings") || q.contains("সাউন্ড সেটিং") ->
                "sound" to (if (isBn) "সাউন্ড সেটিংস খুলছি।" else "Opening Sound settings.")
            q.contains("storage") || q.contains("স্টোরেজ") ->
                "storage" to (if (isBn) "স্টোরেজ সেটিংস খুলছি।" else "Opening Storage settings.")
            q.contains("battery saver") || q.contains("পাওয়ার সেভার") || q.contains("পাওয়ার সেভার") ->
                "battery_saver" to (if (isBn) "ব্যাটারি সেভার খুলছি।" else "Opening Battery Saver.")
            q.contains("battery settings") || q.contains("ব্যাটারি সেটিং") ->
                "battery" to (if (isBn) "ব্যাটারি সেটিংস খুলছি।" else "Opening Battery settings.")
            q.contains("developer") || q.contains("ডেভেলপার") ->
                "developer" to (if (isBn) "ডেভেলপার অপশন খুলছি।" else "Opening Developer options.")
            q.contains("accessibility") || q.contains("এক্সেসিবিলিটি") || q.contains("অ্যাক্সেসিবিলিটি") ->
                "accessibility" to (if (isBn) "অ্যাক্সেসিবিলিটি সেটিংস খুলছি।" else "Opening Accessibility settings.")
            q.contains("location") || q.contains("gps") || q.contains("লোকেশন") ->
                "location" to (if (isBn) "লোকেশন সেটিংস খুলছি।" else "Opening Location settings.")
            q.contains("airplane") || q.contains("flight mode") || q.contains("এয়ারপ্লেন") || q.contains("ফ্লাইট মোড") ->
                "airplane" to (if (isBn) "ফ্লাইট মোড সেটিংস খুলছি।" else "Opening Airplane mode settings.")
            q.contains("hotspot") || q.contains("হটস্পট") ->
                "hotspot" to (if (isBn) "হটস্পট সেটিংস খুলছি।" else "Opening Hotspot settings.")
            q.contains("mobile data") || q.contains("মোবাইল ডাটা") || q.contains("ডাটা সেটিং") ->
                "data" to (if (isBn) "মোবাইল ডাটা সেটিংস খুলছি।" else "Opening Mobile Data settings.")
            q.contains("security") || q.contains("সিকিউরিটি") ->
                "security" to (if (isBn) "সিকিউরিটি সেটিংস খুলছি।" else "Opening Security settings.")
            q.contains("language settings") || q.contains("ভাষা সেটিং") || q.contains("ল্যাঙ্গুয়েজ সেটিং") || q.contains("ল্যাংগুয়েজ সেটিং") ->
                "language" to (if (isBn) "ল্যাঙ্গুয়েজ সেটিংস খুলছি।" else "Opening Language settings.")
            q.contains("unknown app") || q.contains("unknown source") || q.contains("আননোন অ্যাপ") ->
                "unknown_apps" to (if (isBn) "আননোন অ্যাপ ইন্সটল সেটিংস খুলছি।" else "Opening Install Unknown Apps settings.")
            q.contains("app settings") || q.contains("manage apps") || q.contains("অ্যাপ সেটিং") || q.contains("অ্যাপ ম্যানেজার") ->
                "apps" to (if (isBn) "অ্যাপস সেটিংস খুলছি।" else "Opening Apps settings.")
            q.contains("permission") || q.contains("পারমিশন") ->
                "permissions" to (if (isBn) "অ্যাপ পারমিশন খুলছি।" else "Opening app permissions.")
            q.contains("setting") || q.contains("সেটিং") ->
                "main" to (if (isBn) "সেটিংস ওপেন করে দিয়েছি।" else "Opened Settings.")
            else -> null
        }
        val refersToInsideItem = q.contains("ভিতরে") || q.contains("ভেতরে") || q.contains("আরেকটা") || q.contains("আরেকটি") || q.contains("ফাইলে") || q.contains("অপশনে")
        if (settingSection != null && !refersToInsideItem && (
                q.contains("open") || q.contains("ওপেন") || q.contains("খোল") || q.contains("খুল") ||
                q.contains("যাও") || q.contains("ঢোক") || q.contains("ঢুক") || q.contains("ঢুকে") ||
                q.contains("প্রবেশ") || q.contains("দেখাও") || q.contains("চালু") ||
                wantsOn || wantsOff || q.split(" ").size <= 3
            )
        ) {
            return deviceController.openSettingsScreen(settingSection.first) to settingSection.second
        }

        // 2. Direct hardware, navigation, gestures, downloads, APK, routines
        val direct: Pair<ToolExecutionResult, String>? = when {
            q in listOf("home", "go home", "হোম", "হোমে যাও", "হোম স্ক্রিন") || q.contains("হোমে যাও") || q.contains("হোম স্ক্রিনে যাও") ->
                accessibilityController.systemNav("home") to (if (isBn) "হোম স্ক্রিনে যাচ্ছি।" else "Going home.")
            q.contains("recents") || q.contains("recent apps") || q.contains("রিসেন্ট") ->
                accessibilityController.systemNav("recents") to (if (isBn) "রিসেন্ট অ্যাপ দেখাচ্ছি।" else "Opening recents.")
            q.contains("open notification") || q.contains("নোটিফিকেশন দেখাও") || q.contains("নোটিফিকেশন খোলো") ->
                accessibilityController.systemNav("notifications") to (if (isBn) "নোটিফিকেশন খুলছি।" else "Opening notifications.")
            q.contains("quick settings") || q.contains("control panel") || q.contains("কুইক সেটিংস") || q.contains("কন্ট্রোল প্যানেল") ->
                accessibilityController.systemNav("quick_settings") to (if (isBn) "কুইক সেটিংস খুলছি।" else "Opening quick settings.")
            q.contains("screenshot") || q.contains("স্ক্রিনশট") ->
                accessibilityController.systemNav("screenshot") to (if (isBn) "স্ক্রিনশট নিচ্ছি।" else "Taking screenshot.")
            q.contains("lock screen") || q.contains("lock phone") || q.contains("ফোন লক") || q.contains("স্ক্রিন লক") ->
                accessibilityController.systemNav("lock_screen") to (if (isBn) "ফোন লক করছি।" else "Locking screen.")
            q.contains("power menu") || q.contains("power dialog") || q.contains("পাওয়ার মেনু") || q.contains("পাওয়ার মেনু") ->
                accessibilityController.systemNav("power_dialog") to (if (isBn) "পাওয়ার মেনু খুলছি।" else "Opening power menu.")
            q.contains("split screen") || q.contains("স্প্লিট স্ক্রিন") ->
                accessibilityController.systemNav("split_screen") to (if (isBn) "স্প্লিট স্ক্রিন চালু করছি।" else "Toggling split screen.")
            q.contains("torch on") || q.contains("light on") || q.contains("flashlight on") || q.contains("টর্চ জ্বালা") || q.contains("লাইট জ্বালা") || q.contains("টর্চ অন") || q.contains("লাইট অন") || q.contains("ফ্ল্যাশলাইট অন") || q.contains("ফ্ল্যাশ অন") ->
                deviceController.setTorch(true) to (if (isBn) "টর্চ জ্বালিয়ে দিয়েছি।" else "Flashlight turned on.")
            q.contains("torch off") || q.contains("light off") || q.contains("flashlight off") || q.contains("টর্চ বন্ধ") || q.contains("টর্চ নিভা") || q.contains("লাইট বন্ধ") || q.contains("লাইট নিভা") || q.contains("টর্চ অফ") || q.contains("লাইট অফ") || q.contains("ফ্ল্যাশলাইট অফ") || q.contains("ফ্ল্যাশ বন্ধ") ->
                deviceController.setTorch(false) to (if (isBn) "টর্চ বন্ধ করে দিয়েছি।" else "Flashlight turned off.")
            q.contains("volume up") || q.contains("sound up") || q.contains("সাউন্ড বাড়া") || q.contains("সাউন্ড বাড়া") || q.contains("ভলিউম বাড়া") || q.contains("ভলিউম বাড়া") ->
                deviceController.controlVolume("up") to (if (isBn) "সাউন্ড বাড়িয়েছি।" else "Volume increased.")
            q.contains("volume down") || q.contains("sound down") || q.contains("সাউন্ড কমা") || q.contains("ভলিউম কমা") ->
                deviceController.controlVolume("down") to (if (isBn) "সাউন্ড কমিয়েছি।" else "Volume decreased.")
            q.contains("volume max") || q.contains("full volume") || q.contains("সাউন্ড ফুল") || q.contains("ভলিউম ফুল") ->
                deviceController.controlVolume("max") to (if (isBn) "ভলিউম ফুল করে দিয়েছি।" else "Volume set to max.")
            q.contains("brightness up") || q.contains("আলো বাড়া") || q.contains("আলো বাড়া") || q.contains("ব্রাইটনেস বাড়া") || q.contains("ব্রাইটনেস বাড়া") ->
                deviceController.controlBrightness("up") to (if (isBn) "স্ক্রিনের আলো বাড়িয়েছি।" else "Brightness increased.")
            q.contains("brightness down") || q.contains("আলো কমা") || q.contains("ব্রাইটনেস কমা") ->
                deviceController.controlBrightness("down") to (if (isBn) "স্ক্রিনের আলো কমিয়েছি।" else "Brightness decreased.")
            q in listOf("silent", "silent mode", "ফোন সাইলেন্ট", "সাইলেন্ট করো") || q.contains("সাইলেন্ট করো") ->
                deviceController.setRingerMode("silent") to (if (isBn) "ফোন সাইলেন্ট মোডে দিয়েছি।" else "Silent mode enabled.")
            q in listOf("vibrate", "vibrate mode", "ভাইব্রেট করো") || q.contains("ভাইব্রেট করো") ->
                deviceController.setRingerMode("vibrate") to (if (isBn) "ভাইব্রেট মোডে দিয়েছি।" else "Vibrate mode enabled.")
            q in listOf("normal mode", "ring mode", "নরমাল মোড", "সাউন্ড অন") ->
                deviceController.setRingerMode("normal") to (if (isBn) "নরমাল সাউন্ড মোড চালু হয়েছে।" else "Normal ringer restored.")
            q.contains("scroll down") || q.contains("নিচে নামাও") || q.contains("স্ক্রল ডাউন") || q.contains("নিচে যাও") || q.contains("নিচে নামো") || q.contains("একটু নিচে") || q.contains("আরো নিচে") ->
                accessibilityController.scroll("down") to (if (isBn) "নিচে স্ক্রল করেছি।" else "Scrolled down.")
            q.contains("scroll up") || q.contains("উপরে উঠাও") || q.contains("স্ক্রল আপ") || q.contains("উপরে যাও") || q.contains("একটু উপরে") || q.contains("আরো উপরে") ->
                accessibilityController.scroll("up") to (if (isBn) "উপরে স্ক্রল করেছি।" else "Scrolled up.")
            q.contains("swipe up") || q.contains("next reel") || q.contains("next video") || q.contains("পরের ভিডিও") || q.contains("সোয়াইপ আপ") ->
                accessibilityController.swipe("up") to (if (isBn) "পরের ভিডিওতে গেছি।" else "Swiped up.")
            q.contains("swipe down") || q.contains("previous video") || q.contains("আগের ভিডিও") || q.contains("সোয়াইপ ডাউন") ->
                accessibilityController.swipe("down") to (if (isBn) "আগের ভিডিওতে গেছি।" else "Swiped down.")
            q.contains("press enter") || q.contains("press send") || q.contains("পাঠিয়ে দাও") || q.contains("পাঠিয়ে দাও") ->
                accessibilityController.pressEnterOrSend() to (if (isBn) "সেন্ড করেছি।" else "Pressed send.")
            q.contains("install apk") || q.contains("apk install") || q.contains("apk ইন্সটল") || q.contains("apk ইনস্টল") || q.contains("এপিকে ইন্সটল") || q.contains("এপিকে ইনস্টল") -> {
                if (appInForeground) {
                    _systemEvents.tryEmit(SystemEvent.LaunchApkPicker)
                    val reply = if (isBn) "APK ফাইলটি সিলেক্ট করুন, আমি এখনই ইন্সটলার খুলে দিচ্ছি।" else "Select the APK file to open Android Installer."
                    ToolExecutionResult("install_apk", ExecutionStatus.OPENED, reply) to reply
                } else {
                    deviceController.openDownloads() to (if (isBn) "ডাউনলোড ফোল্ডার খুলছি, APK-তে ট্যাপ করে ইন্সটল করুন।" else "Opening Downloads so you can install the APK.")
                }
            }
            q.contains("download") || q.contains("ডাউনলোড") ->
                deviceController.openDownloads() to (if (isBn) "ডাউনলোড ফোল্ডার খুলছি।" else "Opening Downloads.")
            q.contains("night mode") || q.contains("sleep mode") || q.contains("রাতের মোড") || q.contains("স্লিপ মোড") ->
                deviceController.runSmartRoutine("night") to (if (isBn) "রাতের মোড চালু করেছি—ভাইব্রেট, কম আলো ও টর্চ বন্ধ।" else "Night mode activated.")
            q.contains("meeting mode") || q.contains("focus mode") || q.contains("মিটিং মোড") || q.contains("ফোকাস মোড") ->
                deviceController.runSmartRoutine("meeting") to (if (isBn) "মিটিং মোড চালু করেছি—ফোন ভাইব্রেট ও সাউন্ড মিউট।" else "Meeting mode activated.")
            q.contains("outdoor mode") || q.contains("বাইরে যাচ্ছি") || q.contains("আউটডোর মোড") ->
                deviceController.runSmartRoutine("outdoor") to (if (isBn) "আউটডোর মোড চালু করেছি—ফুল আলো ও সাউন্ড বাড়ানো হয়েছে।" else "Outdoor mode activated.")
            q in listOf("play music", "resume music", "গান চালাও", "গান প্লে করো") ->
                deviceController.controlMedia("play") to (if (isBn) "গান চালু করছি।" else "Playing media.")
            q in listOf("pause music", "stop music", "গান থামাও", "গান বন্ধ করো") ->
                deviceController.controlMedia("pause") to (if (isBn) "গান থামিয়েছি।" else "Paused media.")
            q in listOf("next song", "next track", "পরের গান") ->
                deviceController.controlMedia("next") to (if (isBn) "পরের গানে যাচ্ছি।" else "Next track.")
            q in listOf("previous song", "prev song", "আগের গান") ->
                deviceController.controlMedia("previous") to (if (isBn) "আগের গানে যাচ্ছি।" else "Previous track.")
            q.contains("কয়টা বাজে") || q.contains("কয়টা বাজে") || q.contains("সময় কত") || q in listOf("time", "what time is it") -> {
                val nowStr = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                val reply = if (isBn) "এখন সময় $nowStr।" else "It is $nowStr."
                ToolExecutionResult("instant_clock", ExecutionStatus.SUCCESS, reply) to reply
            }
            q.contains("ব্যাটারি কত") || q in listOf("battery", "battery percentage", "battery level") -> {
                val t = deviceController.collectQuickTelemetry(_telemetry.value.installedAppCount)
                val statusText = if (t.isCharging) (if (isBn) "চার্জ হচ্ছে" else "charging") else (if (isBn) "চার্জ হচ্ছে না" else "not charging")
                val reply = if (isBn) "ব্যাটারি এখন ${t.batteryPercent} শতাংশ, $statusText।" else "Battery is at ${t.batteryPercent}%, $statusText."
                ToolExecutionResult("get_battery_status", ExecutionStatus.SUCCESS, reply) to reply
            }
            else -> null
        }
        if (direct != null) return direct

        // 3. Open any installed app OR enter any nested option/file on screen!
        // Handles: "ইউটিউবে ঢুকো", "ফেসবুক ওপেন করো", "সেটিং এর ভিতরে ব্যাটারিতে ঢুকো", "open youtube", "enter display"
        val rawClean = rawText.trim().replace("।", "").replace(".", "").replace(",", "").trim()
        val entrySuffixes = listOf(
            " ওপেন করো", " খুলে দাও", " খোলো", " চালু করো",
            " ঢুকে যাও", " ঢুকে পড়ো", " ঢুকে পড়ো", " ঢুকো", " ঢোকো", " প্রবেশ করো", " যাও"
        )
        val matchedEntrySuffix = entrySuffixes.firstOrNull { q.endsWith(it) }
        val rawOpenTarget = when {
            q.startsWith("open ") && q.split(" ").size <= 4 -> rawClean.substring(5).trim()
            q.startsWith("enter ") && q.split(" ").size <= 4 -> rawClean.substring(6).trim()
            q.startsWith("go to ") && q.split(" ").size <= 5 -> rawClean.substring(6).trim()
            matchedEntrySuffix != null -> rawClean.removeSuffix(matchedEntrySuffix.trim()).trim()
            else -> ""
        }
        val openTarget = cleanBengaliTarget(rawOpenTarget)
        if (openTarget.isNotBlank() && openTarget.split(" ").size <= 4) {
            if (refersToInsideItem && accessibilityConnected.value) {
                val tapRes = accessibilityController.tapControlWithScroll(openTarget)
                if (tapRes.status == ExecutionStatus.SUCCESS) {
                    return tapRes to (if (isBn) "$openTarget-এ ঢুকে দিয়েছি।" else "Opened $openTarget on screen.")
                }
            }
            val appRes = appLauncher.launchApp(openTarget)
            if (appRes.status == ExecutionStatus.OPENED) {
                return appRes to (if (isBn) "$openTarget ওপেন করছি।" else "Opening $openTarget.")
            }
            // If not an app name, tap that exact visible control/row/file inside Settings or ANY active app!
            if (accessibilityConnected.value) {
                val tapRes = accessibilityController.tapControlWithScroll(openTarget)
                if (tapRes.status == ExecutionStatus.SUCCESS) {
                    return tapRes to (if (isBn) "$openTarget-এ ঢুকে দিয়েছি।" else "Opened $openTarget on screen.")
                }
            }
            return appRes to appRes.message
        }

        // 4. Explicit tap/click any on-screen option inside Settings or any app ("tap Battery", "ক্লিক করো", "চাপ দাও")
        val tapSuffixes = listOf(" ট্যাপ করো", " ক্লিক করো", " চাপ দাও", " সিলেক্ট করো")
        val matchedTapSuffix = tapSuffixes.firstOrNull { q.endsWith(it) }
        val rawTapTarget = when {
            q.startsWith("tap ") -> rawClean.substring(4).trim()
            q.startsWith("click ") -> rawClean.substring(6).trim()
            matchedTapSuffix != null -> rawClean.removeSuffix(matchedTapSuffix.trim()).trim()
            else -> ""
        }
        val tapTarget = cleanBengaliTarget(rawTapTarget)
        if (tapTarget.isNotBlank() && tapTarget.split(" ").size <= 4 && accessibilityConnected.value) {
            val tapRes = accessibilityController.tapControlWithScroll(tapTarget)
            return tapRes to (if (tapRes.status == ExecutionStatus.SUCCESS) {
                if (isBn) "$tapTarget-এ ঢুকে দিয়েছি।" else "Tapped $tapTarget."
            } else tapRes.message)
        }

        // 5. Bare single app name spoken directly (e.g. "YouTube", "ক্যামেরা", "ফেসবুক", "WhatsApp")
        val directAppSet = setOf(
            "youtube", "ইউটিউব", "facebook", "ফেসবুক", "whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ",
            "instagram", "ইনস্টাগ্রাম", "tiktok", "টিকটক", "messenger", "মেসেঞ্জার",
            "telegram", "টেলিগ্রাম", "chrome", "ক্রোম", "camera", "ক্যামেরা",
            "gallery", "গ্যালারি", "calculator", "ক্যালকুলেটর", "maps", "ম্যাপস",
            "play store", "প্লে স্টোর"
        )
        if (q in directAppSet) {
            val appRes = appLauncher.launchApp(rawClean)
            if (appRes.status == ExecutionStatus.OPENED) {
                return appRes to (if (isBn) "$rawClean ওপেন করছি।" else "Opening $rawClean.")
            }
        }

        return null
    }

    private fun tryExecuteInstantLocalCommand(rawText: String): Boolean {
        val isBn = containsBengali(rawText)
        val q = rawText.trim().lowercase()
        val likelyInstant = q.contains("setting") || q.contains("সেটিং") || q.contains("torch") ||
            q.contains("টর্চ") || q.contains("লাইট") || q.contains("light ") || q.contains("flashlight") ||
            q.contains("volume") || q.contains("ভলিউম") || q.contains("সাউন্ড") ||
            q.contains("brightness") || q.contains("আলো") || q.contains("ব্রাইটনেস") ||
            q.contains("screenshot") || q.contains("স্ক্রিনশট") || q.contains("lock") || q.contains("লক") ||
            q.contains("scroll") || q.contains("স্ক্রল") || q.contains("নিচে") || q.contains("উপরে") ||
            q.contains("swipe") || q.contains("সোয়াইপ") || q.contains("silent") || q.contains("সাইলেন্ট") ||
            q.contains("vibrate") || q.contains("ভাইব্রেট") || q.contains("download") || q.contains("ডাউনলোড") ||
            q.contains("apk") || q.contains("এপিকে") || q.contains("wifi") || q.contains("ওয়াইফাই") ||
            q.contains("ওয়াইফাই") || q.contains("bluetooth") || q.contains("ব্লুটুথ") ||
            q.contains("hotspot") || q.contains("হটস্পট") || q.contains("ডাটা") || q.contains("ফ্লাইট") ||
            q.contains("লোকেশন") || q.contains("ডার্ক মোড") || q.contains("রিসেন্ট") ||
            q.startsWith("open ") || q.startsWith("enter ") || q.startsWith("go to ") || q.startsWith("close ") || q.startsWith("exit ") ||
            q.startsWith("tap ") || q.startsWith("click ") || q.endsWith(" ওপেন করো") || q.endsWith(" খোলো") || q.endsWith(" খুলো") ||
            q.endsWith(" চালু করো") || q.endsWith(" ঢোকো") || q.endsWith(" ঢুকো") || q.endsWith(" ঢুকে যাও") || q.endsWith(" যাও") ||
            q.endsWith(" ক্লিক করো") || q.endsWith(" ট্যাপ করো") || q.endsWith(" চাপ দাও") ||
            q.contains("বের হয়ে") || q.contains("বের হয়ে") || q.contains("বের হও") || q.contains("বেরোও") ||
            q.contains("হোমে যাও") || q.contains("ব্যাক") || q.contains("পিছনে যাও") || q.contains("পেছনে যাও") || q.contains("ফিরে যাও") ||
            q.contains("back") || q.contains("home") || q.contains("ব্যাটারি কত") || q.contains("কয়টা বাজে") || q.contains("কয়টা বাজে") ||
            q in setOf(
                "youtube", "ইউটিউব", "facebook", "ফেসবুক", "whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ",
                "instagram", "ইনস্টাগ্রাম", "tiktok", "টিকটক", "messenger", "মেসেঞ্জার",
                "telegram", "টেলিগ্রাম", "chrome", "ক্রোম", "camera", "ক্যামেরা",
                "gallery", "গ্যালারি", "calculator", "ক্যালকুলেটর", "maps", "ম্যাপস", "play store", "প্লে স্টোর"
            )
        if (!likelyInstant) return false

        viewModelScope.launch(Dispatchers.Default) {
            // Execute the physical phone control FIRST with zero DB write latency!
            val match = matchPhoneAction(rawText)
            if (match == null) {
                withContext(Dispatchers.Main) {
                    dispatchCommand(rawText, skipInstant = true)
                }
                return@launch
            }
            val (result, spokenReply) = match
            _lastToolTrace.value = listOf(result)
            val displayText = if (result.status == ExecutionStatus.FAILED || result.status == ExecutionStatus.NEEDS_PERMISSION) {
                result.message
            } else {
                spokenReply
            }
            _activeStatusLine.value = ""
            // Persist history in background without delaying phone control or speech!
            viewModelScope.launch(Dispatchers.IO) {
                conversationDao.insert(
                    ConversationMessageEntity(
                        role = "user",
                        text = rawText.trim(),
                        language = if (isBn) "bn" else "en"
                    )
                )
                conversationDao.insert(
                    ConversationMessageEntity(
                        role = "assistant",
                        text = displayText,
                        language = if (isBn) "bn" else "en",
                        toolSummary = result.toolName,
                        executionStatus = result.status.name
                    )
                )
            }
            withContext(Dispatchers.Main.immediate) {
                speakWithPreferredEngine(
                    text = displayText,
                    preferBengali = isBn || containsBengali(displayText),
                    autoListenAfter = _handsFreeActive.value || sessionContinuousActive
                )
            }
        }
        return true
    }

    fun addLoan(person: String, amount: Double, isLent: Boolean, dueDate: String, note: String) {
        viewModelScope.launch {
            loanDao.insert(
                com.example.data.LoanEntity(
                    personName = person,
                    amount = amount,
                    isLent = isLent,
                    dueDateText = dueDate,
                    note = note
                )
            )
        }
    }

    fun toggleLoanSettled(id: Long, settled: Boolean) {
        viewModelScope.launch { loanDao.setSettled(id, settled) }
    }

    fun deleteLoan(id: Long) {
        viewModelScope.launch { loanDao.deleteById(id) }
    }

    fun saveClipboardSnippet(text: String) {
        viewModelScope.launch { clipboardDao.insert(com.example.data.ClipboardEntity(text = text)) }
    }

    fun toggleClipboardPin(id: Long, pinned: Boolean) {
        viewModelScope.launch { clipboardDao.setPinned(id, pinned) }
    }

    fun deleteClipboardSnippet(id: Long) {
        viewModelScope.launch { clipboardDao.deleteById(id) }
    }

    fun clearUnpinnedClipboard() {
        viewModelScope.launch { clipboardDao.clearUnpinned() }
    }

    fun clearNotificationLogs() {
        viewModelScope.launch { notificationLogDao.clearAll() }
    }

    fun scheduleTaskNotification(title: String, message: String, delayMinutes: Long) {
        viewModelScope.launch {
            val uuid = com.example.services.ScheduledTaskWorker.scheduleNotification(
                context = appContext,
                title = title,
                message = message,
                delayMinutes = delayMinutes
            )
            scheduledTaskDao.insert(
                com.example.data.ScheduledTaskEntity(
                    title = title,
                    message = message,
                    triggerAtMillis = System.currentTimeMillis() + delayMinutes * 60_000L,
                    workUuid = uuid.toString()
                )
            )
            _systemEvents.tryEmit(SystemEvent.ShowToast("Task scheduled for $delayMinutes min from now."))
        }
    }

    fun cancelScheduledTask(task: com.example.data.ScheduledTaskEntity) {
        viewModelScope.launch {
            com.example.services.ScheduledTaskWorker.cancelTask(appContext, task.workUuid)
            scheduledTaskDao.markCancelled(task.id)
        }
    }

    fun deleteScheduledTask(id: Long) {
        viewModelScope.launch { scheduledTaskDao.deleteById(id) }
    }

    override fun onCleared() {
        screenShareStreamJob?.cancel()
        ScreenShareService.stop(appContext)
        batteryReceiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        stopAllSpeech()
        geminiLiveClient.release()
        directAudioRecorder.stop()
        voiceService.release()
        ttsManager.release()
        super.onCleared()
    }
}

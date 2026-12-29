package com.example.core

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AccessibilityController
import com.example.accessibility.ScreenUnderstanding
import com.example.ai.GeminiService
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
import com.example.services.BatteryAnnouncerReceiver
import com.example.services.BatteryEvent
import com.example.services.ForegroundAssistantService
import com.example.services.JarvisNotificationListenerService
import com.example.services.LiveWeather
import com.example.services.NotificationDigest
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
import com.example.voice.GeminiTtsPlayer
import com.example.voice.TextToSpeechManager
import com.example.voice.VoiceRecognitionService
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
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
    data class ShowToast(val message: String) : SystemEvent
}

class JarvisCore(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val database = JarvisDatabase.getInstance(appContext)
    private val conversationDao = database.conversationDao()
    private val noteDao = database.noteDao()
    private val reminderDao = database.reminderDao()
    private val expenseDao = database.expenseDao()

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
    val projectBuilder = ProjectBuilderService(appContext)
    val termuxBridge = TermuxBridge(appContext)
    val screenUnderstanding = ScreenUnderstanding(accessibilityController, geminiService)
    val voiceService = VoiceRecognitionService(appContext)
    val ttsManager = TextToSpeechManager(appContext)
    private var batteryReceiver: BatteryAnnouncerReceiver? = null
    private val geminiTtsPlayer = GeminiTtsPlayer()
    private var ttsJob: Job? = null
    private var listenRetryJob: Job? = null
    private val _geminiSpeaking = MutableStateFlow(false)
    private var sessionContinuousActive = false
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

    val accessibilityConnected: StateFlow<Boolean> = accessibilityController.isConnected
    val notificationAccessConnected: StateFlow<Boolean> = JarvisNotificationListenerService.isConnected
    val activeNotifications: StateFlow<List<NotificationDigest>> = JarvisNotificationListenerService.activeDigest
    val foregroundServiceRunning: StateFlow<Boolean> = ForegroundAssistantService.isServiceRunning
    val voiceAmplitude: StateFlow<Float> = voiceService.rmsLevel
    val partialTranscript: StateFlow<String> = voiceService.partialText
    val isSpeaking: StateFlow<Boolean> = combine(ttsManager.isSpeaking, _geminiSpeaking) { local, cloud ->
        local || cloud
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
            ForegroundAssistantService.wakeTriggers.collect { heard ->
                handleBackgroundWakeUtterance(heard)
            }
        }
        viewModelScope.launch {
            JarvisNotificationListenerService.incomingEvents.collect { digest ->
                handleIncomingNotificationAnnouncement(digest)
            }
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

    fun speakTemplate(template: String, level: Int = _telemetry.value.batteryPercent, owner: String = settings.value.ownerName, who: String = "কেউ একজন") {
        val spoken = template
            .replace("{level}", level.toString())
            .replace("{call}", owner.ifBlank { "বস" })
            .replace("{who}", who)
        speakMessageAloud(spoken, "bn")
    }

    fun refreshWeather() {
        viewModelScope.launch {
            val s = settings.value
            val w = WeatherService.fetchCurrentWeather(s.weatherCity, s.weatherLat, s.weatherLon)
            if (w != null) _liveWeather.value = w
        }
    }

    fun selectWeatherCity(city: String, lat: Double, lon: Double) {
        viewModelScope.launch {
            settingsManager.updateWeatherCity(city, lat, lon)
            val w = WeatherService.fetchCurrentWeather(city, lat, lon)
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
        if (_builderBusy.value) return
        viewModelScope.launch {
            _builderBusy.value = true
            _builderError.value = null
            _builderStatus.value = "Starting project generation…"
            val result = projectBuilder.generateProject(prompt, template, projectName) { progress ->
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

    fun readProjectFile(project: SavedProject, relativePath: String): String =
        projectBuilder.readFile(project, relativePath)

    fun isTermuxInstalled(): Boolean = termuxBridge.isTermuxInstalled()

    fun generateTermuxCommand(goal: String) {
        if (goal.isBlank() || _termuxBusy.value) return
        viewModelScope.launch {
            _termuxBusy.value = true
            _termuxStatus.value = "Generating Termux command…"
            val res = termuxBridge.generateCommand(goal)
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
        if (_handsFreeActive.value && _phase.value == AssistantPhase.IDLE && !isSpeaking.value) {
            listenRetryJob?.cancel()
            listenRetryJob = viewModelScope.launch {
                delay(420L)
                if (appInForeground && _handsFreeActive.value && _phase.value == AssistantPhase.IDLE && !isSpeaking.value) {
                    listenNextTurn()
                }
            }
        }
    }

    fun onAppBackgrounded() {
        appInForeground = false
        listenRetryJob?.cancel()
        voiceService.stopListening()
        if (_handsFreeActive.value || settings.value.backgroundListeningEnabled) {
            ForegroundAssistantService.setPaused(false)
        }
    }

    fun handleBackgroundWakeUtterance(heard: String) {
        val cleaned = heard.trim()
        if (cleaned.isEmpty()) return
        val now = System.currentTimeMillis()
        if (cleaned.equals(lastWakeText, ignoreCase = true) && now - lastWakeTimeMs < 2500L) {
            return
        }
        lastWakeText = cleaned
        lastWakeTimeMs = now

        val remaining = stripWakePhrase(cleaned)
        if (remaining.length >= 2) {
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
        geminiTtsPlayer.stop()
        _geminiSpeaking.value = false
        ttsManager.stop()
    }

    fun interruptSpeech() {
        stopAllSpeech()
        if (_phase.value == AssistantPhase.SPEAKING) {
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = ""
        }
        if (_handsFreeActive.value && appInForeground) {
            scheduleNextListen(280L)
        }
    }

    fun toggleHandsFreeOrb() {
        if (_handsFreeActive.value) {
            stopHandsFreeSession()
        } else {
            startHandsFreeSession()
        }
    }

    private fun startHandsFreeSession() {
        if (!permissionManager.hasMicrophone()) {
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.RECORD_AUDIO))
            _activeStatusLine.value = "Grant Microphone permission to speak"
            return
        }
        stopAllSpeech()
        _handsFreeActive.value = true
        sessionContinuousActive = true
        _lastError.value = null

        val s = settings.value
        val localeTag = if (s.languageMode == LanguageMode.ENGLISH) "en-US" else "bn-BD"
        val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
            permissionManager.hasNotifications()
        if (canNotify) {
            ForegroundAssistantService.start(
                context = appContext,
                assistantName = s.assistantName,
                wakeWord = s.wakeWord,
                localeTag = localeTag,
                handsFreeMode = true,
                startPaused = appInForeground
            )
            viewModelScope.launch { settingsManager.setBackgroundListeningEnabled(true) }
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.POST_NOTIFICATIONS))
        }

        if (appInForeground) {
            ForegroundAssistantService.setPaused(true)
            listenNextTurn()
        }
    }

    private fun stopHandsFreeSession() {
        _handsFreeActive.value = false
        sessionContinuousActive = false
        listenRetryJob?.cancel()
        listenRetryJob = null
        stopAllSpeech()
        voiceService.stopListening()
        ForegroundAssistantService.stop(appContext)
        viewModelScope.launch { settingsManager.setBackgroundListeningEnabled(false) }
        _phase.value = AssistantPhase.IDLE
        _activeStatusLine.value = ""
    }

    fun startVoiceCommand() {
        if (!_handsFreeActive.value) {
            startHandsFreeSession()
        } else {
            listenNextTurn()
        }
    }

    private fun scheduleNextListen(delayMs: Long) {
        listenRetryJob?.cancel()
        listenRetryJob = viewModelScope.launch {
            delay(delayMs)
            val shouldContinue = _handsFreeActive.value || sessionContinuousActive
            if (shouldContinue && appInForeground &&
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
        if (!permissionManager.hasMicrophone()) {
            stopHandsFreeSession()
            _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.RECORD_AUDIO))
            return
        }
        if (!appInForeground) {
            ForegroundAssistantService.setPaused(false)
            return
        }
        listenRetryJob?.cancel()
        stopAllSpeech()
        ForegroundAssistantService.setPaused(true)
        _lastError.value = null
        val localeTag = when (settings.value.languageMode) {
            LanguageMode.BENGALI -> "bn-BD"
            LanguageMode.ENGLISH -> "en-US"
            LanguageMode.AUTO -> "bn-BD"
        }
        _phase.value = AssistantPhase.LISTENING
        _activeStatusLine.value = "Listening…"
        voiceService.startListening(
            languageTag = localeTag,
            onFinalResult = { spokenText ->
                _phase.value = AssistantPhase.IDLE
                submitCommand(spokenText)
            },
            onError = { _ -> },
            onErrorCode = { code, message ->
                if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    stopHandsFreeSession()
                    _phase.value = AssistantPhase.ERROR
                    _lastError.value = message
                    _activeStatusLine.value = message
                } else if (_handsFreeActive.value || sessionContinuousActive) {
                    val backoffMs = when (code) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> 1200L
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 1500L
                        SpeechRecognizer.ERROR_AUDIO -> 900L
                        else -> 350L
                    }
                    _phase.value = AssistantPhase.IDLE
                    _activeStatusLine.value = ""
                    scheduleNextListen(backoffMs)
                } else {
                    _phase.value = AssistantPhase.ERROR
                    _lastError.value = message
                    _activeStatusLine.value = message
                }
            }
        )
    }

    fun stopVoiceCommand() {
        stopHandsFreeSession()
    }

    fun speakMessageAloud(text: String, languageHint: String = "bn") {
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
        val text = rawInput.trim()
        val media = _attachedMedia.value
        if (text.isEmpty() && media?.bitmap == null) return

        stopAllSpeech()
        _lastError.value = null
        _lastToolTrace.value = emptyList()

        val displayPrompt = text.ifEmpty { "Please analyze this attached image (${media?.label.orEmpty()})." }
        lastUserPrompt = displayPrompt

        viewModelScope.launch {
            _phase.value = AssistantPhase.THINKING
            _activeStatusLine.value = "Analyzing request with Gemini…"

            conversationDao.insert(
                ConversationMessageEntity(
                    role = "user",
                    text = displayPrompt,
                    language = if (containsBengali(displayPrompt)) "bn" else "en"
                )
            )

            val currentSettings = settings.value
            val (approvedMemories, freshTelemetry, recentDb) = withContext(Dispatchers.IO) {
                Triple(
                    memoryManager.getApprovedSnapshot(),
                    deviceController.collectQuickTelemetry(_telemetry.value.installedAppCount),
                    conversationDao.getRecentMessages(6).reversed().dropLast(1)
                )
            }
            _telemetry.value = freshTelemetry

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
                content(if (msg.role == "user") "user" else "model") { text(compactText) }
            }

            val sysPrompt = taskPlanner.buildSystemPrompt(
                settings = currentSettings,
                memories = approvedMemories,
                telemetry = freshTelemetry,
                accessibilityConnected = accessibilityConnected.value,
                hasContactsPermission = permissionManager.hasContacts(),
                hasCallPermission = permissionManager.hasCallPhone(),
                hasAttachedImage = media?.bitmap != null
            )

            try {
                val plan = geminiService.planCommand(
                    systemPrompt = sysPrompt,
                    recentHistory = historyContents,
                    userInput = displayPrompt,
                    attachedImage = media?.bitmap,
                    thinkHarder = _thinkHarder.value,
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
                    lower.contains("permission denied") ||
                    lower.contains("app check") ||
                    lower.contains("attestation") ||
                    lower.contains("403")
                ) {
                    com.example.ai.getCachedTokenDiagnostic(appContext) { detail ->
                        viewModelScope.launch {
                            val msg = buildString {
                                append(raw)
                                append("\n\nToken check: ")
                                append(detail)
                                append("\n\nSettings → FIREBASE APP CHECK থেকে টোকেনটি Firebase Console (jarvis-ultimate-10f15)-এ মিলিয়ে নিন।")
                            }
                            recordError(msg)
                        }
                    }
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
        val result = screenUnderstanding.analyzeCurrentOrAttached(
            userQuestion = question,
            attachedBitmap = _attachedMedia.value?.bitmap,
            languageMode = settings.value.languageMode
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

    fun toggleForegroundWakeService(enable: Boolean) {
        viewModelScope.launch {
            if (enable) {
                if (!permissionManager.hasMicrophone()) {
                    _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.RECORD_AUDIO))
                    return@launch
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !permissionManager.hasNotifications()) {
                    _systemEvents.tryEmit(SystemEvent.RequestRuntimePermission(android.Manifest.permission.POST_NOTIFICATIONS))
                    return@launch
                }
                val s = settings.value
                val localeTag = if (s.languageMode == LanguageMode.ENGLISH) "en-US" else "bn-BD"
                ForegroundAssistantService.start(
                    context = appContext,
                    assistantName = s.assistantName,
                    wakeWord = s.wakeWord,
                    localeTag = localeTag,
                    handsFreeMode = _handsFreeActive.value,
                    startPaused = appInForeground && _handsFreeActive.value
                )
                settingsManager.setBackgroundListeningEnabled(true)
                _systemEvents.tryEmit(SystemEvent.ShowToast("Background listening enabled"))
            } else {
                _handsFreeActive.value = false
                sessionContinuousActive = false
                ForegroundAssistantService.stop(appContext)
                settingsManager.setBackgroundListeningEnabled(false)
                _systemEvents.tryEmit(SystemEvent.ShowToast("Background listening stopped"))
            }
            refreshSystemSnapshot()
        }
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
        val s = settings.value
        val sample = if (s.languageMode == LanguageMode.BENGALI || s.voiceStyle.preferFemale) {
            "নমস্কার! আমি ${s.assistantName}, আপনার ব্যক্তিগত সহকারী। বলুন, আমি আপনাকে কীভাবে সাহায্য করতে পারি?"
        } else {
            "Systems online. I am ${s.assistantName}, ready for your command."
        }
        val preferBn = s.languageMode == LanguageMode.BENGALI || s.voiceStyle.preferFemale
        speakWithPreferredEngine(
            text = sample,
            preferBengali = preferBn,
            autoListenAfter = false
        )
    }

    private fun speakIfEnabled(text: String, languageHint: String, autoListenAfter: Boolean) {
        val s = settings.value
        if (!s.autoSpeakResponses) {
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = ""
            if (autoListenAfter && (_handsFreeActive.value || sessionContinuousActive)) {
                scheduleNextListen(260L)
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
        val s = settings.value
        stopAllSpeech()
        _phase.value = AssistantPhase.SPEAKING
        _activeStatusLine.value = ""

        val onDone: () -> Unit = {
            _geminiSpeaking.value = false
            _phase.value = AssistantPhase.IDLE
            _activeStatusLine.value = ""
            if (autoListenAfter && (_handsFreeActive.value || sessionContinuousActive)) {
                scheduleNextListen(320L)
            }
        }

        val geminiVoice = s.voiceStyle.geminiVoiceName
        if (geminiVoice.isNotBlank()) {
            val langCode = if (preferBengali) "bn-BD" else "en-US"
            _geminiSpeaking.value = true
            ttsJob = viewModelScope.launch {
                val played = geminiTtsPlayer.synthesizeAndPlay(
                    text = text,
                    voiceName = geminiVoice,
                    languageCode = langCode,
                    onStart = { _geminiSpeaking.value = true },
                    onComplete = { onDone() }
                )
                if (!played) {
                    _geminiSpeaking.value = false
                    ttsManager.speak(
                        text = text,
                        rate = s.ttsRate,
                        pitch = s.ttsPitch,
                        preferBengali = preferBengali,
                        preferFemale = s.voiceStyle.preferFemale,
                        preferredVoiceName = s.preferredVoiceName,
                        onDone = onDone
                    )
                }
            }
        } else {
            ttsManager.speak(
                text = text,
                rate = s.ttsRate,
                pitch = s.ttsPitch,
                preferBengali = preferBengali,
                preferFemale = s.voiceStyle.preferFemale,
                preferredVoiceName = s.preferredVoiceName,
                onDone = onDone
            )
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

    override fun onCleared() {
        batteryReceiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        stopAllSpeech()
        voiceService.release()
        ttsManager.release()
        super.onCleared()
    }
}

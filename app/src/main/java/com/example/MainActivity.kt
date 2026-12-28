package com.example

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.core.JarvisCore
import com.example.core.SystemEvent
import com.example.services.ForegroundAssistantService
import com.example.tools.AssistantPhase
import com.example.tools.AttachedMedia
import com.example.ui.CoreScreen
import com.example.ui.HistoryScreen
import com.example.ui.JarvisConfirmationDialog
import com.example.ui.SettingsScreen
import com.example.ui.ToolsScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JarvisUltimateTheme

enum class JarvisTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CORE("Core", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    HISTORY("History", Icons.Rounded.History, Icons.Outlined.History),
    TOOLS("Controls", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {

    private val jarvisCore: JarvisCore by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val wokeFromService = intent?.getStringExtra(ForegroundAssistantService.EXTRA_WAKE_TRIGGERED)
        if (!wokeFromService.isNullOrBlank()) {
            intent.removeExtra(ForegroundAssistantService.EXTRA_WAKE_TRIGGERED)
            jarvisCore.handleBackgroundWakeUtterance(wokeFromService)
        }

        setContent {
            JarvisUltimateTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    JarvisApp(jarvisCore = jarvisCore)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val wokeFromService = intent.getStringExtra(ForegroundAssistantService.EXTRA_WAKE_TRIGGERED)
        if (!wokeFromService.isNullOrBlank()) {
            intent.removeExtra(ForegroundAssistantService.EXTRA_WAKE_TRIGGERED)
            jarvisCore.handleBackgroundWakeUtterance(wokeFromService)
        }
    }

    override fun onStart() {
        super.onStart()
        jarvisCore.onAppForegrounded()
    }

    override fun onStop() {
        jarvisCore.onAppBackgrounded()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        jarvisCore.refreshSystemSnapshot()
    }
}

@Composable
private fun JarvisApp(jarvisCore: JarvisCore) {
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(JarvisTab.CORE) }

    if (currentTab != JarvisTab.CORE) {
        BackHandler { currentTab = JarvisTab.CORE }
    }

    val settings by jarvisCore.settings.collectAsStateWithLifecycle()
    val phase by jarvisCore.phase.collectAsStateWithLifecycle()
    val statusLine by jarvisCore.activeStatusLine.collectAsStateWithLifecycle()
    val partialTranscript by jarvisCore.partialTranscript.collectAsStateWithLifecycle()
    val amplitude by jarvisCore.voiceAmplitude.collectAsStateWithLifecycle()
    val isSpeaking by jarvisCore.isSpeaking.collectAsStateWithLifecycle()
    val errorText by jarvisCore.lastError.collectAsStateWithLifecycle()
    val telemetry by jarvisCore.telemetry.collectAsStateWithLifecycle()
    val accessibilityConnected by jarvisCore.accessibilityConnected.collectAsStateWithLifecycle()
    val notificationAccessConnected by jarvisCore.notificationAccessConnected.collectAsStateWithLifecycle()
    val activeNotifications by jarvisCore.activeNotifications.collectAsStateWithLifecycle()
    val foregroundServiceRunning by jarvisCore.foregroundServiceRunning.collectAsStateWithLifecycle()
    val bengaliVoiceAvailable by jarvisCore.bengaliVoiceAvailable.collectAsStateWithLifecycle()
    val availableVoices by jarvisCore.availableVoices.collectAsStateWithLifecycle()
    val activeVoiceLabel by jarvisCore.activeVoiceLabel.collectAsStateWithLifecycle()
    val messages by jarvisCore.messages.collectAsStateWithLifecycle()
    val memories by jarvisCore.memories.collectAsStateWithLifecycle()
    val notes by jarvisCore.notes.collectAsStateWithLifecycle()
    val lastToolTrace by jarvisCore.lastToolTrace.collectAsStateWithLifecycle()
    val pendingConfirmation by jarvisCore.pendingConfirmation.collectAsStateWithLifecycle()
    val pendingMemory by jarvisCore.pendingMemorySuggestion.collectAsStateWithLifecycle()
    val attachedMedia by jarvisCore.attachedMedia.collectAsStateWithLifecycle()
    val installedApps by jarvisCore.installedApps.collectAsStateWithLifecycle()
    val permissionStatuses by jarvisCore.permissionStatuses.collectAsStateWithLifecycle()
    val contactResults by jarvisCore.contactSearchResults.collectAsStateWithLifecycle()
    val draftInput by jarvisCore.draftInput.collectAsStateWithLifecycle()
    val handsFreeActive by jarvisCore.handsFreeActive.collectAsStateWithLifecycle()
    val thinkHarder by jarvisCore.thinkHarder.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        jarvisCore.refreshSystemSnapshot()
        if (!granted) {
            Toast.makeText(context, "Permission denied. You can enable it anytime in Settings.", Toast.LENGTH_SHORT).show()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    if (bitmap != null) {
                        val name = resolveDisplayName(context, uri) ?: "Selected Photo"
                        jarvisCore.setAttachedMedia(
                            AttachedMedia(
                                label = name,
                                mimeType = "image/*",
                                bitmap = bitmap,
                                uriString = uri.toString()
                            )
                        )
                    }
                }
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = resolveDisplayName(context, uri) ?: "Selected Document"
            jarvisCore.setAttachedMedia(
                AttachedMedia(
                    label = name,
                    mimeType = context.contentResolver.getType(uri) ?: "application/pdf",
                    uriString = uri.toString()
                )
            )
            // Offer to open selected PDF/document immediately in system viewer
            runCatching {
                val viewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, context.contentResolver.getType(uri) ?: "application/pdf")
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(viewIntent)
            }.onFailure {
                Toast.makeText(context, "Attached $name (no viewer installed to open directly).", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        jarvisCore.systemEvents.collect { event ->
            when (event) {
                is SystemEvent.RequestRuntimePermission -> permissionLauncher.launch(event.permission)
                SystemEvent.LaunchPhotoPicker -> photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
                is SystemEvent.LaunchDocumentPicker -> docPickerLauncher.launch(arrayOf(event.mimeType, "*/*"))
                is SystemEvent.ShowToast -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        if (useNavRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    JarvisTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = ElectricCyan,
                                selectedTextColor = ElectricCyan,
                                indicatorColor = ElectricCyan.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                        )
                    }
                }
                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { inner ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(inner)
                            .widthIn(max = 760.dp),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        TabContent(
                            tab = currentTab,
                            jarvisCore = jarvisCore,
                            settings = settings,
                            phase = phase,
                            statusLine = statusLine,
                            partialTranscript = partialTranscript,
                            amplitude = amplitude,
                            isSpeaking = isSpeaking,
                            errorText = errorText,
                            telemetry = telemetry,
                            accessibilityConnected = accessibilityConnected,
                            notificationAccessConnected = notificationAccessConnected,
                            activeNotifications = activeNotifications,
                            foregroundServiceRunning = foregroundServiceRunning,
                            bengaliVoiceAvailable = bengaliVoiceAvailable,
                            availableVoices = availableVoices,
                            activeVoiceLabel = activeVoiceLabel,
                            messages = messages,
                            memories = memories,
                            notes = notes,
                            lastToolTrace = lastToolTrace,
                            pendingMemory = pendingMemory,
                            attachedMedia = attachedMedia,
                            installedApps = installedApps,
                            permissionStatuses = permissionStatuses,
                            contactResults = contactResults,
                            draftInput = draftInput,
                            handsFreeActive = handsFreeActive,
                            thinkHarder = thinkHarder,
                            onEditFromHistory = { text ->
                                jarvisCore.requestEditMessage(text)
                                currentTab = JarvisTab.CORE
                            },
                            onLaunchPhotoPicker = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onLaunchDocPicker = {
                                docPickerLauncher.launch(arrayOf("application/pdf", "text/plain", "*/*"))
                            },
                            onRequestPermission = { item ->
                                when {
                                    item.id == "accessibility" -> jarvisCore.accessibilityController.openAccessibilitySettings()
                                    item.id == "notif_listener" -> jarvisCore.deviceController.openSettingsScreen("notifications")
                                    item.runtimePermission != null -> permissionLauncher.launch(item.runtimePermission)
                                }
                            }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        JarvisTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TabContent(
                        tab = currentTab,
                        jarvisCore = jarvisCore,
                        settings = settings,
                        phase = phase,
                        statusLine = statusLine,
                        partialTranscript = partialTranscript,
                        amplitude = amplitude,
                        isSpeaking = isSpeaking,
                        errorText = errorText,
                        telemetry = telemetry,
                        accessibilityConnected = accessibilityConnected,
                        notificationAccessConnected = notificationAccessConnected,
                        activeNotifications = activeNotifications,
                        foregroundServiceRunning = foregroundServiceRunning,
                        bengaliVoiceAvailable = bengaliVoiceAvailable,
                        availableVoices = availableVoices,
                        activeVoiceLabel = activeVoiceLabel,
                        messages = messages,
                        memories = memories,
                        notes = notes,
                        lastToolTrace = lastToolTrace,
                        pendingMemory = pendingMemory,
                        attachedMedia = attachedMedia,
                        installedApps = installedApps,
                        permissionStatuses = permissionStatuses,
                        contactResults = contactResults,
                        draftInput = draftInput,
                        handsFreeActive = handsFreeActive,
                        thinkHarder = thinkHarder,
                        onEditFromHistory = { text ->
                            jarvisCore.requestEditMessage(text)
                            currentTab = JarvisTab.CORE
                        },
                        onLaunchPhotoPicker = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onLaunchDocPicker = {
                            docPickerLauncher.launch(arrayOf("application/pdf", "text/plain", "*/*"))
                        },
                        onRequestPermission = { item ->
                            when {
                                item.id == "accessibility" -> jarvisCore.accessibilityController.openAccessibilitySettings()
                                item.id == "notif_listener" -> jarvisCore.deviceController.openSettingsScreen("notifications")
                                item.runtimePermission != null -> permissionLauncher.launch(item.runtimePermission)
                            }
                        }
                    )
                }
            }
        }
    }

    pendingConfirmation?.let { confirm ->
        JarvisConfirmationDialog(
            confirmation = confirm,
            onApprove = { chosen -> jarvisCore.approvePendingConfirmation(chosen) },
            onCancel = { jarvisCore.cancelPendingConfirmation() }
        )
    }
}

@Composable
private fun TabContent(
    tab: JarvisTab,
    jarvisCore: JarvisCore,
    settings: com.example.data.AssistantSettings,
    phase: AssistantPhase,
    statusLine: String,
    partialTranscript: String,
    amplitude: Float,
    isSpeaking: Boolean,
    errorText: String?,
    telemetry: com.example.tools.DeviceTelemetry,
    accessibilityConnected: Boolean,
    notificationAccessConnected: Boolean,
    activeNotifications: List<com.example.services.NotificationDigest>,
    foregroundServiceRunning: Boolean,
    bengaliVoiceAvailable: Boolean,
    availableVoices: List<com.example.voice.VoiceInfo>,
    activeVoiceLabel: String,
    messages: List<com.example.data.ConversationMessageEntity>,
    memories: List<com.example.data.MemoryEntity>,
    notes: List<com.example.data.NoteEntity>,
    lastToolTrace: List<com.example.tools.ToolExecutionResult>,
    pendingMemory: com.example.tools.MemorySuggestion?,
    attachedMedia: AttachedMedia?,
    installedApps: List<com.example.tools.InstalledAppInfo>,
    permissionStatuses: List<com.example.core.PermissionStatusItem>,
    contactResults: List<com.example.tools.ContactCandidate>,
    draftInput: String?,
    handsFreeActive: Boolean,
    thinkHarder: Boolean,
    onEditFromHistory: (String) -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onLaunchDocPicker: () -> Unit,
    onRequestPermission: (com.example.core.PermissionStatusItem) -> Unit
) {
    when (tab) {
        JarvisTab.CORE -> CoreScreen(
            settings = settings,
            phase = phase,
            statusLine = statusLine,
            partialTranscript = partialTranscript,
            amplitude = amplitude,
            isSpeaking = isSpeaking,
            errorText = errorText,
            telemetry = telemetry,
            accessibilityConnected = accessibilityConnected,
            foregroundServiceRunning = foregroundServiceRunning,
            messages = messages,
            lastToolTrace = lastToolTrace,
            pendingMemory = pendingMemory,
            attachedMedia = attachedMedia,
            handsFreeActive = handsFreeActive,
            thinkHarder = thinkHarder,
            draftInput = draftInput,
            onConsumeDraft = { jarvisCore.consumeDraftInput() },
            onEditMessage = { jarvisCore.requestEditMessage(it) },
            onToggleBgMic = { jarvisCore.toggleForegroundWakeService(!foregroundServiceRunning) },
            onToggleThinkHarder = { jarvisCore.toggleThinkHarder() },
            onSpeakMessage = { text, lang -> jarvisCore.speakMessageAloud(text, lang) },
            onRegenerateMessage = { prompt -> jarvisCore.regenerateLastResponse(prompt) },
            onOrbClick = { jarvisCore.toggleHandsFreeOrb() },
            onStopSpeech = { jarvisCore.interruptSpeech() },
            onSubmitCommand = { jarvisCore.submitCommand(it) },
            onInspectScreen = { jarvisCore.inspectScreenNow() },
            onLaunchPhotoPicker = onLaunchPhotoPicker,
            onLaunchDocPicker = onLaunchDocPicker,
            onClearAttachment = { jarvisCore.setAttachedMedia(null) },
            onQuickTool = { tool, params -> jarvisCore.runDirectQuickTool(tool, params) },
            onApproveMemory = { jarvisCore.approveMemorySuggestion() },
            onDismissMemory = { jarvisCore.dismissMemorySuggestion() },
            onDismissError = { jarvisCore.clearError() }
        )

        JarvisTab.HISTORY -> HistoryScreen(
            messages = messages,
            memories = memories,
            notes = notes,
            onClearHistory = { jarvisCore.clearHistory() },
            onAddMemory = { cat, body -> jarvisCore.addManualMemory(cat, body) },
            onDeleteMemory = { jarvisCore.deleteMemory(it) },
            onClearMemories = { jarvisCore.clearAllMemories() },
            onAddNote = { title, body -> jarvisCore.addNote(title, body) },
            onDeleteNote = { jarvisCore.deleteNote(it) },
            onEditMessage = onEditFromHistory,
            onSpeakMessage = { text, lang -> jarvisCore.speakMessageAloud(text, lang) }
        )

        JarvisTab.TOOLS -> ToolsScreen(
            telemetry = telemetry,
            installedApps = installedApps,
            registeredTools = jarvisCore.toolRegistry.getAllTools(),
            contacts = contactResults,
            notifications = activeNotifications,
            accessibilityConnected = accessibilityConnected,
            notificationAccessConnected = notificationAccessConnected,
            onRefresh = { jarvisCore.refreshSystemSnapshot() },
            onQuickTool = { tool, params -> jarvisCore.runDirectQuickTool(tool, params) },
            onSearchContacts = { jarvisCore.searchContactsInDashboard(it) },
            onLaunchApp = { pkg -> jarvisCore.runDirectQuickTool("open_app", mapOf("app_name" to pkg)) }
        )

        JarvisTab.SETTINGS -> SettingsScreen(
            settings = settings,
            permissionStatuses = permissionStatuses,
            foregroundServiceRunning = foregroundServiceRunning,
            bengaliVoiceAvailable = bengaliVoiceAvailable,
            availableVoices = availableVoices,
            activeVoiceLabel = activeVoiceLabel,
            onUpdateName = { jarvisCore.updateAssistantName(it) },
            onUpdateWakeWord = { jarvisCore.updateWakeWord(it) },
            onUpdateLanguage = { jarvisCore.updateLanguageMode(it) },
            onUpdateVoiceStyle = { jarvisCore.updateVoiceStyle(it) },
            onUpdatePreferredVoice = { jarvisCore.updatePreferredVoice(it) },
            onUpdateListeningMode = { jarvisCore.updateListeningMode(it) },
            onUpdatePersonality = { jarvisCore.updatePersonality(it) },
            onUpdateRate = { jarvisCore.updateTtsRate(it) },
            onUpdatePitch = { jarvisCore.updateTtsPitch(it) },
            onToggleAutoSpeak = { jarvisCore.setAutoSpeak(it) },
            onToggleConfirmSensitive = { jarvisCore.setConfirmSensitive(it) },
            onToggleForegroundService = { jarvisCore.toggleForegroundWakeService(it) },
            onTestVoice = { jarvisCore.testAssistantVoice() },
            onRequestPermission = onRequestPermission,
            onOpenSettingsSection = { section ->
                jarvisCore.runDirectQuickTool("open_settings", mapOf("section" to section))
            },
            onClearAllMemories = { jarvisCore.clearAllMemories() }
        )
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

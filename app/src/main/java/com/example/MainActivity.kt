package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.JarvisCore
import com.example.core.SystemEvent
import com.example.data.VoiceProviderMode
import com.example.services.ForegroundAssistantService
import com.example.tools.AttachedMedia
import com.example.ui.AiEngineScreen
import com.example.ui.ApiConfigScreen
import com.example.ui.AutomationScreen
import com.example.ui.BatteryAnnouncerScreen
import com.example.ui.BuilderScreen
import com.example.ui.CameraVisionScreen
import com.example.ui.CharacterCustomizationScreen
import com.example.ui.CharacterShowcaseScreen
import com.example.ui.ChooseCharacterDialog
import com.example.ui.CompanionHomeScreen
import com.example.ui.CoreScreen
import com.example.ui.LocalAppStrings
import com.example.ui.appStringsFor
import com.example.ui.GitHubScreen
import com.example.ui.HistoryScreen
import com.example.ui.InfoPolicyScreen
import com.example.ui.JarvisConfirmationDialog
import com.example.ui.LanguageScreen
import com.example.ui.MessExpensesScreen
import com.example.ui.MessagesCallsScreen
import com.example.ui.MissingApiKeyWarningDialog
import com.example.ui.OnboardingScreen
import com.example.ui.PermissionsHubScreen
import com.example.ui.PreferencesScreen
import com.example.ui.ProfileScreen
import com.example.ui.RemindersScreen
import com.example.ui.SavedPeopleScreen
import com.example.ui.SelectModelDialog
import com.example.ui.SelectVoiceDialog
import com.example.ui.SettingsHubScreen
import com.example.ui.SettingsScreen
import com.example.ui.SplashScreen
import com.example.ui.TaspiyaDrawerContent
import com.example.ui.TaspiyaScreen
import com.example.ui.ThemesScreen
import com.example.ui.ToolsScreen
import com.example.ui.VoiceAssistantScreen
import com.example.ui.VoicePackScreen
import com.example.ui.FeatureDirectoryScreen
import com.example.ui.MessageAndSchedulerHubScreen
import com.example.ui.QrAndDocStudioScreen
import com.example.ui.SecuritySuiteScreen
import com.example.ui.StartupPermissionSetupScreen
import com.example.ui.UtilitiesHubScreen
import com.example.ui.resolveLivePose
import com.example.ui.theme.JarvisUltimateTheme
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private val jarvisCore: JarvisCore by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        val wokeFromService = intent?.getStringExtra(ForegroundAssistantService.EXTRA_WAKE_TRIGGERED)
        if (!wokeFromService.isNullOrBlank()) {
            intent.removeExtra(ForegroundAssistantService.EXTRA_WAKE_TRIGGERED)
            jarvisCore.handleBackgroundWakeUtterance(wokeFromService)
        }

        setContent {
            val settings by jarvisCore.settings.collectAsStateWithLifecycle()
            val accessibilityConnected by jarvisCore.accessibilityConnected.collectAsStateWithLifecycle()
            val notificationAccessConnected by jarvisCore.notificationAccessConnected.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(true) }
            JarvisUltimateTheme(
                themeId = settings.themeId,
                appearanceMode = settings.appearanceMode
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when {
                        showSplash -> SplashScreen(onFinished = { showSplash = false })
                        !settings.onboardingCompleted -> OnboardingScreen(
                            onComplete = { jarvisCore.completeOnboarding() },
                            onSetupPermissions = {
                                jarvisCore.completeOnboarding()
                                jarvisCore.reopenPermissionsSetup()
                            }
                        )
                        !settings.permissionsSetupCompleted -> StartupPermissionSetupScreen(
                            assistantName = settings.assistantName,
                            accessibilityConnected = accessibilityConnected,
                            notificationAccessConnected = notificationAccessConnected,
                            onRefreshSystemState = { jarvisCore.refreshSystemSnapshot() },
                            onSpeakIntro = { text, langCode -> jarvisCore.speakMessageAloud(text, langCode) },
                            onFinish = { jarvisCore.completePermissionsSetup() }
                        )
                        else -> TaspiyaApp(jarvisCore = jarvisCore)
                    }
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
private fun TaspiyaApp(jarvisCore: JarvisCore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var currentScreen by rememberSaveable { mutableStateOf(TaspiyaScreen.HOME) }
    var utilityInitialTab by rememberSaveable { mutableStateOf(0) }
    var msgSchedulerInitialTab by rememberSaveable { mutableStateOf(0) }
    var pickingProfilePhoto by rememberSaveable { mutableStateOf(false) }
    var pickingZipForApk by rememberSaveable { mutableStateOf(false) }
    var pickingApkToInstall by rememberSaveable { mutableStateOf(false) }
    var showSelectVoiceDialog by rememberSaveable { mutableStateOf(false) }
    var showSelectModelDialog by rememberSaveable { mutableStateOf(false) }
    var showChooseCharacterDialog by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = drawerState.isOpen || currentScreen != TaspiyaScreen.HOME) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            currentScreen = TaspiyaScreen.HOME
        }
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
    val overlayRunning by jarvisCore.overlayRunning.collectAsStateWithLifecycle()
    val screenSharing by jarvisCore.screenSharing.collectAsStateWithLifecycle()
    val bengaliVoiceAvailable by jarvisCore.bengaliVoiceAvailable.collectAsStateWithLifecycle()
    val availableVoices by jarvisCore.availableVoices.collectAsStateWithLifecycle()
    val activeVoiceLabel by jarvisCore.activeVoiceLabel.collectAsStateWithLifecycle()
    val messages by jarvisCore.messages.collectAsStateWithLifecycle()
    val memories by jarvisCore.memories.collectAsStateWithLifecycle()
    val notes by jarvisCore.notes.collectAsStateWithLifecycle()
    val reminders by jarvisCore.reminders.collectAsStateWithLifecycle()
    val expenses by jarvisCore.expenses.collectAsStateWithLifecycle()
    val loans by jarvisCore.loans.collectAsStateWithLifecycle()
    val clipboardItems by jarvisCore.clipboardItems.collectAsStateWithLifecycle()
    val notificationLogs by jarvisCore.notificationLogs.collectAsStateWithLifecycle()
    val scheduledTasks by jarvisCore.scheduledTasks.collectAsStateWithLifecycle()
    val liveWeather by jarvisCore.liveWeather.collectAsStateWithLifecycle()
    val savedProjects by jarvisCore.savedProjects.collectAsStateWithLifecycle()
    val builderBusy by jarvisCore.builderBusy.collectAsStateWithLifecycle()
    val builderStatus by jarvisCore.builderStatus.collectAsStateWithLifecycle()
    val builderError by jarvisCore.builderError.collectAsStateWithLifecycle()
    val termuxPlan by jarvisCore.termuxPlan.collectAsStateWithLifecycle()
    val termuxBusy by jarvisCore.termuxBusy.collectAsStateWithLifecycle()
    val termuxStatus by jarvisCore.termuxStatus.collectAsStateWithLifecycle()
    val githubRepos by jarvisCore.githubRepos.collectAsStateWithLifecycle()
    val githubRuns by jarvisCore.githubRuns.collectAsStateWithLifecycle()
    val githubBusy by jarvisCore.githubBusy.collectAsStateWithLifecycle()
    val githubStatus by jarvisCore.githubStatus.collectAsStateWithLifecycle()
    val githubError by jarvisCore.githubError.collectAsStateWithLifecycle()
    val visionBusy by jarvisCore.visionBusy.collectAsStateWithLifecycle()
    val visionResult by jarvisCore.visionResult.collectAsStateWithLifecycle()
    val visionError by jarvisCore.visionError.collectAsStateWithLifecycle()
    val apiTestStatus by jarvisCore.apiTestStatus.collectAsStateWithLifecycle()
    val apiTestError by jarvisCore.apiTestError.collectAsStateWithLifecycle()
    val apiKeyTesting by jarvisCore.apiKeyTesting.collectAsStateWithLifecycle()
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
    val savedPeople by jarvisCore.savedPeople.collectAsStateWithLifecycle()
    val missingApiKeyWarning by jarvisCore.missingApiKeyWarning.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        jarvisCore.refreshSystemSnapshot()
        if (!granted) {
            Toast.makeText(context, "Permission denied. You can enable it anytime in Permissions.", Toast.LENGTH_SHORT).show()
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            jarvisCore.startScreenShare(result.resultCode, data)
        } else {
            Toast.makeText(context, "স্ক্রিন শেয়ার বাতিল করা হয়েছে।", Toast.LENGTH_SHORT).show()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val forProfile = pickingProfilePhoto
        pickingProfilePhoto = false
        if (uri != null) {
            if (forProfile) {
                runCatching {
                    val dest = File(context.filesDir, "profile_avatar.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    jarvisCore.updateProfilePhotoPath(dest.absolutePath)
                    Toast.makeText(context, "Profile photo updated!", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Could not save profile photo.", Toast.LENGTH_SHORT).show()
                }
            } else {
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
                            currentScreen = TaspiyaScreen.CHAT
                        }
                    }
                }
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val forZipBuild = pickingZipForApk
        val forApkInstall = pickingApkToInstall
        pickingZipForApk = false
        pickingApkToInstall = false
        if (uri != null) {
            val name = resolveDisplayName(context, uri) ?: when {
                forApkInstall -> "app.apk"
                forZipBuild -> "project.zip"
                else -> "Selected Document"
            }
            when {
                forApkInstall -> jarvisCore.installApkFromUri(uri, name)
                forZipBuild -> jarvisCore.importZipProject(uri, name)
                else -> {
                    jarvisCore.setAttachedMedia(
                        AttachedMedia(
                            label = name,
                            mimeType = context.contentResolver.getType(uri) ?: "application/pdf",
                            uriString = uri.toString()
                        )
                    )
                    runCatching {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, context.contentResolver.getType(uri) ?: "application/pdf")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(viewIntent)
                    }.onFailure {
                        Toast.makeText(context, "Attached $name (no viewer installed to open directly).", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        jarvisCore.systemEvents.collect { event ->
            when (event) {
                is SystemEvent.RequestRuntimePermission -> permissionLauncher.launch(event.permission)
                SystemEvent.LaunchPhotoPicker -> {
                    pickingProfilePhoto = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                is SystemEvent.LaunchDocumentPicker -> docPickerLauncher.launch(arrayOf(event.mimeType, "*/*"))
                SystemEvent.LaunchApkPicker -> {
                    pickingApkToInstall = true
                    pickingZipForApk = false
                    docPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                }
                is SystemEvent.ShowToast -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handlePermissionClick: (com.example.core.PermissionStatusItem) -> Unit = { item ->
        when {
            item.id == "accessibility" -> jarvisCore.accessibilityController.openAccessibilitySettings()
            item.id == "notif_listener" -> jarvisCore.deviceController.openSettingsScreen("notifications")
            item.runtimePermission != null -> permissionLauncher.launch(item.runtimePermission)
        }
    }

    val openCameraVision = {
        currentScreen = TaspiyaScreen.CAMERA_VISION
    }

    val appStrings = appStringsFor(settings.languageMode)
    CompositionLocalProvider(LocalAppStrings provides appStrings) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            TaspiyaDrawerContent(
                settings = settings,
                currentScreen = currentScreen,
                overlayRunning = overlayRunning,
                onToggleOverlay = {
                    jarvisCore.toggleOverlayBubble(!overlayRunning)
                    scope.launch { drawerState.close() }
                },
                onNavigate = { target ->
                    currentScreen = target
                    scope.launch { drawerState.close() }
                },
                onOpenSelectVoice = {
                    scope.launch { drawerState.close() }
                    showSelectVoiceDialog = true
                },
                onOpenSelectModel = {
                    scope.launch { drawerState.close() }
                    showSelectModelDialog = true
                },
                onOpenChooseCharacter = {
                    scope.launch { drawerState.close() }
                    showChooseCharacterDialog = true
                },
                onOpenCamera = {
                    scope.launch { drawerState.close() }
                    pickingProfilePhoto = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .then(
                    if (currentScreen != TaspiyaScreen.HOME) {
                        Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    } else {
                        Modifier
                    }
                )
                .imePadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            when (currentScreen) {
                TaspiyaScreen.HOME -> CompanionHomeScreen(
                    settings = settings,
                    phase = phase,
                    handsFreeActive = handsFreeActive,
                    partialTranscript = partialTranscript,
                    liveWeather = liveWeather,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenChat = { currentScreen = TaspiyaScreen.CHAT },
                    onOpenBuilder = { currentScreen = TaspiyaScreen.FEATURE_HUB },
                    onOpenCamera = openCameraVision,
                    onToggleMic = { jarvisCore.toggleHandsFreeOrb() },
                    onSelectCity = { preset -> jarvisCore.selectWeatherCity(preset) },
                    screenSharing = screenSharing,
                    onRequestStartScreenShare = {
                        if (jarvisCore.requireGeminiApiKey()) {
                            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                            if (mgr != null) {
                                screenShareLauncher.launch(mgr.createScreenCaptureIntent())
                            } else {
                                Toast.makeText(context, "এই ডিভাইসে স্ক্রিন শেয়ার সাপোর্ট নেই।", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onStopScreenShare = { jarvisCore.stopScreenShare() }
                )

                TaspiyaScreen.FEATURE_HUB -> FeatureDirectoryScreen(
                    onNavigate = { target -> currentScreen = target },
                    onOpenUtilityTab = { tab ->
                        utilityInitialTab = tab
                        currentScreen = TaspiyaScreen.UTILITIES_HUB
                    },
                    onOpenMsgSchedulerTab = { tab ->
                        msgSchedulerInitialTab = tab
                        currentScreen = TaspiyaScreen.MSG_SCHEDULER_HUB
                    },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.SECURITY_LAB -> SecuritySuiteScreen(
                    accessibilityConnected = accessibilityConnected,
                    notificationAccessConnected = notificationAccessConnected,
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.QR_STUDIO -> QrAndDocStudioScreen(
                    onSendToVisionOcr = { bmp ->
                        jarvisCore.analyzeVisionBitmap(bmp, "Extract all readable text clearly from this scanned document.")
                        currentScreen = TaspiyaScreen.CAMERA_VISION
                    },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.UTILITIES_HUB -> UtilitiesHubScreen(
                    initialTab = utilityInitialTab,
                    settings = settings,
                    geminiService = jarvisCore.geminiService,
                    onSaveCartesiaSession = { key, voiceId, voiceName, verified, language ->
                        scope.launch {
                            jarvisCore.settingsManager.saveCartesiaSession(key, voiceId, voiceName, verified, language)
                        }
                    },
                    onSelectCartesiaVoice = { voiceId, voiceName ->
                        scope.launch {
                            jarvisCore.settingsManager.selectCartesiaVoice(voiceId, voiceName)
                        }
                    },
                    onRemoveCartesiaVoice = { voiceId ->
                        scope.launch {
                            jarvisCore.settingsManager.removeCartesiaVoice(voiceId)
                        }
                    },
                    onAddOrUpdateCartesiaKey = { preset, setActive, delta, logNote ->
                        scope.launch {
                            jarvisCore.settingsManager.addOrUpdateCartesiaKey(preset, setActive, delta, logNote)
                        }
                    },
                    onSelectCartesiaKey = { keyId ->
                        scope.launch {
                            jarvisCore.settingsManager.selectCartesiaKey(keyId)
                        }
                    },
                    onRemoveCartesiaKey = { keyId ->
                        scope.launch {
                            jarvisCore.settingsManager.removeCartesiaKey(keyId)
                        }
                    },
                    onAdjustCartesiaCredits = { keyId, amount, isAddAmount, newAdminKey ->
                        scope.launch {
                            jarvisCore.settingsManager.adjustCartesiaCredits(keyId, amount, isAddAmount, newAdminKey)
                        }
                    },
                    onApplyCartesiaLiveBalance = { keyId, remainingCredits, agentCents, errorText ->
                        scope.launch {
                            jarvisCore.settingsManager.applyCartesiaLiveBalance(keyId, remainingCredits, agentCents, errorText)
                        }
                    },
                    onRecordCartesiaUsage = { apiKey, estimatedDeducted, charCount, liveRemaining, agentCents ->
                        scope.launch {
                            jarvisCore.settingsManager.recordCartesiaGenerationUsage(apiKey, estimatedDeducted, charCount, liveRemaining, agentCents)
                        }
                    },
                    onClearCartesiaSession = {
                        scope.launch {
                            jarvisCore.settingsManager.clearCartesiaSession()
                        }
                    },
                    loans = loans,
                    clipboardItems = clipboardItems,
                    onAddLoan = { p, amt, lent, due, note -> jarvisCore.addLoan(p, amt, lent, due, note) },
                    onToggleLoanSettled = { id, settled -> jarvisCore.toggleLoanSettled(id, settled) },
                    onDeleteLoan = { id -> jarvisCore.deleteLoan(id) },
                    onSaveClipboardText = { jarvisCore.saveClipboardSnippet(it) },
                    onTogglePinClipboard = { id, pin -> jarvisCore.toggleClipboardPin(id, pin) },
                    onDeleteClipboard = { id -> jarvisCore.deleteClipboardSnippet(id) },
                    onClearUnpinnedClipboard = { jarvisCore.clearUnpinnedClipboard() },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.MSG_SCHEDULER_HUB -> MessageAndSchedulerHubScreen(
                    initialTab = msgSchedulerInitialTab,
                    scheduledTasks = scheduledTasks,
                    notificationLogs = notificationLogs,
                    notificationAccessConnected = notificationAccessConnected,
                    onOpenNotifSettings = { jarvisCore.deviceController.openSettingsScreen("notifications") },
                    onScheduleTask = { t, m, d -> jarvisCore.scheduleTaskNotification(t, m, d) },
                    onCancelTask = { jarvisCore.cancelScheduledTask(it) },
                    onDeleteTask = { jarvisCore.deleteScheduledTask(it) },
                    onClearNotificationLogs = { jarvisCore.clearNotificationLogs() },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.CHAT -> Column(modifier = Modifier.fillMaxSize()) {
                    CompactSubScreenBar(
                        title = "${settings.assistantName} ${appStrings.chatSuffix}",
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onBackHome = { currentScreen = TaspiyaScreen.HOME },
                        testTagPrefix = "chat"
                    )
                    Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.background) {
                        CoreScreen(
                            settings = settings,
                            phase = phase,
                            statusLine = statusLine,
                            partialTranscript = partialTranscript,
                            amplitude = amplitude,
                            isSpeaking = isSpeaking,
                            errorText = errorText,
                            telemetry = telemetry,
                            accessibilityConnected = accessibilityConnected,
                            foregroundServiceRunning = overlayRunning,
                            messages = messages,
                            lastToolTrace = lastToolTrace,
                            pendingMemory = pendingMemory,
                            attachedMedia = attachedMedia,
                            handsFreeActive = handsFreeActive,
                            thinkHarder = thinkHarder,
                            draftInput = draftInput,
                            onConsumeDraft = { jarvisCore.consumeDraftInput() },
                            onEditMessage = { jarvisCore.requestEditMessage(it) },
                            onToggleBgMic = { jarvisCore.toggleOverlayBubble(!overlayRunning) },
                            onToggleThinkHarder = { jarvisCore.toggleThinkHarder() },
                            onSpeakMessage = { text, lang -> jarvisCore.speakMessageAloud(text, lang) },
                            onRegenerateMessage = { prompt -> jarvisCore.regenerateLastResponse(prompt) },
                            onOrbClick = { jarvisCore.toggleHandsFreeOrb() },
                            onStopSpeech = { jarvisCore.interruptSpeech() },
                            onSubmitCommand = { jarvisCore.submitCommand(it) },
                            onInspectScreen = { jarvisCore.inspectScreenNow() },
                            onLaunchPhotoPicker = {
                                pickingProfilePhoto = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onLaunchDocPicker = {
                                docPickerLauncher.launch(arrayOf("application/pdf", "text/plain", "*/*"))
                            },
                            onClearAttachment = { jarvisCore.setAttachedMedia(null) },
                            onQuickTool = { tool, params -> jarvisCore.runDirectQuickTool(tool, params) },
                            onApproveMemory = { jarvisCore.approveMemorySuggestion() },
                            onDismissMemory = { jarvisCore.dismissMemorySuggestion() },
                            onDismissError = { jarvisCore.clearError() }
                        )
                    }
                }

                TaspiyaScreen.BUILDER, TaspiyaScreen.TERMUX -> BuilderScreen(
                    initialTab = if (currentScreen == TaspiyaScreen.TERMUX) 1 else 0,
                    savedProjects = savedProjects,
                    builderBusy = builderBusy,
                    builderStatus = builderStatus,
                    builderError = builderError,
                    termuxInstalled = jarvisCore.isTermuxInstalled(),
                    termuxBusy = termuxBusy,
                    termuxStatus = termuxStatus,
                    termuxPlan = termuxPlan,
                    onBack = { currentScreen = TaspiyaScreen.HOME },
                    onGenerateProject = { prompt, template, name ->
                        jarvisCore.generateCodeProject(prompt, template, name)
                    },
                    onReadProjectFile = { proj, relPath ->
                        jarvisCore.readProjectFile(proj, relPath)
                    },
                    onShareProjectZip = { proj -> jarvisCore.shareSavedProjectZip(proj) },
                    onDeleteProject = { proj -> jarvisCore.deleteSavedProject(proj) },
                    onUploadZipForApk = {
                        pickingZipForApk = true
                        docPickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                    },
                    onPushProjectToGitHub = { proj ->
                        if (settings.githubToken.isNotBlank() && settings.githubSelectedRepo.isNotBlank()) {
                            jarvisCore.pushProjectToGitHub(proj)
                            currentScreen = TaspiyaScreen.GITHUB
                        } else {
                            currentScreen = TaspiyaScreen.GITHUB
                            Toast.makeText(context, "Connect a GitHub repository first to build your APK.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onGenerateTermuxCmd = { goal -> jarvisCore.generateTermuxCommand(goal) },
                    onRunTermuxCmd = { cmd -> jarvisCore.runTermuxCommand(cmd) }
                )

                TaspiyaScreen.HISTORY -> Column(modifier = Modifier.fillMaxSize()) {
                    CompactSubScreenBar(
                        title = appStrings.historyBarTitle,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onBackHome = { currentScreen = TaspiyaScreen.HOME },
                        testTagPrefix = "history"
                    )
                    Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.background) {
                        HistoryScreen(
                            messages = messages,
                            memories = memories,
                            notes = notes,
                            onClearHistory = { jarvisCore.clearHistory() },
                            onAddMemory = { cat, body -> jarvisCore.addManualMemory(cat, body) },
                            onDeleteMemory = { jarvisCore.deleteMemory(it) },
                            onClearMemories = { jarvisCore.clearAllMemories() },
                            onAddNote = { title, body -> jarvisCore.addNote(title, body) },
                            onDeleteNote = { jarvisCore.deleteNote(it) },
                            onEditMessage = { text ->
                                jarvisCore.requestEditMessage(text)
                                currentScreen = TaspiyaScreen.CHAT
                            },
                            onSpeakMessage = { text, lang -> jarvisCore.speakMessageAloud(text, lang) }
                        )
                    }
                }

                TaspiyaScreen.TOOLS -> Column(modifier = Modifier.fillMaxSize()) {
                    CompactSubScreenBar(
                        title = appStrings.deviceControlsBarTitle,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onBackHome = { currentScreen = TaspiyaScreen.HOME },
                        testTagPrefix = "tools"
                    )
                    Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.background) {
                        ToolsScreen(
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
                    }
                }

                TaspiyaScreen.PROFILE -> ProfileScreen(
                    settings = settings,
                    onPickPhoto = {
                        pickingProfilePhoto = true
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRemovePhoto = {
                        runCatching {
                            val file = File(context.filesDir, "profile_avatar.jpg")
                            if (file.exists()) file.delete()
                        }
                        jarvisCore.updateProfilePhotoPath("")
                    },
                    onSaveNames = { owner, assistant, title ->
                        jarvisCore.updateOwnerName(owner)
                        jarvisCore.updateAssistantName(assistant)
                        jarvisCore.updateDashboardTitle(title)
                    },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.THEMES -> ThemesScreen(
                    selectedTheme = settings.themeId,
                    onSelectTheme = { jarvisCore.updateThemeId(it) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.AI_KEYS -> AiEngineScreen(
                    settings = settings,
                    onSelectProvider = { jarvisCore.updateAiProvider(it) },
                    onToggleFailover = { jarvisCore.setAutoFailoverProvider(it) },
                    onSaveGeminiKey = { jarvisCore.updateCustomGeminiKey(it) },
                    onSaveGroqKey = { jarvisCore.updateCustomGroqKey(it) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.MESSAGES_CALLS -> MessagesCallsScreen(
                    settings = settings,
                    notificationAccessConnected = notificationAccessConnected,
                    onOpenNotifSettings = { jarvisCore.deviceController.openSettingsScreen("notifications") },
                    onToggleWhatsApp = { jarvisCore.setMsgAnnounceWhatsApp(it) },
                    onToggleTelegram = { jarvisCore.setMsgAnnounceTelegram(it) },
                    onToggleMessenger = { jarvisCore.setMsgAnnounceMessenger(it) },
                    onToggleInstagram = { jarvisCore.setMsgAnnounceInstagram(it) },
                    onToggleReadBody = { jarvisCore.setMsgReadBody(it) },
                    onToggleCallAnnounce = { jarvisCore.setCallAnnounceEnabled(it) },
                    onUpdateCallTemplate = { jarvisCore.updateCallAnnounceTemplate(it) },
                    onPreviewTemplate = { tpl -> jarvisCore.speakTemplate(tpl, who = "রাহুল") },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.BATTERY -> {
                    LaunchedEffect(Unit) { jarvisCore.refreshSystemSnapshot() }
                    BatteryAnnouncerScreen(
                        settings = settings,
                        telemetry = telemetry,
                        onToggleEnabled = { jarvisCore.setBatteryAnnounceEnabled(it) },
                        onTogglePlug = { jarvisCore.setBatteryPlugEnabled(it) },
                        onToggleUnplug = { jarvisCore.setBatteryUnplugEnabled(it) },
                        onToggleLow = { jarvisCore.setBatteryLowEnabled(it) },
                        onUpdateLowPercent = { jarvisCore.setBatteryLowPercent(it) },
                        onToggleFull = { jarvisCore.setBatteryFullEnabled(it) },
                        onUpdateFullPercent = { jarvisCore.setBatteryFullPercent(it) },
                        onUpdatePlugTemplate = { jarvisCore.updateBatteryPlugTemplate(it) },
                        onUpdateUnplugTemplate = { jarvisCore.updateBatteryUnplugTemplate(it) },
                        onUpdateLowTemplate = { jarvisCore.updateBatteryLowTemplate(it) },
                        onUpdateFullTemplate = { jarvisCore.updateBatteryFullTemplate(it) },
                        onPreviewTemplate = { tpl -> jarvisCore.speakTemplate(tpl) },
                        onBack = { currentScreen = TaspiyaScreen.HOME }
                    )
                }

                TaspiyaScreen.PERMISSIONS -> PermissionsHubScreen(
                    permissionStatuses = permissionStatuses,
                    onRequestPermission = handlePermissionClick,
                    onRunGuidedSetup = { jarvisCore.reopenPermissionsSetup() },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.AUTOMATION -> AutomationScreen(
                    settings = settings,
                    foregroundServiceRunning = overlayRunning,
                    notificationAccessConnected = notificationAccessConnected,
                    termuxInstalled = jarvisCore.isTermuxInstalled(),
                    pendingRemindersCount = reminders.count { !it.isDone },
                    onToggleMaster = { jarvisCore.setAutomationEnabled(it) },
                    onTogglePause = { jarvisCore.setAutomationPaused(it) },
                    onStopAll = {
                        jarvisCore.setAutomationEnabled(false)
                        jarvisCore.setAutomationPaused(false)
                        jarvisCore.toggleOverlayBubble(false)
                    },
                    onToggleBgMic = { jarvisCore.toggleOverlayBubble(it) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.REMINDERS -> RemindersScreen(
                    reminders = reminders,
                    notificationsAllowed = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU || jarvisCore.permissionManager.hasNotifications(),
                    breakfastEnabled = settings.dailyRoutineBreakfast,
                    lunchEnabled = settings.dailyRoutineLunch,
                    dinnerEnabled = settings.dailyRoutineDinner,
                    lateNightEnabled = settings.dailyRoutineLateNight,
                    onAllowNotifications = {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onToggleRoutine = { slot, enabled -> jarvisCore.toggleDailyRoutine(slot, enabled) },
                    onAdd = { title, timeText -> jarvisCore.addReminder(title, timeText) },
                    onToggleDone = { id, done -> jarvisCore.toggleReminderDone(id, done) },
                    onDelete = { id -> jarvisCore.deleteReminder(id) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.EXPENSES -> MessExpensesScreen(
                    expenses = expenses,
                    onAdd = { title, amount, cat, person -> jarvisCore.addExpense(title, amount, cat, person) },
                    onDelete = { id -> jarvisCore.deleteExpense(id) },
                    onClear = { jarvisCore.clearExpenses() },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.GITHUB -> GitHubScreen(
                    settings = settings,
                    repos = githubRepos,
                    workflowRuns = githubRuns,
                    savedProjects = savedProjects,
                    busy = githubBusy,
                    statusText = githubStatus,
                    errorText = githubError,
                    onConnect = { token -> jarvisCore.connectGitHub(token) },
                    onDisconnect = { jarvisCore.disconnectGitHub() },
                    onRefreshRepos = { jarvisCore.refreshGitHubRepos() },
                    onSelectRepo = { repo -> jarvisCore.selectGitHubRepo(repo) },
                    onCreateRepo = { name, isPrivate -> jarvisCore.createGitHubRepo(name, isPrivate) },
                    onPushProject = { proj -> jarvisCore.pushProjectToGitHub(proj) },
                    onRefreshRuns = { jarvisCore.refreshGitHubRuns() },
                    onInstallApk = { jarvisCore.requestApkInstallPicker() },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.SETTINGS -> Column(modifier = Modifier.fillMaxSize()) {
                    CompactSubScreenBar(
                        title = appStrings.voiceLanguageBarTitle,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onBackHome = { currentScreen = TaspiyaScreen.HOME },
                        testTagPrefix = "settings"
                    )
                    Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.background) {
                        SettingsScreen(
                            settings = settings,
                            permissionStatuses = permissionStatuses,
                            foregroundServiceRunning = overlayRunning,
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
                            onToggleForegroundService = { jarvisCore.toggleOverlayBubble(it) },
                            onTestVoice = { jarvisCore.testAssistantVoice() },
                            onRequestPermission = handlePermissionClick,
                            onOpenSettingsSection = { section ->
                                jarvisCore.runDirectQuickTool("open_settings", mapOf("section" to section))
                            },
                            onClearAllMemories = { jarvisCore.clearAllMemories() }
                        )
                    }
                }

                TaspiyaScreen.CHARACTER_SHOWCASE -> CharacterShowcaseScreen(
                    settings = settings,
                    livePose = resolveLivePose(settings.characterPoseIndex, phase, handsFreeActive, false),
                    onSelectPose = { jarvisCore.updateCharacterPose(it) },
                    onOpenCustomize = { currentScreen = TaspiyaScreen.CHARACTER_CUSTOMIZE },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.CHARACTER_CUSTOMIZE -> CharacterCustomizationScreen(
                    settings = settings,
                    onSelectPose = { jarvisCore.updateCharacterPose(it) },
                    onSelectBackground = { jarvisCore.updateCharacterBackground(it) },
                    onSelectAvatar = { jarvisCore.updateCharacterAvatar(it) },
                    onAnimSpeedChange = { jarvisCore.updateCharacterAnimSpeed(it) },
                    onScaleChange = { jarvisCore.updateCharacterScale(it) },
                    onOpacityChange = { jarvisCore.updateCharacterOpacity(it) },
                    onToggleIdle = { jarvisCore.setCharacterIdleAnim(it) },
                    onToggleGreeting = { jarvisCore.setCharacterGreetingAnim(it) },
                    onToggleVisible = { jarvisCore.setCharacterVisible(it) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.VOICE_STUDIO -> VoiceAssistantScreen(
                    settings = settings,
                    phase = phase,
                    handsFreeActive = handsFreeActive,
                    isSpeaking = isSpeaking,
                    partialTranscript = partialTranscript,
                    activeVoiceLabel = activeVoiceLabel,
                    onToggleMic = { jarvisCore.toggleHandsFreeOrb() },
                    onStopSpeech = { jarvisCore.interruptSpeech() },
                    onTestVoice = { jarvisCore.testAssistantVoice() },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.CAMERA_VISION -> CameraVisionScreen(
                    busy = visionBusy,
                    resultText = visionResult,
                    errorText = visionError,
                    onAnalyzeBitmap = { bmp, prompt, speakResult -> jarvisCore.analyzeVisionBitmap(bmp, prompt, speakResult) },
                    onStopVoice = { jarvisCore.interruptSpeech() },
                    onPickPhoto = {
                        pickingProfilePhoto = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.API_CONFIG -> ApiConfigScreen(
                    settings = settings,
                    testStatus = apiTestStatus,
                    testError = apiTestError,
                    isTesting = apiKeyTesting,
                    onSaveGeminiKey = { jarvisCore.updateGeminiApiKeyAndConnect(it) },
                    onSaveGroqKey = { jarvisCore.updateCustomGroqKey(it) },
                    onSaveElevenLabs = { key, voiceId, modelId -> jarvisCore.saveElevenLabsConfig(key, voiceId, modelId) },
                    onSelectVoiceProvider = { jarvisCore.updateVoiceProvider(it) },
                    onSaveGeminiModel = { jarvisCore.updateGeminiModelId(it) },
                    onSaveCustomInstructions = { jarvisCore.updateCustomInstructions(it) },
                    onTestElevenLabs = { jarvisCore.testElevenLabsConnection(it) },
                    onTestGemini = { keyInput -> jarvisCore.testGeminiConnection(keyInput) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.SETTINGS_HUB -> SettingsHubScreen(
                    settings = settings,
                    telemetry = telemetry,
                    accessibilityConnected = accessibilityConnected,
                    notificationConnected = notificationAccessConnected,
                    onSelectAppearance = { jarvisCore.updateAppearanceMode(it) },
                    onNavigate = { currentScreen = it },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.PRIVACY -> InfoPolicyScreen(
                    title = appStrings.privacyTitle,
                    subtitle = appStrings.privacySubtitle,
                    sections = listOf(
                        "No Secret Recording" to "Tasfiya Ai never secretly records audio. Background listening runs only when you enable it and displays a persistent Android foreground notification.",
                        "Zero Broad Storage Access" to "Photos, PDFs, ZIPs, and APKs are opened strictly through Android's official system pickers (Photo Picker & SAF).",
                        "API Keys Stay Private" to "Optional ElevenLabs, Groq, and GitHub tokens are stored only on your device in DataStore and never hardcoded or shared.",
                        "Protected System Screens" to "Accessibility helper never reads passwords, OTPs, banking PINs, or payment confirmation dialogs."
                    ),
                    onBack = { currentScreen = TaspiyaScreen.SETTINGS_HUB }
                )

                TaspiyaScreen.LICENSE -> InfoPolicyScreen(
                    title = appStrings.licenseTitle,
                    subtitle = appStrings.licenseSubtitle,
                    sections = listOf(
                        "AndroidX & Jetpack Compose" to "Licensed under the Apache License, Version 2.0.",
                        "CameraX & Room & DataStore" to "Licensed under the Apache License, Version 2.0.",
                        "Coil Image Loading & Coroutines" to "Licensed under the Apache License, Version 2.0.",
                        "Direct Gemini REST API" to "Uses your own API key stored locally on this device (no Firebase)."
                    ),
                    onBack = { currentScreen = TaspiyaScreen.SETTINGS_HUB }
                )

                TaspiyaScreen.ABOUT -> InfoPolicyScreen(
                    title = appStrings.aboutTitle,
                    subtitle = appStrings.aboutSubtitle,
                    sections = listOf(
                        "Application Identity" to "Tasfiya Ai — Animated 8-Pose Virtual Assistant for Bengali, English, Arabic, Hindi, and Nepali.",
                        "Device Diagnostics" to "${telemetry.androidVersion}\nNetwork: ${telemetry.networkType}\nBattery: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"})\nRAM: ${"%.1f".format(telemetry.availableRamGb)} / ${"%.1f".format(telemetry.totalRamGb)} GB",
                        "Services Status" to "Gemini API Key: ${if (settings.customGeminiKey.isNotBlank() && settings.geminiKeyVerified) "Verified (${settings.geminiModelId})" else "Not Verified"}\nAccessibility: ${if (accessibilityConnected) "Connected" else "Off"}\nNotifications: ${if (notificationAccessConnected) "Connected" else "Off"}\nFloating Bubble Overlay: ${if (overlayRunning) "Active (Background ON)" else "Off"}\nForeground Mic: ${if (foregroundServiceRunning) "Active" else "Standby"}\nActive Voice: $activeVoiceLabel"
                    ),
                    onBack = { currentScreen = TaspiyaScreen.SETTINGS_HUB }
                )

                TaspiyaScreen.SAVED_PEOPLE -> SavedPeopleScreen(
                    people = savedPeople,
                    onAddPerson = { jarvisCore.addSavedPerson(it) },
                    onDeletePerson = { jarvisCore.deleteSavedPerson(it) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.VOICE_PACK -> VoicePackScreen(
                    settings = settings,
                    onSelectVoiceProvider = { jarvisCore.updateVoiceProvider(it) },
                    onSelectGeminiVoice = { jarvisCore.updateSelectedGeminiVoiceName(it) },
                    onUpdatePitch = { jarvisCore.updateTtsPitch(it) },
                    onSaveElevenLabs = { k, v, m -> jarvisCore.saveElevenLabsConfig(k, v, m) },
                    onTestVoice = { jarvisCore.testAssistantVoice() },
                    onOpenApiKey = { currentScreen = TaspiyaScreen.API_CONFIG },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.LANGUAGE -> LanguageScreen(
                    selectedLanguage = settings.languageMode,
                    onSelectLanguage = { jarvisCore.updateLanguageMode(it) },
                    onBack = { currentScreen = TaspiyaScreen.HOME }
                )

                TaspiyaScreen.PREFERENCES -> {
                    val kb = (messages.sumOf { it.text.length } + memories.sumOf { it.content.length + it.category.length } + notes.sumOf { it.title.length + it.body.length }) / 1024.0
                    PreferencesScreen(
                        settings = settings,
                        savedMemoryKb = kb,
                        onClearMemory = { jarvisCore.clearAllMemories() },
                        onSelectPersonality = { jarvisCore.updatePersonalityMode(it) },
                        onSelectReplyDelay = { jarvisCore.updateReplyDelaySeconds(it) },
                        onSelectReplyLimit = { jarvisCore.updateReplyLimit(it) },
                        onSaveCountryCode = { jarvisCore.updateDefaultCountryCode(it) },
                        onToggleWakeSleep = { jarvisCore.setWakeSleepEnabled(it) },
                        onOpenMessagesCalls = { currentScreen = TaspiyaScreen.MESSAGES_CALLS },
                        onBack = { currentScreen = TaspiyaScreen.HOME }
                    )
                }
            }
            val showFloatingAi = currentScreen == TaspiyaScreen.FEATURE_HUB
            if (showFloatingAi) {
                FloatingActionButton(
                    onClick = { currentScreen = TaspiyaScreen.VOICE_STUDIO },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 18.dp)
                        .testTag("floating_ai_voice_fab")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Open Voice Assistant",
                        modifier = Modifier.size(24.dp)
                    )
                }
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

    missingApiKeyWarning?.let { msg ->
        MissingApiKeyWarningDialog(
            message = msg,
            onOpenApiKey = { currentScreen = TaspiyaScreen.API_CONFIG },
            onDismiss = { jarvisCore.dismissMissingApiKeyWarning() }
        )
    }

    if (showSelectVoiceDialog) {
        SelectVoiceDialog(
            settings = settings,
            onSelectGeminiVoice = { jarvisCore.updateVoiceProvider(VoiceProviderMode.GEMINI_VOICE) },
            onSelectElevenLabs = { jarvisCore.updateVoiceProvider(VoiceProviderMode.ELEVENLABS) },
            onOpenVoicePack = { currentScreen = TaspiyaScreen.VOICE_PACK },
            onDismiss = { showSelectVoiceDialog = false }
        )
    }

    if (showSelectModelDialog) {
        SelectModelDialog(
            selectedModelId = settings.geminiModelId,
            detectedModelsSerialized = settings.detectedGeminiModels,
            onSelectModel = { jarvisCore.updateGeminiModelId(it) },
            onDismiss = { showSelectModelDialog = false }
        )
    }

    if (showChooseCharacterDialog) {
        ChooseCharacterDialog(
            settings = settings,
            onSelectAvatar = { jarvisCore.updateCharacterAvatar(it) },
            onSelectBackground = { jarvisCore.updateCharacterBackground(it) },
            onDismiss = { showChooseCharacterDialog = false }
        )
    }
    }
}

@Composable
private fun CompactSubScreenBar(
    title: String,
    onOpenDrawer: () -> Unit,
    onBackHome: () -> Unit,
    testTagPrefix: String
) {
    val s = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBackHome,
            modifier = Modifier.testTag("${testTagPrefix}_back_home_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = s.backToHome,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier.testTag("${testTagPrefix}_drawer_btn")
        ) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = s.openMenu,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

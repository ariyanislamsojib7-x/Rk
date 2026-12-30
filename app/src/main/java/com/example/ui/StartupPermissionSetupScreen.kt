package com.example.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.accessibility.JarvisAccessibilityService
import com.example.services.JarvisNotificationListenerService
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

private enum class SetupLang(val label: String, val ttsCode: String) {
    BN("বাংলা", "bn"),
    HI("हिन्दी", "hi"),
    EN("English", "en")
}

private data class RuntimePermCard(
    val id: String,
    val permission: String,
    val icon: ImageVector,
    val iconTint: Color,
    val titleEn: String,
    val titleBn: String,
    val titleHi: String,
    val descEn: String,
    val descBn: String,
    val descHi: String,
    val skipEn: String,
    val skipBn: String,
    val skipHi: String
) {
    fun title(lang: SetupLang) = when (lang) {
        SetupLang.BN -> titleBn
        SetupLang.HI -> titleHi
        SetupLang.EN -> titleEn
    }
    fun desc(lang: SetupLang) = when (lang) {
        SetupLang.BN -> descBn
        SetupLang.HI -> descHi
        SetupLang.EN -> descEn
    }
    fun skipNote(lang: SetupLang) = when (lang) {
        SetupLang.BN -> skipBn
        SetupLang.HI -> skipHi
        SetupLang.EN -> skipEn
    }
}

private data class SpecialPermCard(
    val id: String,
    val icon: ImageVector,
    val iconTint: Color,
    val titleEn: String,
    val titleBn: String,
    val titleHi: String,
    val descEn: String,
    val descBn: String,
    val descHi: String,
    val skipEn: String,
    val skipBn: String,
    val skipHi: String,
    val restrictedNote: Boolean,
    val granted: Boolean,
    val openIntent: () -> Unit
) {
    fun title(lang: SetupLang) = when (lang) {
        SetupLang.BN -> titleBn
        SetupLang.HI -> titleHi
        SetupLang.EN -> titleEn
    }
    fun desc(lang: SetupLang) = when (lang) {
        SetupLang.BN -> descBn
        SetupLang.HI -> descHi
        SetupLang.EN -> descEn
    }
    fun skipNote(lang: SetupLang) = when (lang) {
        SetupLang.BN -> skipBn
        SetupLang.HI -> skipHi
        SetupLang.EN -> skipEn
    }
}

@Composable
fun StartupPermissionSetupScreen(
    assistantName: String,
    accessibilityConnected: Boolean,
    notificationAccessConnected: Boolean,
    onRefreshSystemState: () -> Unit,
    onSpeakIntro: (String, String) -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var step by rememberSaveable { mutableIntStateOf(0) } // 0 = Runtime (1/2), 1 = Special (2/2)
    var lang by rememberSaveable { mutableStateOf(SetupLang.EN) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var autoPromptedOnce by rememberSaveable { mutableStateOf(false) }

    // Automatically re-check special & runtime permissions when returning from Android Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                onRefreshSystemState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimeCards = remember {
        buildList {
            add(
                RuntimePermCard(
                    id = "mic",
                    permission = Manifest.permission.RECORD_AUDIO,
                    icon = Icons.Rounded.Mic,
                    iconTint = Color(0xFF38BDF8),
                    titleEn = "Microphone",
                    titleBn = "মাইক্রোফোন",
                    titleHi = "माइक्रोफोन",
                    descEn = "Lets $assistantName hear your voice for conversations, wake word, voice commands, and audio recording.",
                    descBn = "$assistantName আপনার কথা শুনবে, ওয়েক ওয়ার্ডে সাড়া দেবে এবং ভয়েস রেকর্ড করবে।",
                    descHi = "$assistantName आपकी आवाज़ सुन सकेगी और वॉयस कमांड व रिकॉर्डिंग कर सकेगी।",
                    skipEn = "If you skip: Voice commands and microphone features will not work; you can still type in chat.",
                    skipBn = "না দিলে: ভয়েস কমান্ড ও মাইক্রোফোন কাজ করবে না; তবে চ্যাটে লিখে কথা বলতে পারবেন।",
                    skipHi = "छोड़ने पर: वॉयस कमांड काम नहीं करेंगे; आप चैट में टाइप कर सकेंगे।"
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(
                    RuntimePermCard(
                        id = "notifications",
                        permission = Manifest.permission.POST_NOTIFICATIONS,
                        icon = Icons.Rounded.NotificationsActive,
                        iconTint = Color(0xFFF59E0B),
                        titleEn = "Notifications",
                        titleBn = "নোটিফিকেশন",
                        titleHi = "नोटिफिकेशन",
                        descEn = "Lets $assistantName show live background listening status and deliver your scheduled reminders and alerts.",
                        descBn = "ব্যাকগ্রাউন্ডে লিসেনিং স্ট্যাটাস ও শিডিউল করা রিমাইন্ডার পাঠানোর জন্য প্রয়োজন।",
                        descHi = "बैकग्राउंड स्टेटस और आपके रिमाइंडर दिखाने के लिए ज़रूरी है।",
                        skipEn = "If you skip: Reminders and background listening notices may not appear.",
                        skipBn = "না দিলে: রিমাইন্ডার ও ব্যাকগ্রাউন্ড স্ট্যাটাস দেখা যাবে না।",
                        skipHi = "छोड़ने पर: रिमाइंडर और बैकग्राउंड सूचनाएं नहीं दिखेंगी।"
                    )
                )
            }
            add(
                RuntimePermCard(
                    id = "camera",
                    permission = Manifest.permission.CAMERA,
                    icon = Icons.Rounded.CameraAlt,
                    iconTint = Color(0xFFA855F7),
                    titleEn = "Camera",
                    titleBn = "ক্যামেরা",
                    titleHi = "कैमरा",
                    descEn = "Lets $assistantName see through your camera for live Camera Vision, OCR, and QR code scanning.",
                    descBn = "লাইভ ক্যামেরা ভিশন, OCR লেখা পড়া ও QR কোড স্ক্যানের জন্য প্রয়োজন।",
                    descHi = "लाइव कैमरा विज़न, OCR और QR कोड स्कैन करने के लिए ज़रूरी है।",
                    skipEn = "If you skip: Camera Vision and live QR scanning will not work.",
                    skipBn = "না দিলে: ক্যামেরা ভিশন ও লাইভ QR স্ক্যান কাজ করবে না।",
                    skipHi = "छोड़ने पर: कैमरा विज़न और लाइव QR स्कैन काम नहीं करेंगे।"
                )
            )
            add(
                RuntimePermCard(
                    id = "call",
                    permission = Manifest.permission.CALL_PHONE,
                    icon = Icons.Rounded.Call,
                    iconTint = Color(0xFF22C55E),
                    titleEn = "Phone calls",
                    titleBn = "ফোন কল",
                    titleHi = "फ़ोन कॉल",
                    descEn = "Lets $assistantName place phone calls for you when you ask and confirm.",
                    descBn = "আপনার নির্দেশ ও নিশ্চিতকরণের পর $assistantName কল করতে পারবে।",
                    descHi = "आपके कहने और पुष्टि करने पर $assistantName कॉल लगा सकेगी।",
                    skipEn = "If you skip: Voice dialing will open the dialer instead of calling directly.",
                    skipBn = "না দিলে: সরাসরি কল না করে ডায়ালার ওপেন হবে।",
                    skipHi = "छोड़ने पर: सीधे कॉल नहीं होगी, केवल डायलर खुलेगा।"
                )
            )
            add(
                RuntimePermCard(
                    id = "contacts",
                    permission = Manifest.permission.READ_CONTACTS,
                    icon = Icons.Rounded.Contacts,
                    iconTint = Color(0xFF60A5FA),
                    titleEn = "Contacts",
                    titleBn = "কন্টাক্টস",
                    titleHi = "कॉन्टैक्ट्स",
                    descEn = "Lets $assistantName look up a person's number when you say their name.",
                    descBn = "নাম বললেই ফোন নম্বর খুঁজে বের করতে সাহায্য করে।",
                    descHi = "नाम बोलने पर नंबर खोजने में मदद करती है।",
                    skipEn = "If you skip: Calling or messaging someone by name will not work.",
                    skipBn = "না দিলে: নাম বলে কল বা মেসেজ প্রস্তুত করা যাবে না।",
                    skipHi = "छोड़ने पर: नाम से कॉल या मैसेज तैयार नहीं होगा।"
                )
            )
        }
    }

    val singlePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
        onRefreshSystemState()
    }

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
        onRefreshSystemState()
    }

    fun isGranted(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    // Trigger Android runtime permission dialogs automatically when opening the app for the first time!
    LaunchedEffect(Unit) {
        if (!autoPromptedOnce) {
            autoPromptedOnce = true
            val missing = runtimeCards
                .map { it.permission }
                .filter { !isGranted(it) }
            if (missing.isNotEmpty()) {
                multiPermLauncher.launch(missing.toTypedArray())
            }
        }
    }

    val missingRuntime = remember(refreshTick) {
        runtimeCards.map { it.permission }.filter { !isGranted(it) }
    }
    val allRuntimeGranted = missingRuntime.isEmpty()

    val openAppInfo: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    val specialCards = remember(refreshTick, accessibilityConnected, notificationAccessConnected) {
        val canOverlay = Settings.canDrawOverlays(context)
        val canWrite = Settings.System.canWrite(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dndGranted = nm.isNotificationPolicyAccessGranted
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)

        listOf(
            SpecialPermCard(
                id = "accessibility",
                icon = Icons.Rounded.SmartToy,
                iconTint = Color(0xFF38BDF8),
                titleEn = "Phone control (Accessibility)",
                titleBn = "ফোন কন্ট্রোল (Accessibility)",
                titleHi = "फ़ोन कंट्रोल (Accessibility)",
                descEn = "Lets $assistantName tap and type in apps for you when requested (never reads passwords or OTPs).",
                descBn = "আপনার নির্দেশে অ্যাপে ট্যাপ বা টাইপ করতে সাহায্য করে (পাসওয়ার্ড বা OTP কখনো পড়ে না)।",
                descHi = "आपके कहने पर ऐप में टैप या टाइप करती है (पासवर्ड या OTP कभी नहीं पढ़ती)।",
                skipEn = "If you skip: Hands-free screen tap/type automation will not work.",
                skipBn = "না দিলে: হ্যান্ডস-ফ্রি স্ক্রিন কন্ট্রোল কাজ করবে না।",
                skipHi = "छोड़ने पर: स्क्रीन कंट्रोल ऑटोमेशन काम नहीं करेगा।",
                restrictedNote = true,
                granted = accessibilityConnected,
                openIntent = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            ),
            SpecialPermCard(
                id = "notif_listener",
                icon = Icons.Rounded.NotificationsActive,
                iconTint = Color(0xFF8B5CF6),
                titleEn = "Notification access",
                titleBn = "নোটিফিকেশন অ্যাক্সেস",
                titleHi = "नोटिफिकेशन एक्सेस",
                descEn = "Lets $assistantName announce incoming WhatsApp/Messenger messages and log history (OTPs redacted).",
                descBn = "WhatsApp/Messenger মেসেজ পড়ে শোনানো ও হিস্ট্রি রাখার জন্য (OTP গোপন থাকে)।",
                descHi = "WhatsApp/Messenger संदेश सुनाने और हिस्ट्री रखने के लिए (OTP सुरक्षित रहता है)।",
                skipEn = "If you skip: Message announcements and notification history stay off.",
                skipBn = "না দিলে: মেসেজ ঘোষণা ও নোটিফিকেশন হিস্ট্রি বন্ধ থাকবে।",
                skipHi = "छोड़ने पर: संदेश घोषणा और हिस्ट्री बंद रहेगी।",
                restrictedNote = true,
                granted = notificationAccessConnected || JarvisNotificationListenerService.isConnected.value,
                openIntent = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            ),
            SpecialPermCard(
                id = "overlay",
                icon = Icons.Rounded.Layers,
                iconTint = Color(0xFF22C55E),
                titleEn = "Display over other apps",
                titleBn = "অন্যান্য অ্যাপের উপরে দেখান",
                titleHi = "अन्य ऐप्स के ऊपर दिखाएं",
                descEn = "Allows optional floating companion controls on top of other apps.",
                descBn = "অন্যান্য অ্যাপের উপরে ফ্লোটিং কন্ট্রোল দেখানোর অনুমতি।",
                descHi = "अन्य ऐप्स के ऊपर फ़्लोटिंग कंट्रोल की अनुमति।",
                skipEn = "If you skip: In-app assistant and floating button still work normally.",
                skipBn = "না দিলে: অ্যাপের ভেতরে সব ফিচার স্বাভাবিকভাবেই কাজ করবে।",
                skipHi = "छोड़ने पर: ऐप के अंदर सब सामान्य रूप से काम करेगा।",
                restrictedNote = false,
                granted = canOverlay,
                openIntent = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            ),
            SpecialPermCard(
                id = "battery",
                icon = Icons.Rounded.BatteryChargingFull,
                iconTint = Color(0xFF10B981),
                titleEn = "Run in background (battery)",
                titleBn = "ব্যাকগ্রাউন্ডে চলুন (ব্যাটারি)",
                titleHi = "बैकग्राउंड में चलें (बैटरी)",
                descEn = "Stops Android from putting $assistantName to sleep so voice wake and reminders arrive on time.",
                descBn = "অ্যান্ড্রয়েড যাতে $assistantName-কে ঘুমিয়ে না দেয় এবং রিমাইন্ডার সময়মতো আসে।",
                descHi = "एंड्रॉइड $assistantName को बंद न करे और रिमाइंडर समय पर मिलें।",
                skipEn = "If you skip: Background wake listening or reminders may be delayed.",
                skipBn = "না দিলে: ব্যাকগ্রাউন্ড লিসেনিং বা রিমাইন্ডারে দেরি হতে পারে।",
                skipHi = "छोड़ने पर: बैकग्राउंड लिसनिंग या रिमाइंडर देर से मिल सकते हैं।",
                restrictedNote = false,
                granted = batteryIgnored,
                openIntent = {
                    runCatching {
                        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                        } else Settings.ACTION_SETTINGS
                        context.startActivity(
                            Intent(action, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            ),
            SpecialPermCard(
                id = "write_settings",
                icon = Icons.Rounded.BrightnessHigh,
                iconTint = Color(0xFFF59E0B),
                titleEn = "Change system settings",
                titleBn = "সিস্টেম সেটিংস পরিবর্তন (ব্রাইটনেস)",
                titleHi = "सिस्टम सेटिंग्स बदलें (ब्राइटनेस)",
                descEn = "Lets $assistantName adjust screen brightness when you ask by voice.",
                descBn = "ভয়েস কমান্ডে স্ক্রিনের ব্রাইটনেস কমানো-বাড়ানোর জন্য।",
                descHi = "वॉयस कमांड से स्क्रीन की ब्राइटनेस बदलने के लिए।",
                skipEn = "If you skip: Brightness voice commands will open Display Settings instead.",
                skipBn = "না দিলে: ব্রাইটনেস পরিবর্তনে ডিসপ্লে সেটিংস ওপেন হবে।",
                skipHi = "छोड़ने पर: डिस्प्ले सेटिंग्स खुलेंगी।",
                restrictedNote = false,
                granted = canWrite,
                openIntent = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            ),
            SpecialPermCard(
                id = "dnd",
                icon = Icons.Rounded.DoNotDisturbOn,
                iconTint = Color(0xFFF43F5E),
                titleEn = "Do Not Disturb access",
                titleBn = "ডু নট ডিস্টার্ব অ্যাক্সেস",
                titleHi = "डू नॉट डिस्टर्ब एक्सेस",
                descEn = "Lets $assistantName change ringtone mode and silence notifications hands-free.",
                descBn = "ভয়েসে ফোন সাইলেন্ট বা রিংগার মোড পরিবর্তনের জন্য।",
                descHi = "वॉयस से फ़ोन साइलेंट या रिंगर मोड बदलने के लिए।",
                skipEn = "If you skip: Silent/DND voice commands will not fully work.",
                skipBn = "না দিলে: সাইলেন্ট বা DND কমান্ড পুরোপুরি কাজ করবে না।",
                skipHi = "छोड़ने पर: साइलेंट/DND कमांड पूरी तरह काम नहीं करेंगे।",
                restrictedNote = false,
                granted = dndGranted,
                openIntent = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            )
        )
    }

    val headerTitle = if (step == 0) {
        when (lang) {
            SetupLang.BN -> "$assistantName সেটআপ করি"
            SetupLang.HI -> "$assistantName सेटअप करें"
            SetupLang.EN -> "Let's set up $assistantName"
        }
    } else {
        when (lang) {
            SetupLang.BN -> "বিশেষ অনুমতি (Special access)"
            SetupLang.HI -> "विशेष अनुमति (Special access)"
            SetupLang.EN -> "Special access"
        }
    }

    val headerSubtitle = if (step == 0) {
        when (lang) {
            SetupLang.BN -> "অ্যান্ড্রয়েড প্রতিটি অনুমতি একে একে চাইবে। আগে দেওয়া অনুমতিগুলো বাদ যাবে।"
            SetupLang.HI -> "एंड्रॉइड हर अनुमति एक-एक करके पूछेगा। पहले दी गई अनुमतियां छूट जाएंगी।"
            SetupLang.EN -> "Android asks for each permission one by one. Nothing turns on without your tap, and granted permissions are skipped."
        }
    } else {
        when (lang) {
            SetupLang.BN -> "প্রতিটি বাটন অ্যান্ড্রয়েড সেটিংস ওপেন করবে। চালু করে ফিরে এলেই স্ট্যাটাস আপডেট হবে।"
            SetupLang.HI -> "हर बटन एंड्रॉइड सेटिंग्स खोलेगा। चालू करके लौटते ही स्टेटस अपडेट होगा।"
            SetupLang.EN -> "Each button opens an Android Settings page. Turn $assistantName on there, then come back: this page updates automatically."
        }
    }

    val readyMessage = when (lang) {
        SetupLang.BN -> "ধন্যবাদ! এখন আমি আপনার কথা শুনতে ও ফোনের খেয়াল রাখতে পারব। আমি সবসময়ের জন্য প্রস্তুত।"
        SetupLang.HI -> "धन्यवाद! अब मैं आपकी आवाज़ सुन सकती हूँ और आपके फ़ोन का ध्यान रख सकती हूँ।"
        SetupLang.EN -> "Thank you! Now I can hear you and take care of your phone. I'm ready whenever you are."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top row: Step indicator (1 / 2 or 2 / 2) + Language pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (step == 0) "1 / 2" else "2 / 2",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SetupLang.entries.forEach { option ->
                    val active = lang == option
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { lang = option }
                            .testTag("setup_lang_${option.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = headerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { onSpeakIntro("$headerTitle. $headerSubtitle", lang.ttsCode) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("setup_listen_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (lang) {
                                SetupLang.BN -> "শুনুন"
                                SetupLang.HI -> "सुनें"
                                SetupLang.EN -> "Listen"
                            }
                        )
                    }

                    if (step == 1 || allRuntimeGranted) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = StatusEmerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = readyMessage,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = StatusEmerald,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            if (step == 0) {
                items(runtimeCards, key = { it.id }) { card ->
                    val granted = remember(refreshTick) { isGranted(card.permission) }
                    PermissionSetupCard(
                        icon = card.icon,
                        iconTint = card.iconTint,
                        title = card.title(lang),
                        statusText = if (granted) {
                            when (lang) {
                                SetupLang.BN -> "অনুমোদিত"
                                SetupLang.HI -> "अनुमति मिली"
                                SetupLang.EN -> "Allowed"
                            }
                        } else {
                            when (lang) {
                                SetupLang.BN -> "বাকি আছে"
                                SetupLang.HI -> "बाकी है"
                                SetupLang.EN -> "Pending"
                            }
                        },
                        statusPositive = granted,
                        description = card.desc(lang),
                        skipNote = card.skipNote(lang),
                        restrictedHint = false,
                        primaryLabel = if (granted) null else when (lang) {
                            SetupLang.BN -> "অনুমতি দিন"
                            SetupLang.HI -> "अनुमति दें"
                            SetupLang.EN -> "Allow"
                        },
                        secondaryLabel = null,
                        onPrimaryClick = { singlePermLauncher.launch(card.permission) },
                        onSecondaryClick = null,
                        testTag = "setup_perm_${card.id}"
                    )
                }

                // Transparent zero-permission media note (Play Policy compliant!)
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = Color(0xFF14B8A6), modifier = Modifier.size(24.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    when (lang) {
                                        SetupLang.BN -> "ছবি ও ফাইল (নিরাপদ পিকার)"
                                        SetupLang.HI -> "फ़ोटो और फ़ाइलें (सुरक्षित पिकर)"
                                        SetupLang.EN -> "Photos & files (Zero-permission)"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    when (lang) {
                                        SetupLang.BN -> "ছবি, PDF ও ZIP নিরাপদে Android সিস্টেম পিকার দিয়ে খোলা হয়—কোনো অতিরিক্ত স্টোরেজ অনুমতির দরকার নেই।"
                                        SetupLang.HI -> "फ़ोटो और फ़ाइलें Android सिस्टम पिकर से खुलती हैं—अतिरिक्त स्टोरेज अनुमति की ज़रूरत नहीं।"
                                        SetupLang.EN -> "Photos, PDFs, ZIPs, and APKs open safely via Android's system pickers—no broad storage permission required."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(specialCards, key = { it.id }) { card ->
                    PermissionSetupCard(
                        icon = card.icon,
                        iconTint = card.iconTint,
                        title = card.title(lang),
                        statusText = if (card.granted) {
                            when (lang) {
                                SetupLang.BN -> "অনুমোদিত"
                                SetupLang.HI -> "चालू है"
                                SetupLang.EN -> "Allowed"
                            }
                        } else {
                            when (lang) {
                                SetupLang.BN -> "সেটিংস প্রয়োজন"
                                SetupLang.HI -> "सेटिंग्स ज़रूरी"
                                SetupLang.EN -> "Needs Settings"
                            }
                        },
                        statusPositive = card.granted,
                        description = card.desc(lang),
                        skipNote = card.skipNote(lang),
                        restrictedHint = card.restrictedNote && !card.granted,
                        primaryLabel = if (card.granted) null else when (lang) {
                            SetupLang.BN -> "সেটিংস খুলুন"
                            SetupLang.HI -> "सेटिंग्स खोलें"
                            SetupLang.EN -> "Open settings"
                        },
                        secondaryLabel = if (card.restrictedNote && !card.granted) when (lang) {
                            SetupLang.BN -> "অ্যাপ ইনফো"
                            SetupLang.HI -> "ऐप इन्फ़ो"
                            SetupLang.EN -> "App info"
                        } else null,
                        onPrimaryClick = card.openIntent,
                        onSecondaryClick = openAppInfo,
                        testTag = "setup_special_${card.id}"
                    )
                }
            }
        }

        // Bottom persistent navigation bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step == 0) {
                    if (missingRuntime.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { multiPermLauncher.launch(missingRuntime.toTypedArray()) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("setup_allow_all_btn")
                        ) {
                            Text(
                                when (lang) {
                                    SetupLang.BN -> "সব অনুমতি দিন"
                                    SetupLang.HI -> "सभी अनुमति दें"
                                    SetupLang.EN -> "Allow All"
                                }
                            )
                        }
                    }
                    Button(
                        onClick = { step = 1 },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("setup_next_special_btn")
                    ) {
                        Text(
                            when (lang) {
                                SetupLang.BN -> "পরবর্তী (২/২)"
                                SetupLang.HI -> "अगला (2/2)"
                                SetupLang.EN -> "Next (2/2)"
                            }
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                } else {
                    OutlinedButton(
                        onClick = { step = 0 },
                        modifier = Modifier.weight(0.75f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            when (lang) {
                                SetupLang.BN -> "পিছনে"
                                SetupLang.HI -> "पीछे"
                                SetupLang.EN -> "Back"
                            }
                        )
                    }
                    Button(
                        onClick = onFinish,
                        modifier = Modifier.weight(1.35f).heightIn(min = 48.dp).testTag("setup_finish_btn")
                    ) {
                        Text(
                            when (lang) {
                                SetupLang.BN -> "শুরু করুন"
                                SetupLang.HI -> "शुरू करें"
                                SetupLang.EN -> "Open $assistantName"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionSetupCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    statusText: String,
    statusPositive: Boolean,
    description: String,
    skipNote: String,
    restrictedHint: Boolean,
    primaryLabel: String?,
    secondaryLabel: String?,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: (() -> Unit)?,
    testTag: String
) {
    val accent = if (statusPositive) StatusEmerald else StatusAmber
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (statusPositive) StatusEmerald.copy(alpha = 0.45f) else accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(iconTint.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (statusPositive) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (statusPositive) StatusEmerald else iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(statusText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = accent)
                }
            }

            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(skipNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))

            if (restrictedHint) {
                Text(
                    "Android 13+: If the toggle is greyed out, open App info → three-dot menu → Allow restricted settings, then try again.",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusAmber
                )
            }

            if (primaryLabel != null || secondaryLabel != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (primaryLabel != null) {
                        OutlinedButton(
                            onClick = onPrimaryClick,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.heightIn(min = 48.dp).testTag(testTag)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                            Spacer(Modifier.width(6.dp))
                            Text(primaryLabel, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    if (secondaryLabel != null && onSecondaryClick != null) {
                        OutlinedButton(
                            onClick = onSecondaryClick,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(secondaryLabel)
                        }
                    }
                }
            }
        }
    }
}

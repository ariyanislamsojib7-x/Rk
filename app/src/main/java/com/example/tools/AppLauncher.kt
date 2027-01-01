package com.example.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

class AppLauncher(private val context: Context) {

    @Volatile
    private var cachedApps: List<InstalledAppInfo> = emptyList()

    @Volatile
    private var cachedAppsAtMs: Long = 0L

    private val aliasMap = mapOf(
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "ফেসবুক" to listOf("com.facebook.katana", "com.facebook.lite"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "হোয়াটসঅ্যাপ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "হোয়াটসঅ্যাপ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "youtube" to listOf("com.google.android.youtube"),
        "ইউটিউব" to listOf("com.google.android.youtube"),
        "chrome" to listOf("com.android.chrome"),
        "ক্রোম" to listOf("com.android.chrome"),
        "browser" to listOf("com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser"),
        "instagram" to listOf("com.instagram.android"),
        "ইনস্টাগ্রাম" to listOf("com.instagram.android"),
        "gmail" to listOf("com.google.android.gm"),
        "email" to listOf("com.google.android.gm"),
        "ইমেইল" to listOf("com.google.android.gm"),
        "maps" to listOf("com.google.android.apps.maps"),
        "ম্যাপ" to listOf("com.google.android.apps.maps"),
        "telegram" to listOf("org.telegram.messenger"),
        "টেলিগ্রাম" to listOf("org.telegram.messenger"),
        "messenger" to listOf("com.facebook.orca"),
        "মেসেঞ্জার" to listOf("com.facebook.orca"),
        "spotify" to listOf("com.spotify.music"),
        "play store" to listOf("com.android.vending"),
        "প্লে স্টোর" to listOf("com.android.vending"),
        "settings" to listOf("com.android.settings"),
        "setting" to listOf("com.android.settings"),
        "সেটিংস" to listOf("com.android.settings"),
        "সেটিং" to listOf("com.android.settings"),
        "camera" to listOf("com.android.camera", "com.google.android.GoogleCamera", "com.sec.android.app.camera", "com.oplus.camera"),
        "ক্যামেরা" to listOf("com.android.camera", "com.google.android.GoogleCamera", "com.sec.android.app.camera", "com.oplus.camera"),
        "gallery" to listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery", "com.coloros.gallery3d"),
        "গ্যালারি" to listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery", "com.coloros.gallery3d"),
        "calculator" to listOf("com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.miui.calculator"),
        "ক্যালকুলেটর" to listOf("com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.miui.calculator"),
        "clock" to listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage"),
        "ঘড়ি" to listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage"),
        "files" to listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer"),
        "ফাইল" to listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer"),
        "ফাইলস" to listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "টিকটক" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "termux" to listOf("com.termux"),
        "টারমাক্স" to listOf("com.termux"),
        "phone" to listOf("com.google.android.dialer", "com.samsung.android.dialer"),
        "ফোন" to listOf("com.google.android.dialer", "com.samsung.android.dialer"),
        "ডায়ালার" to listOf("com.google.android.dialer", "com.samsung.android.dialer"),
        "ডায়ালার" to listOf("com.google.android.dialer", "com.samsung.android.dialer"),
        "messages" to listOf("com.google.android.apps.messaging", "com.samsung.android.messaging"),
        "মেসেজ" to listOf("com.google.android.apps.messaging", "com.samsung.android.messaging"),
        "contacts" to listOf("com.google.android.contacts", "com.samsung.android.app.contacts"),
        "কন্টাক্ট" to listOf("com.google.android.contacts", "com.samsung.android.app.contacts"),
        "কন্টাক্টস" to listOf("com.google.android.contacts", "com.samsung.android.app.contacts"),
        "photos" to listOf("com.google.android.apps.photos", "com.sec.android.gallery3d"),
        "ফটো" to listOf("com.google.android.apps.photos", "com.sec.android.gallery3d"),
        "ফটোস" to listOf("com.google.android.apps.photos", "com.sec.android.gallery3d"),
        "google" to listOf("com.google.android.googlequicksearchbox"),
        "গুগল" to listOf("com.google.android.googlequicksearchbox"),
        "ম্যাপস" to listOf("com.google.android.apps.maps"),
        "ব্রাউজার" to listOf("com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser"),
        "স্পটিফাই" to listOf("com.spotify.music"),
        "ঘড়ি" to listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage"),
        "নোটস" to listOf("com.google.android.keep", "com.samsung.android.app.notes"),
        "notes" to listOf("com.google.android.keep", "com.samsung.android.app.notes")
    )

    fun getLaunchableApps(forceRefresh: Boolean = false): List<InstalledAppInfo> {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedApps.isNotEmpty() && (now - cachedAppsAtMs) < 60_000L) {
            return cachedApps
        }
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val fresh = resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm).toString().ifBlank { pkg }
            InstalledAppInfo(label = label, packageName = pkg)
        }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
        cachedApps = fresh
        cachedAppsAtMs = now
        return fresh
    }

    fun searchApps(query: String): List<InstalledAppInfo> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return getLaunchableApps()
        val aliasPackages = aliasMap[normalized].orEmpty()
        return getLaunchableApps().filter { app ->
            app.label.lowercase().contains(normalized) ||
                app.packageName.lowercase().contains(normalized) ||
                aliasPackages.contains(app.packageName)
        }
    }

    fun launchApp(appNameOrPackage: String): ToolExecutionResult {
        val query = appNameOrPackage.trim()
        if (query.isEmpty()) {
            return ToolExecutionResult(
                toolName = "open_app",
                status = ExecutionStatus.FAILED,
                message = "No app name was specified."
            )
        }

        val pm = context.packageManager

        // 1. Direct package name match
        pm.getLaunchIntentForPackage(query)?.let { directIntent ->
            return startSafe(directIntent, query)
        }

        // 2. Known alias packages
        val normalized = query.lowercase()
        aliasMap.entries
            .firstOrNull { (key, _) -> normalized == key || normalized.contains(key) }
            ?.value
            ?.forEach { pkg ->
                pm.getLaunchIntentForPackage(pkg)?.let { intent ->
                    return startSafe(intent, query)
                }
            }

        // 3. Fuzzy search over visible launcher activities
        val matches = searchApps(query)
        val bestMatch = matches.firstOrNull()
        if (bestMatch != null) {
            pm.getLaunchIntentForPackage(bestMatch.packageName)?.let { intent ->
                return startSafe(intent, bestMatch.label)
            }
        }

        return ToolExecutionResult(
            toolName = "open_app",
            status = ExecutionStatus.FAILED,
            message = "I could not find \"$query\" installed on this device.",
            detail = "Searched ${getLaunchableApps().size} launchable apps."
        )
    }

    fun goHome(): ToolExecutionResult {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "go_home",
                status = ExecutionStatus.SUCCESS,
                message = "Returned to the Android home screen."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "go_home",
                status = ExecutionStatus.FAILED,
                message = "Failed to navigate home: ${e.localizedMessage ?: "unknown error"}"
            )
        }
    }

    private fun startSafe(intent: Intent, displayName: String): ToolExecutionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "open_app",
                status = ExecutionStatus.OPENED,
                message = "Opened $displayName."
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "open_app",
                status = ExecutionStatus.FAILED,
                message = "Could not launch $displayName: ${e.localizedMessage ?: "activity error"}"
            )
        }
    }
}

package com.example.ai

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.security.MessageDigest
import java.util.UUID

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class AppCheckDiagnostics(
    val isDebugBuild: Boolean,
    val projectId: String,
    val packageName: String,
    val debugToken: String?,
    val sha1Fingerprint: String?,
    val sha256Fingerprint: String?,
    val initError: String? = null
) {
    val firebaseConsoleUrl: String
        get() = "https://console.firebase.google.com/project/$projectId/appcheck/apps"
}

@Volatile
private var lastInitError: String? = null

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        lastInitError = null
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val appCheck = FirebaseAppCheck.getInstance()

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )

            // Priority: GitHub Actions BuildConfig secret -> AI Studio launch intent -> existing/generated UUID
            val debugToken = BuildConfig.FIREBASE_APPCHECK_DEBUG_TOKEN
                .takeIf { it.isNotBlank() }
                ?: intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.takeIf { it.isNotBlank() }

            if (!debugToken.isNullOrBlank()) {
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "Debug token configured.")
            } else {
                val existing = prefs.getString(DEBUG_SECRET_KEY, null)
                if (existing.isNullOrBlank()) {
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, UUID.randomUUID().toString())
                        .commit()
                    Log.d(TAG, "Generated local App Check debug secret for phone setup.")
                } else {
                    Log.d(TAG, "Reusing persisted App Check debug secret.")
                }
            }

            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )

            if (resId != 0) {
                val siteKey = context.getString(resId)

                if (siteKey.isNotBlank()) {
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                } else {
                    Log.e(TAG, "Recaptcha site key is blank.")
                }
            } else {
                Log.e(TAG, "Recaptcha site key not found.")
            }
        }
    } catch (e: Exception) {
        lastInitError = e.localizedMessage ?: e.javaClass.simpleName
        Log.e(TAG, "App Check initialization failed", e)
    }
}

fun getAppCheckDiagnostics(context: Context): AppCheckDiagnostics {
    var diagError = lastInitError
    val app = try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        } else {
            FirebaseApp.getInstance()
        }
    } catch (e: Exception) {
        diagError = diagError ?: (e.localizedMessage ?: e.javaClass.simpleName)
        null
    }

    val projectId = app?.options?.projectId.orEmpty().ifBlank { "jarvis-ultimate-10f15" }

    val debugToken = if (BuildConfig.DEBUG) {
        val envToken = BuildConfig.FIREBASE_APPCHECK_DEBUG_TOKEN.takeIf { it.isNotBlank() }
        if (app != null) {
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${app.persistenceKey}",
                Context.MODE_PRIVATE
            )
            prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
                ?: envToken
                ?: UUID.randomUUID().toString().also { generated ->
                    prefs.edit().putString(DEBUG_SECRET_KEY, generated).commit()
                }
        } else {
            envToken
        }
    } else {
        null
    }

    val certBytes = readSigningCertBytes(context)
    return AppCheckDiagnostics(
        isDebugBuild = BuildConfig.DEBUG,
        projectId = projectId,
        packageName = context.packageName,
        debugToken = debugToken,
        sha1Fingerprint = certBytes?.let { digestHex(it, "SHA-1") },
        sha256Fingerprint = certBytes?.let { digestHex(it, "SHA-256") },
        initError = diagError ?: if (app == null) "FirebaseApp is not initialized (check app/google-services.json)." else null
    )
}

@Suppress("DEPRECATION")
private fun readSigningCertBytes(context: Context): ByteArray? = runCatching {
    val pm = context.packageManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo ?: return null
        val sig = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners.firstOrNull()
        } else {
            signingInfo.signingCertificateHistory.firstOrNull()
        }
        sig?.toByteArray()
    } else {
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        info.signatures?.firstOrNull()?.toByteArray()
    }
}.getOrNull()

private fun digestHex(bytes: ByteArray, algorithm: String): String =
    MessageDigest.getInstance(algorithm)
        .digest(bytes)
        .joinToString(":") { b -> "%02X".format(b) }

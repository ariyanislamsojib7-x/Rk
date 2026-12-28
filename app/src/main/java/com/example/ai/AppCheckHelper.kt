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
    val tokenSource: String,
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
            val debugToken = sanitizeToken(BuildConfig.FIREBASE_APPCHECK_DEBUG_TOKEN)
                ?: sanitizeToken(intent?.getStringExtra(DEBUG_TOKEN_EXTRA))

            if (!debugToken.isNullOrBlank()) {
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "Debug token configured.")
            } else {
                val existing = sanitizeToken(prefs.getString(DEBUG_SECRET_KEY, null))
                if (existing.isNullOrBlank()) {
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, UUID.randomUUID().toString())
                        .commit()
                    Log.d(TAG, "Generated local App Check debug secret for phone setup.")
                } else {
                    if (existing != prefs.getString(DEBUG_SECRET_KEY, null)) {
                        prefs.edit().putString(DEBUG_SECRET_KEY, existing).commit()
                    }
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
        appCheck.setTokenAutoRefreshEnabled(true)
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

    val envToken = sanitizeToken(BuildConfig.FIREBASE_APPCHECK_DEBUG_TOKEN)
    val tokenSource: String
    val debugToken = if (BuildConfig.DEBUG) {
        if (app != null) {
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${app.persistenceKey}",
                Context.MODE_PRIVATE
            )
            val stored = sanitizeToken(prefs.getString(DEBUG_SECRET_KEY, null))
            when {
                envToken != null && stored == envToken -> {
                    tokenSource = "GitHub Secret"
                    envToken
                }
                stored != null -> {
                    tokenSource = "Local Device UUID"
                    stored
                }
                envToken != null -> {
                    tokenSource = "GitHub Secret"
                    envToken
                }
                else -> {
                    val generated = UUID.randomUUID().toString()
                    prefs.edit().putString(DEBUG_SECRET_KEY, generated).commit()
                    tokenSource = "Local Device UUID"
                    generated
                }
            }
        } else {
            tokenSource = if (envToken != null) "GitHub Secret" else "None"
            envToken
        }
    } else {
        tokenSource = "Release (reCAPTCHA)"
        null
    }

    val certBytes = readSigningCertBytes(context)
    return AppCheckDiagnostics(
        isDebugBuild = BuildConfig.DEBUG,
        projectId = projectId,
        packageName = context.packageName,
        debugToken = debugToken,
        tokenSource = tokenSource,
        sha1Fingerprint = certBytes?.let { digestHex(it, "SHA-1") },
        sha256Fingerprint = certBytes?.let { digestHex(it, "SHA-256") },
        initError = diagError ?: if (app == null) "FirebaseApp is not initialized (check app/google-services.json)." else null
    )
}

fun verifyAppCheckToken(
    context: Context,
    onResult: (ok: Boolean, message: String) -> Unit
) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val app = FirebaseApp.getInstance()
        val expectedAppId = app.options.applicationId
        val appCheck = FirebaseAppCheck.getInstance()

        appCheck.getAppCheckToken(true)
            .addOnSuccessListener { result ->
                val inspection = inspectJwtToken(result.token, expectedAppId)
                onResult(inspection.first, inspection.second)
            }
            .addOnFailureListener { err ->
                Log.e(TAG, "Live App Check verification failed", err)
                onResult(false, "Token exchange failed: ${err.localizedMessage ?: err.javaClass.simpleName}")
            }
    } catch (e: Exception) {
        Log.e(TAG, "Live App Check verification threw", e)
        onResult(false, e.localizedMessage ?: e.javaClass.simpleName)
    }
}

private fun inspectJwtToken(token: String, expectedAppId: String): Pair<Boolean, String> {
    if (token.isBlank()) {
        return false to "Firebase returned an empty App Check token."
    }
    val parts = token.split(".")
    if (parts.size < 2) {
        // Check if it is a single base64 error JSON payload
        val decoded = decodeBase64Url(token)
        if (decoded != null && decoded.contains("error")) {
            return false to "App Check dummy/error token: $decoded"
        }
        return false to "Malformed App Check token (len=${token.length}, prefix=${token.take(16)})."
    }
    val headerJson = decodeBase64Url(parts[0])
    val payloadJson = decodeBase64Url(parts[1])
    if (payloadJson == null) {
        return false to "Could not decode App Check JWT payload."
    }
    return runCatching {
        val obj = org.json.JSONObject(payloadJson)
        val err = obj.optString("error", "")
        if (err.isNotBlank()) {
            return@runCatching false to "Firebase App Check returned error token: $err (check Debug Token & SHA-1/256 in Console)."
        }
        val sub = obj.optString("sub", "")
        val iss = obj.optString("iss", "")
        val expSec = obj.optLong("exp", 0L)
        val nowSec = System.currentTimeMillis() / 1000L
        val ttlMin = (expSec - nowSec) / 60L
        val appMatch = sub.isNotBlank() && sub == expectedAppId
        val details = "JWT ok • appMatch=$appMatch • ttl=${ttlMin}m • iss=${iss.substringAfterLast('/')}"
        if (!appMatch) {
            false to "Token App ID mismatch! token.sub=$sub vs app=$expectedAppId"
        } else if (expSec > 0 && expSec <= nowSec) {
            false to "Token already expired (check phone date/time!). $details"
        } else if (headerJson != null && headerJson.contains("error")) {
            false to "Header error: $headerJson"
        } else {
            true to "Valid real App Check JWT! ($details)"
        }
    }.getOrElse {
        false to "Failed parsing App Check token: ${payloadJson.take(120)}"
    }
}

private fun decodeBase64Url(segment: String): String? = runCatching {
    val flags = android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
    String(android.util.Base64.decode(segment, flags), Charsets.UTF_8)
}.getOrNull()

fun clearAndRefreshAppCheckToken(
    context: Context,
    onResult: (ok: Boolean, message: String) -> Unit
) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val app = FirebaseApp.getInstance()
        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${app.persistenceKey}",
                Context.MODE_PRIVATE
            )
            val current = sanitizeToken(prefs.getString(DEBUG_SECRET_KEY, null))
            if (current != null) {
                prefs.edit().putString(DEBUG_SECRET_KEY, current).commit()
            }
        }
        appCheck.getAppCheckToken(true)
            .addOnSuccessListener { result ->
                val inspection = inspectJwtToken(result.token, app.options.applicationId)
                onResult(inspection.first, inspection.second)
            }
            .addOnFailureListener { err ->
                onResult(false, "Refresh failed: ${err.localizedMessage ?: err.javaClass.simpleName}")
            }
    } catch (e: Exception) {
        onResult(false, e.localizedMessage ?: e.javaClass.simpleName)
    }
}

private fun sanitizeToken(raw: String?): String? =
    raw?.trim()?.trim('"', '\'')?.takeIf { it.isNotBlank() }

fun getCachedTokenDiagnostic(context: Context, onResult: (String) -> Unit) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val app = FirebaseApp.getInstance()
        val expectedAppId = app.options.applicationId
        FirebaseAppCheck.getInstance().getAppCheckToken(false)
            .addOnSuccessListener { result ->
                val (_, detail) = inspectJwtToken(result.token, expectedAppId)
                onResult(detail)
            }
            .addOnFailureListener { err ->
                onResult("Cached token error: ${err.localizedMessage ?: err.javaClass.simpleName}")
            }
    } catch (e: Exception) {
        onResult("AppCheck error: ${e.localizedMessage ?: e.javaClass.simpleName}")
    }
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

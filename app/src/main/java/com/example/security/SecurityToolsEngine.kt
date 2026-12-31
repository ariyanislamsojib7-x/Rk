package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import kotlin.math.log2

data class NetworkSnapshot(
    val transport: String,
    val publicIp: String,
    val localAddresses: List<String>,
    val dnsServers: List<String>,
    val linkSpeedMbps: Int?,
    val downBandwidthKbps: Int,
    val upBandwidthKbps: Int,
    val isMetered: Boolean,
    val isVpnActive: Boolean,
    val securityNotes: List<String>
)

data class HeaderCheckResult(
    val url: String,
    val statusCode: Int,
    val isHttps: Boolean,
    val responseTimeMs: Long,
    val grade: String,
    val checks: List<Pair<String, Boolean>>,
    val details: List<Pair<String, String>>
)

data class PortCheckEntry(
    val port: Int,
    val service: String,
    val isOpen: Boolean,
    val latencyMs: Long
)

data class DevicePostureItem(
    val title: String,
    val status: String,
    val passed: Boolean,
    val advice: String
)

object SecurityToolsEngine {
    private val secureRandom = SecureRandom()

    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{}?"

    val SAFE_COMMON_PORTS: List<Pair<Int, String>> = listOf(
        22 to "SSH",
        53 to "DNS",
        80 to "HTTP",
        443 to "HTTPS",
        3000 to "Dev HTTP",
        8080 to "Alt HTTP",
        8443 to "Alt HTTPS"
    )

    fun generatePassword(
        length: Int,
        includeUpper: Boolean,
        includeLower: Boolean,
        includeDigits: Boolean,
        includeSymbols: Boolean
    ): Pair<String, Double> {
        val pool = buildString {
            if (includeUpper) append(UPPER)
            if (includeLower) append(LOWER)
            if (includeDigits) append(DIGITS)
            if (includeSymbols) append(SYMBOLS)
            if (isEmpty()) append(LOWER + DIGITS)
        }
        val clamped = length.coerceIn(8, 64)
        val chars = CharArray(clamped) { pool[secureRandom.nextInt(pool.length)] }
        val entropyBits = clamped * log2(pool.length.toDouble())
        return String(chars) to entropyBits
    }

    suspend fun inspectNetwork(context: Context): NetworkSnapshot = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val linkProps = cm?.getLinkProperties(activeNetwork)

        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }

        val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val isMetered = cm?.isActiveNetworkMetered == true
        val localIps = linkProps?.linkAddresses
            ?.mapNotNull { it.address?.hostAddress }
            ?.take(4)
            .orEmpty()
        val dns = linkProps?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?.take(4)
            .orEmpty()

        val linkSpeed = runCatching {
            if (transport == "Wi-Fi") {
                val wm = context.applicationContext.getSystemService(WifiManager::class.java)
                @Suppress("DEPRECATION")
                wm?.connectionInfo?.linkSpeed?.takeIf { it > 0 }
            } else null
        }.getOrNull()

        val notes = buildList {
            if (caps == null) {
                add("No active internet connection detected.")
            } else {
                if (isVpn) add("VPN tunnel active — traffic is encapsulated.")
                else add("No VPN detected — avoid sensitive logins on public Wi-Fi.")
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    add("Android validated internet reachability.")
                } else {
                    add("Network may have captive portal or limited access.")
                }
                if (transport == "Wi-Fi") {
                    add("Confirm your router uses WPA2-AES or WPA3 encryption.")
                }
            }
        }

        val publicIp = runCatching {
            val conn = (URL("https://api.ipify.org?format=text").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            conn.inputStream.bufferedReader().use { it.readText().trim() }
                .takeIf { it.isNotBlank() && it.length < 48 } ?: "Unavailable"
        }.getOrElse { "Offline / blocked" }

        NetworkSnapshot(
            transport = transport,
            publicIp = publicIp,
            localAddresses = localIps,
            dnsServers = dns,
            linkSpeedMbps = linkSpeed,
            downBandwidthKbps = caps?.linkDownstreamBandwidthKbps ?: 0,
            upBandwidthKbps = caps?.linkUpstreamBandwidthKbps ?: 0,
            isMetered = isMetered,
            isVpnActive = isVpn,
            securityNotes = notes
        )
    }

    suspend fun checkPassiveSecurityHeaders(rawUrl: String): Result<HeaderCheckResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawUrl.trim()
            require(trimmed.isNotEmpty()) { "Enter a website URL to inspect." }
            val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
            val url = URL(normalized)
            val host = url.host
            require(!host.isNullOrBlank()) { "Invalid URL host." }

            val start = System.currentTimeMillis()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 7000
                readTimeout = 7000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TASFIA-AI-DefensiveHeaderCheck/1.0")
            }
            val code = conn.responseCode
            val elapsed = System.currentTimeMillis() - start
            val finalHttps = conn.url.protocol.equals("https", ignoreCase = true)

            fun hasHeader(name: String): String? =
                conn.headerFields.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
                    ?.value?.firstOrNull()?.takeIf { it.isNotBlank() }

            val hsts = hasHeader("Strict-Transport-Security")
            val csp = hasHeader("Content-Security-Policy")
            val xfo = hasHeader("X-Frame-Options")
            val xcto = hasHeader("X-Content-Type-Options")
            val referrer = hasHeader("Referrer-Policy")
            val perms = hasHeader("Permissions-Policy")
            val server = hasHeader("Server")

            conn.disconnect()

            val checks = listOf(
                "HTTPS / TLS Transport" to finalHttps,
                "HSTS (Strict-Transport-Security)" to (hsts != null),
                "CSP (Content-Security-Policy)" to (csp != null),
                "Clickjacking Guard (X-Frame-Options)" to (xfo != null),
                "MIME Sniff Guard (X-Content-Type-Options)" to (xcto != null),
                "Referrer-Policy" to (referrer != null),
                "Permissions-Policy" to (perms != null)
            )
            val score = checks.count { it.second }
            val grade = when {
                !finalHttps -> "F"
                score >= 6 -> "A"
                score >= 5 -> "B"
                score >= 3 -> "C"
                score >= 2 -> "D"
                else -> "E"
            }

            val details = buildList {
                add("Final URL" to conn.url.toString())
                server?.let { add("Server Header" to it) }
                hsts?.let { add("HSTS" to it.take(80)) }
                referrer?.let { add("Referrer-Policy" to it.take(60)) }
                xfo?.let { add("X-Frame-Options" to it.take(40)) }
                xcto?.let { add("X-Content-Type-Options" to it.take(40)) }
            }

            HeaderCheckResult(
                url = normalized,
                statusCode = code,
                isHttps = finalHttps,
                responseTimeMs = elapsed,
                grade = grade,
                checks = checks,
                details = details
            )
        }
    }

    suspend fun checkAuthorizedPorts(hostInput: String): Result<List<PortCheckEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val host = hostInput.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore(':')
            require(host.isNotBlank()) { "Enter a valid authorized hostname or IP." }
            // Resolve first to fail fast on invalid hosts
            val address = InetAddress.getByName(host)
            SAFE_COMMON_PORTS.map { (port, service) ->
                val start = System.currentTimeMillis()
                val open = runCatching {
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(address, port), 1200)
                        true
                    }
                }.getOrDefault(false)
                val elapsed = System.currentTimeMillis() - start
                PortCheckEntry(port = port, service = service, isOpen = open, latencyMs = elapsed)
            }
        }
    }

    suspend fun resolveDns(hostInput: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val host = hostInput.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore(':')
            require(host.isNotBlank()) { "Enter a hostname." }
            InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.distinct()
        }
    }

    fun scanDevicePosture(
        context: Context,
        accessibilityEnabled: Boolean,
        notificationListenerEnabled: Boolean
    ): List<DevicePostureItem> {
        val km = context.getSystemService(KeyguardManager::class.java)
        val screenLockSecure = km?.isDeviceSecure == true

        val devEnabled = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        }.getOrDefault(false)

        val adbEnabled = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        }.getOrDefault(false)

        val canInstallUnknown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else false

        val patchLevel = Build.VERSION.SECURITY_PATCH.ifBlank { "Unknown" }

        return listOf(
            DevicePostureItem(
                title = "Screen Lock Protection",
                status = if (screenLockSecure) "PIN/Biometric ON" else "No Lock Set",
                passed = screenLockSecure,
                advice = if (screenLockSecure) "Device storage is protected behind lock screen." else "Set a strong PIN, pattern, or biometric lock."
            ),
            DevicePostureItem(
                title = "USB Debugging (ADB)",
                status = if (adbEnabled) "Enabled" else "Disabled",
                passed = !adbEnabled,
                advice = if (adbEnabled) "Disable USB debugging when not actively developing." else "Protected against unauthorized USB shell access."
            ),
            DevicePostureItem(
                title = "Developer Options",
                status = if (devEnabled) "Visible / ON" else "OFF",
                passed = !devEnabled,
                advice = if (devEnabled) "Keep Developer Options off for daily security." else "Standard consumer security posture active."
            ),
            DevicePostureItem(
                title = "Unknown App Installs (Tasfiya Ai)",
                status = if (canInstallUnknown) "Allowed" else "Blocked",
                passed = !canInstallUnknown,
                advice = if (canInstallUnknown) "Only install APKs built from trusted repos." else "Sideloading blocked until explicitly allowed."
            ),
            DevicePostureItem(
                title = "Android Security Patch",
                status = patchLevel,
                passed = patchLevel >= "2024-01-01",
                advice = "Keep Android system updates current to patch vulnerabilities."
            ),
            DevicePostureItem(
                title = "Elevated Assistant Access",
                status = "A11y: ${if (accessibilityEnabled) "ON" else "OFF"} • Notif: ${if (notificationListenerEnabled) "ON" else "OFF"}",
                passed = true,
                advice = "Passwords, OTPs, and payment screens are never read or stored."
            )
        )
    }

    val ETHICAL_SECURITY_GUIDES: List<Pair<String, String>> = listOf(
        "Authorized Scope Rule" to "Always obtain explicit written permission before testing any host, app, or network you do not personally own.",
        "OWASP Top 10 Overview" to "Focus defense on Broken Access Control, Cryptographic Failures, Injection, Security Misconfiguration, and Vulnerable Dependencies.",
        "Strong Authentication" to "Use 16+ character unique passwords with a password manager and enable app-based 2FA/passkeys on email, banking, and GitHub.",
        "Wi-Fi Defense Basics" to "Disable WPS, switch routers to WPA2-AES or WPA3, change default admin credentials, and use VPN on untrusted public hotspots.",
        "Phishing & Link Hygiene" to "Inspect exact domain spellings before logging in, verify unexpected OTP requests, and never share recovery codes.",
        "HTTP Security Headers" to "Production websites should enforce HTTPS with HSTS, strict CSP, X-Content-Type-Options: nosniff, and X-Frame-Options."
    )
}

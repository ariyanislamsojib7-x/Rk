package com.example.utils

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class SpeedTestResult(
    val pingMs: Long,
    val downloadMbps: Double,
    val bytesDownloaded: Long,
    val durationSec: Double
)

data class DetailedDeviceSpecs(
    val manufacturer: String,
    val model: String,
    val brand: String,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String,
    val abis: String,
    val cpuCores: Int,
    val batteryPercent: Int,
    val batteryTempC: Float,
    val batteryVoltageMv: Int,
    val batteryHealth: String,
    val batteryTech: String,
    val chargeSource: String,
    val storageUsedGb: Float,
    val storageTotalGb: Float,
    val ramUsedGb: Float,
    val ramTotalGb: Float
)

object DeviceUtilitiesEngine {

    suspend fun runSpeedTest(
        onProgress: (String, Double) -> Unit = { _, _ -> }
    ): Result<SpeedTestResult> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress("Measuring latency…", 0.0)
            val pingStart = System.currentTimeMillis()
            val pingConn = (URL("https://speed.cloudflare.com/__down?bytes=1024").openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Cache-Control", "no-cache")
            }
            pingConn.inputStream.use { it.readBytes() }
            val pingMs = (System.currentTimeMillis() - pingStart).coerceAtLeast(1L)
            pingConn.disconnect()

            onProgress("Testing download speed…", 0.0)
            // Download 5 MB sample (or stop cleanly after 8 seconds for data efficiency)
            val dlConn = (URL("https://speed.cloudflare.com/__down?bytes=5000000").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Cache-Control", "no-cache")
            }
            val startNs = System.nanoTime()
            var totalBytes = 0L
            val buf = ByteArray(16 * 1024)
            dlConn.inputStream.use { stream ->
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    totalBytes += read
                    val elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000.0
                    if (elapsedSec > 0.25) {
                        val liveMbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                        onProgress("Downloading…", liveMbps)
                    }
                    if (elapsedSec >= 8.0) break
                }
            }
            val durationSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            dlConn.disconnect()
            val mbps = (totalBytes * 8.0) / (durationSec * 1_000_000.0)
            SpeedTestResult(
                pingMs = pingMs,
                downloadMbps = mbps,
                bytesDownloaded = totalBytes,
                durationSec = durationSec
            )
        }
    }

    fun collectDetailedSpecs(context: Context): DetailedDeviceSpecs {
        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
        val tempC = (batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val voltageMv = batIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tech = batIntent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty().ifBlank { "Li-ion" }
        val health = when (batIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }
        val chargeSource = when (batIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "On Battery"
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.totalBytes / (1024f * 1024f * 1024f)
        val freeStorage = stat.availableBytes / (1024f * 1024f * 1024f)

        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRam = memInfo.totalMem / (1024f * 1024f * 1024f)
        val freeRam = memInfo.availMem / (1024f * 1024f * 1024f)

        return DetailedDeviceSpecs(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            brand = Build.BRAND.replaceFirstChar { it.uppercase() },
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unknown" },
            abis = Build.SUPPORTED_ABIS.joinToString(", "),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            batteryPercent = pct,
            batteryTempC = tempC,
            batteryVoltageMv = voltageMv,
            batteryHealth = health,
            batteryTech = tech,
            chargeSource = chargeSource,
            storageUsedGb = (totalStorage - freeStorage).coerceAtLeast(0f),
            storageTotalGb = totalStorage,
            ramUsedGb = (totalRam - freeRam).coerceAtLeast(0f),
            ramTotalGb = totalRam
        )
    }

    fun recordingsDir(context: Context): File = File(context.filesDir, "recordings").apply { mkdirs() }
}

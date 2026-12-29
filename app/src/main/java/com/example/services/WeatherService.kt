package com.example.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WeatherCityPreset(
    val name: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val timezone: String
)

data class LiveWeather(
    val city: String,
    val country: String,
    val tempCelsius: Int,
    val feelsLikeCelsius: Int,
    val humidityPercent: Int,
    val windKmh: Int,
    val condition: String,
    val timezone: String
)

object WeatherService {
    val PRESET_CITIES = listOf(
        WeatherCityPreset("Dhaka", "Bangladesh", 23.8103, 90.4125, "Asia/Dhaka"),
        WeatherCityPreset("Chattogram", "Bangladesh", 22.3569, 91.7832, "Asia/Dhaka"),
        WeatherCityPreset("Sylhet", "Bangladesh", 24.8949, 91.8687, "Asia/Dhaka"),
        WeatherCityPreset("Rajshahi", "Bangladesh", 24.3745, 88.6042, "Asia/Dhaka"),
        WeatherCityPreset("Khulna", "Bangladesh", 22.8456, 89.5403, "Asia/Dhaka"),
        WeatherCityPreset("Kolkata", "India", 22.5726, 88.3639, "Asia/Kolkata"),
        WeatherCityPreset("New Delhi", "India", 28.6139, 77.2090, "Asia/Kolkata"),
        WeatherCityPreset("Riyadh", "Saudi Arabia", 24.7136, 46.6753, "Asia/Riyadh"),
        WeatherCityPreset("Makkah", "Saudi Arabia", 21.3891, 39.8579, "Asia/Riyadh"),
        WeatherCityPreset("Dubai", "UAE", 25.2048, 55.2708, "Asia/Dubai"),
        WeatherCityPreset("Kuala Lumpur", "Malaysia", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        WeatherCityPreset("Singapore", "Singapore", 1.3521, 103.8198, "Asia/Singapore"),
        WeatherCityPreset("London", "UK", 51.5072, -0.1276, "Europe/London"),
        WeatherCityPreset("New York", "USA", 40.7128, -74.0060, "America/New_York"),
        WeatherCityPreset("Toronto", "Canada", 43.6532, -79.3832, "America/Toronto"),
        WeatherCityPreset("Istanbul", "Turkey", 41.0082, 28.9784, "Europe/Istanbul"),
        WeatherCityPreset("Tokyo", "Japan", 35.6762, 139.6503, "Asia/Tokyo"),
        WeatherCityPreset("Sydney", "Australia", -33.8688, 151.2093, "Australia/Sydney"),
        WeatherCityPreset("Berlin", "Germany", 52.5200, 13.4050, "Europe/Berlin"),
        WeatherCityPreset("Cairo", "Egypt", 30.0444, 31.2357, "Africa/Cairo")
    )

    suspend fun searchCities(query: String): List<WeatherCityPreset> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = URL("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=12&language=en&format=json")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val results = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until results.length()) {
                        val obj = results.getJSONObject(i)
                        val name = obj.optString("name", "").trim()
                        val country = obj.optString("country", "").trim()
                        val tz = obj.optString("timezone", "Asia/Dhaka").ifBlank { "Asia/Dhaka" }
                        if (name.isNotEmpty()) {
                            add(
                                WeatherCityPreset(
                                    name = name,
                                    country = country.ifBlank { tz.substringBefore("/") },
                                    lat = obj.getDouble("latitude"),
                                    lon = obj.getDouble("longitude"),
                                    timezone = tz
                                )
                            )
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchCurrentWeather(
        city: String,
        country: String,
        lat: Double,
        lon: Double,
        fallbackTimezone: String = "Asia/Dhaka"
    ): LiveWeather? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code&timezone=auto"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val tz = root.optString("timezone", fallbackTimezone).ifBlank { fallbackTimezone }
                val current = root.getJSONObject("current")
                val temp = current.getDouble("temperature_2m").toInt()
                val feels = current.optDouble("apparent_temperature", temp.toDouble()).toInt()
                val humidity = current.optInt("relative_humidity_2m", 0)
                val wind = current.optDouble("wind_speed_10m", 0.0).toInt()
                val code = current.optInt("weather_code", 0)
                LiveWeather(
                    city = city,
                    country = country,
                    tempCelsius = temp,
                    feelsLikeCelsius = feels,
                    humidityPercent = humidity,
                    windKmh = wind,
                    condition = wmoLabel(code),
                    timezone = tz
                )
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun wmoLabel(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2 -> "Partly Cloudy"
        3 -> "Cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Fair"
    }
}

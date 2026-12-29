package com.example.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherCityPreset(
    val name: String,
    val lat: Double,
    val lon: Double
)

data class LiveWeather(
    val city: String,
    val tempCelsius: Int,
    val condition: String
)

object WeatherService {
    val PRESET_CITIES = listOf(
        WeatherCityPreset("Dhaka", 23.8103, 90.4125),
        WeatherCityPreset("Chattogram", 22.3569, 91.7832),
        WeatherCityPreset("Sylhet", 24.8949, 91.8687),
        WeatherCityPreset("Rajshahi", 24.3745, 88.6042),
        WeatherCityPreset("Khulna", 22.8456, 89.5403),
        WeatherCityPreset("Barishal", 22.7010, 90.3535),
        WeatherCityPreset("Rangpur", 25.7439, 89.2752),
        WeatherCityPreset("Mymensingh", 24.7471, 90.4203),
        WeatherCityPreset("Kolkata", 22.5726, 88.3639),
        WeatherCityPreset("Dubai", 25.2048, 55.2708),
        WeatherCityPreset("London", 51.5072, -0.1276)
    )

    suspend fun fetchCurrentWeather(city: String, lat: Double, lon: Double): LiveWeather? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto"
                )
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val current = JSONObject(body).getJSONObject("current")
                    val temp = current.getDouble("temperature_2m").toInt()
                    val code = current.optInt("weather_code", 0)
                    LiveWeather(city = city, tempCelsius = temp, condition = wmoLabel(code))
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

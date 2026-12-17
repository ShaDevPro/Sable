package com.dualphone.app.feature.widget

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Météo du widget sans clé d'API : Open-Meteo pour la température, le code
 * temps, l'humidité, le vent et le jour/nuit ; Nominatim (OSM) pour le nom
 * de ville, dans la langue de l'appareil. Un appel par source, à chaque
 * cycle de 30 minutes.
 */
object WeatherClient {

    data class Now(
        val temp: Int,
        val code: Int,
        val isDay: Boolean,
        val humidity: Int?,
        val windKmh: Int?,
        val city: String?,
    )

    suspend fun fetch(latitude: Double, longitude: Double, localeTag: String): Now? =
        withContext(Dispatchers.IO) {
            val current = currentConditions(latitude, longitude) ?: return@withContext null
            val city = runCatching { reverseCity(latitude, longitude, localeTag) }.getOrNull()
            Now(
                temp = current.first,
                code = current.second,
                isDay = current.third,
                humidity = current.fourth,
                windKmh = current.fifth,
                city = city,
            )
        }

    /**
     * Position de secours par IP (ipwho.is, HTTPS, sans clé) : quand le GPS
     * ou la localisation réseau sont désactivés, la météo s'affiche quand
     * même — ville approximative du réseau, suffisante pour le widget.
     */
    suspend fun ipLocation(): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        val body = runCatching { httpGet("https://ipwho.is/") }.getOrNull() ?: return@withContext null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        if (!json.optBoolean("success", false)) return@withContext null
        val latitude = json.optDouble("latitude", Double.NaN)
        val longitude = json.optDouble("longitude", Double.NaN)
        if (latitude.isNaN() || longitude.isNaN()) null else latitude to longitude
    }

    private fun currentConditions(
        latitude: Double,
        longitude: Double,
    ): Quintuple? {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latitude&longitude=$longitude" +
            "&current=temperature_2m,relative_humidity_2m,is_day,weather_code,wind_speed_10m"
        val body = httpGet(url) ?: return null
        val current = JSONObject(body).optJSONObject("current") ?: return null
        val temperature = current.optDouble("temperature_2m", Double.NaN)
        val code = current.optInt("weather_code", Int.MIN_VALUE)
        if (temperature.isNaN() || code == Int.MIN_VALUE) return null
        val humidity = current.optInt("relative_humidity_2m", Int.MIN_VALUE)
            .takeIf { it in 0..100 }
        val wind = current.optDouble("wind_speed_10m", Double.NaN)
        return Quintuple(
            Math.round(temperature).toInt(),
            code,
            current.optInt("is_day", 1) == 1,
            humidity,
            if (wind.isNaN()) null else Math.round(wind).toInt(),
        )
    }

    private data class Quintuple(
        val first: Int,
        val second: Int,
        val third: Boolean,
        val fourth: Int?,
        val fifth: Int?,
    )

    private fun reverseCity(latitude: Double, longitude: Double, localeTag: String): String? {
        val url = "https://nominatim.openstreetmap.org/reverse" +
            "?lat=$latitude&lon=$longitude&format=jsonv2&zoom=12" +
            "&accept-language=${URLEncoder.encode(localeTag, "UTF-8")}"
        val body = httpGet(url) ?: return null
        val address = JSONObject(body).optJSONObject("address")
            ?: return JSONObject(body).optString("name").takeIf { it.isNotBlank() }
        return listOf("city", "town", "village", "municipality", "county")
            .firstNotNullOfOrNull { key -> address.optString(key).takeIf { it.isNotBlank() } }
    }

    private fun httpGet(url: String): String? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 5_000
            setRequestProperty("User-Agent", "DualPhoneAssistant/1.0 (weather widget)")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

package com.dualphone.app.feature.widget

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Météo du widget sans clé d'API, chaîne à la Halio : Open-Meteo pour les
 * conditions courantes ET le jour (min/max, probabilité de pluie), ville par
 * le Geocoder natif (instantané, dans la langue de l'appareil) avec repli
 * Nominatim puis le nom livré par la géoloc IP. Un appel par source, à chaque
 * cycle de 30 minutes.
 */
object WeatherClient {

    data class Now(
        val temp: Int,
        val code: Int,
        val isDay: Boolean,
        val humidity: Int?,
        val windKmh: Int?,
        val minTemp: Int?,
        val maxTemp: Int?,
        val rainProb: Int?,
        val city: String?,
        val forecast: List<DailyPoint>,
        val sunrise: Long = 0L,
        val sunset: Long = 0L,
    )

    /** Position + ville fournies en une seule requête par la géolocalisation IP. */
    data class IpPlace(
        val latitude: Double,
        val longitude: Double,
        val city: String?,
    )

    /** Un jour de prévision : date (epoch UTC du jour local), code WMO, min/max. */
    data class DailyPoint(
        val dayEpoch: Long,
        val code: Int,
        val maxTemp: Int,
        val minTemp: Int,
    )

    suspend fun fetch(
        context: Context,
        latitude: Double,
        longitude: Double,
        localeTag: String,
        ipCityHint: String? = null,
    ): Now? = withContext(Dispatchers.IO) {
        val current = currentConditions(latitude, longitude) ?: return@withContext null
        val city = reverseCity(context, latitude, longitude, localeTag, ipCityHint)
        Now(
            temp = current.temp,
            code = current.code,
            isDay = current.isDay,
            humidity = current.humidity,
            windKmh = current.windKmh,
            minTemp = current.minTemp,
            maxTemp = current.maxTemp,
            rainProb = current.rainProb,
            city = city,
            forecast = current.forecast,
            sunrise = current.sunrise,
            sunset = current.sunset,
        )
    }

    /**
     * Position de secours par IP (ipapi.co puis ipwho.is, HTTPS, sans clé) :
     * quand le GPS ou la localisation réseau sont désactivés, la météo
     * s'affiche quand même — ville approximative du réseau, suffisante pour
     * le widget. ipapi.co renvoie aussi la ville en une seule requête.
     */
    suspend fun ipLocation(): IpPlace? = withContext(Dispatchers.IO) {
        ipapiCo() ?: ipWhoIs()
    }

    private fun ipapiCo(): IpPlace? {
        val body = runCatching { httpGet("https://ipapi.co/json/") }.getOrNull() ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (json.optBoolean("error", false)) return null
        val latitude = json.optDouble("latitude", Double.NaN)
        val longitude = json.optDouble("longitude", Double.NaN)
        if (latitude.isNaN() || longitude.isNaN()) return null
        return IpPlace(latitude, longitude, json.optString("city").trim().takeIf { it.isNotBlank() })
    }

    private fun ipWhoIs(): IpPlace? {
        val body = runCatching { httpGet("https://ipwho.is/") }.getOrNull() ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!json.optBoolean("success", false)) return null
        val latitude = json.optDouble("latitude", Double.NaN)
        val longitude = json.optDouble("longitude", Double.NaN)
        if (latitude.isNaN() || longitude.isNaN()) return null
        return IpPlace(latitude, longitude, json.optString("city").trim().takeIf { it.isNotBlank() })
    }

    /** Résultat de recherche de ville (Nominatim) proposé à l'utilisateur. */
    data class CityResult(
        val name: String,
        val region: String?,
        val country: String?,
        val latitude: Double,
        val longitude: Double,
    )

    /**
     * Recherche de ville par le geocodage Nominatim (OSM, sans clé) : alimente
     * le choix manuel de localisation du widget quand la position IP est trop
     * éloignée. Appel bloquant : à lancer depuis un thread de fond. Chaque
     * requête porte un User-Agent conforme aux règles d'usage.
     */
    fun searchCity(query: String, localeTag: String): List<CityResult> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val url = "https://nominatim.openstreetmap.org/search" +
            "?q=${URLEncoder.encode(trimmed, "UTF-8")}" +
            "&format=jsonv2&limit=5&addressdetails=1" +
            "&accept-language=${URLEncoder.encode(localeTag, "UTF-8")}"
        val body = httpGet(url) ?: return emptyList()
        val array = runCatching { org.json.JSONArray(body) }.getOrNull()
            ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val latitude = item.optDouble("lat", Double.NaN)
                val longitude = item.optDouble("lon", Double.NaN)
                if (latitude.isNaN() || longitude.isNaN()) continue
                val address = item.optJSONObject("address")
                val name = listOfNotNull(
                    address?.optString("city")?.takeIf { it.isNotBlank() },
                    address?.optString("town")?.takeIf { it.isNotBlank() },
                    address?.optString("village")?.takeIf { it.isNotBlank() },
                    address?.optString("municipality")?.takeIf { it.isNotBlank() },
                    address?.optString("county")?.takeIf { it.isNotBlank() },
                    item.optString("name").takeIf { it.isNotBlank() },
                    item.optString("display_name").substringBefore(","),
                ).firstOrNull() ?: continue
                add(
                    CityResult(
                        name = name,
                        region = address?.optString("state")?.takeIf { it.isNotBlank() && it != name },
                        country = address?.optString("country")?.takeIf { it.isNotBlank() },
                        latitude = latitude,
                        longitude = longitude,
                    ),
                )
            }
        }.distinctBy { it.name.lowercase() to it.country }
    }

    private data class Conditions(
        val temp: Int,
        val code: Int,
        val isDay: Boolean,
        val humidity: Int?,
        val windKmh: Int?,
        val minTemp: Int?,
        val maxTemp: Int?,
        val rainProb: Int?,
        val forecast: List<DailyPoint>,
        val sunrise: Long = 0L,
        val sunset: Long = 0L,
    )

    private fun currentConditions(
        latitude: Double,
        longitude: Double,
    ): Conditions? {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latitude&longitude=$longitude" +
            "&current=temperature_2m,relative_humidity_2m,is_day,weather_code,wind_speed_10m" +
            "&daily=temperature_2m_min,temperature_2m_max,precipitation_probability_max,weather_code,sunrise,sunset" +
            "&forecast_days=7&timezone=auto"
        val body = httpGet(url) ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val current = json.optJSONObject("current") ?: return null
        val temperature = current.optDouble("temperature_2m", Double.NaN)
        val code = current.optInt("weather_code", Int.MIN_VALUE)
        if (temperature.isNaN() || code == Int.MIN_VALUE) return null
        val humidity = current.optInt("relative_humidity_2m", Int.MIN_VALUE)
            .takeIf { it in 0..100 }
        val wind = current.optDouble("wind_speed_10m", Double.NaN)
        val daily = json.optJSONObject("daily")
        val minTemp = daily?.optDouble("temperature_2m_min", Double.NaN)?.takeUnless { it.isNaN() }
        val maxTemp = daily?.optDouble("temperature_2m_max", Double.NaN)?.takeUnless { it.isNaN() }
        val rainProb = daily?.optJSONArray("precipitation_probability_max")
            ?.let { array -> array.optDouble(0, Double.NaN) }
            ?.takeUnless { it.isNaN() }
            ?.let { Math.round(it).toInt() }
            ?.takeIf { it in 0..100 }
        val forecast = parseDaily(daily)
        return Conditions(
            temp = Math.round(temperature).toInt(),
            code = code,
            isDay = current.optInt("is_day", 1) == 1,
            humidity = humidity,
            windKmh = if (wind.isNaN()) null else Math.round(wind).toInt(),
            minTemp = minTemp?.let { Math.round(it).toInt() },
            maxTemp = maxTemp?.let { Math.round(it).toInt() },
            rainProb = rainProb,
            forecast = forecast,
            sunrise = parseLocalTime(daily?.optJSONArray("sunrise")?.optString(0)),
            sunset = parseLocalTime(daily?.optJSONArray("sunset")?.optString(0)),
        )
    }

    /** Heure locale ISO (« 2026-12-17T07:52 ») → epoch seconde, 0 si absente. */
    private fun parseLocalTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return runCatching {
            java.time.LocalDateTime.parse(raw)
                .atZone(java.time.ZoneId.systemDefault()).toEpochSecond()
        }.getOrDefault(0L)
    }

    /** Semaine : 7 jours (date epoch, code WMO, max, min) depuis le bloc daily. */
    private fun parseDaily(daily: JSONObject?): List<DailyPoint> {
        daily ?: return emptyList()
        val days = daily.optJSONArray("time") ?: return emptyList()
        val codes = daily.optJSONArray("weather_code")
        val maxs = daily.optJSONArray("temperature_2m_max")
        val mins = daily.optJSONArray("temperature_2m_min")
        val points = mutableListOf<DailyPoint>()
        for (i in 0 until days.length()) {
            val day = days.optString(i).takeIf { it.isNotBlank() } ?: continue
            val epoch = runCatching {
                java.time.LocalDate.parse(day)
                    .atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
            }.getOrNull() ?: continue
            val dayCode = codes?.optInt(i, -1) ?: -1
            val dayMax = maxs?.optDouble(i, Double.NaN) ?: Double.NaN
            val dayMin = mins?.optDouble(i, Double.NaN) ?: Double.NaN
            if (dayCode < 0 || dayMax.isNaN() || dayMin.isNaN()) continue
            points.add(
                DailyPoint(
                    dayEpoch = epoch,
                    code = dayCode,
                    maxTemp = Math.round(dayMax).toInt(),
                    minTemp = Math.round(dayMin).toInt(),
                ),
            )
        }
        return points.take(7)
    }

    /**
     * Ville : Geocoder natif d'abord (instantané, localisé, sans réseau),
     * repli Nominatim (OSM), dernier recours le nom fourni par la géoloc IP.
     */
    private fun reverseCity(
        context: Context,
        latitude: Double,
        longitude: Double,
        localeTag: String,
        ipCityHint: String?,
    ): String? {
        nativeGeocode(context, latitude, longitude)?.let { return it }
        nominatimCity(latitude, longitude, localeTag)?.let { return it }
        return ipCityHint
    }

    @Suppress("DEPRECATION")
    private fun nativeGeocode(context: Context, latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        return runCatching {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(latitude, longitude, 1)
            val address = addresses?.firstOrNull() ?: return null
            listOf(address.locality, address.subAdminArea, address.adminArea)
                .firstOrNull { !it.isNullOrBlank() }
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun nominatimCity(latitude: Double, longitude: Double, localeTag: String): String? {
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
            setRequestProperty("User-Agent", "SableAssistant/1.0 (weather widget)")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

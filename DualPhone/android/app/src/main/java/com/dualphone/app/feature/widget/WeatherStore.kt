package com.dualphone.app.feature.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Cache du widget : dernière météo complète affichée instantanément,
 * pendant que le rafraîchissement (toutes les 30 min, ou à la demande)
 * va chercher les données fraîches. Conserve aussi les lieux choisis par
 * l'utilisateur (multi-villes) : le lieu actif remplace la géoloc IP quand
 * le service de localisation est coupé.
 */
object WeatherStore {

    data class Snapshot(
        val temp: Int?,
        val code: Int?,
        val isDay: Boolean,
        val humidity: Int?,
        val windKmh: Int?,
        val minTemp: Int?,
        val maxTemp: Int?,
        val rainProb: Int?,
        val city: String?,
        val updatedAt: Long,
        val forecast: List<WeatherClient.DailyPoint>,
        val sunrise: Long = 0L,
        val sunset: Long = 0L,
    )

    /** Lieu choisi par l'utilisateur dans la recherche du widget. */
    data class ManualPlace(
        val city: String,
        val latitude: Double,
        val longitude: Double,
    )

    private const val FILE = "assistant_widget"

    fun load(context: Context): Snapshot {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return Snapshot(
            temp = prefs.getInt(KEY_TEMP, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            code = prefs.getInt(KEY_CODE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            isDay = prefs.getInt(KEY_IS_DAY, 1) == 1,
            humidity = prefs.getInt(KEY_HUMIDITY, Int.MIN_VALUE).takeIf { it in 0..100 },
            windKmh = prefs.getInt(KEY_WIND, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            minTemp = prefs.getInt(KEY_TEMP_MIN, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            maxTemp = prefs.getInt(KEY_TEMP_MAX, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            rainProb = prefs.getInt(KEY_RAIN, Int.MIN_VALUE).takeIf { it in 0..100 },
            city = prefs.getString(KEY_CITY, null),
            updatedAt = prefs.getLong(KEY_UPDATED, 0L),
            forecast = parseForecast(prefs.getString(KEY_FORECAST, null)),
            sunrise = prefs.getLong(KEY_SUNRISE, 0L),
            sunset = prefs.getLong(KEY_SUNSET, 0L),
        )
    }

    fun save(context: Context, snapshot: Snapshot) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().apply {
            if (snapshot.temp != null) putInt(KEY_TEMP, snapshot.temp) else remove(KEY_TEMP)
            if (snapshot.code != null) putInt(KEY_CODE, snapshot.code) else remove(KEY_CODE)
            putInt(KEY_IS_DAY, if (snapshot.isDay) 1 else 0)
            if (snapshot.humidity != null) putInt(KEY_HUMIDITY, snapshot.humidity) else remove(KEY_HUMIDITY)
            if (snapshot.windKmh != null) putInt(KEY_WIND, snapshot.windKmh) else remove(KEY_WIND)
            if (snapshot.minTemp != null) putInt(KEY_TEMP_MIN, snapshot.minTemp) else remove(KEY_TEMP_MIN)
            if (snapshot.maxTemp != null) putInt(KEY_TEMP_MAX, snapshot.maxTemp) else remove(KEY_TEMP_MAX)
            if (snapshot.rainProb != null) putInt(KEY_RAIN, snapshot.rainProb) else remove(KEY_RAIN)
            if (snapshot.city != null) putString(KEY_CITY, snapshot.city) else remove(KEY_CITY)
            putLong(KEY_UPDATED, snapshot.updatedAt)
            if (snapshot.forecast.isNotEmpty()) {
                putString(KEY_FORECAST, encodeForecast(snapshot.forecast))
            } else {
                remove(KEY_FORECAST)
            }
            putLong(KEY_SUNRISE, snapshot.sunrise)
            putLong(KEY_SUNSET, snapshot.sunset)
            apply()
        }
    }

    private fun encodeForecast(points: List<WeatherClient.DailyPoint>): String {
        val array = JSONArray()
        points.forEach { point ->
            array.put(
                JSONObject()
                    .put("d", point.dayEpoch)
                    .put("c", point.code)
                    .put("x", point.maxTemp)
                    .put("n", point.minTemp),
            )
        }
        return array.toString()
    }

    private fun parseForecast(raw: String?): List<WeatherClient.DailyPoint> {
        raw ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(
                    WeatherClient.DailyPoint(
                        dayEpoch = item.optLong("d"),
                        code = item.optInt("c"),
                        maxTemp = item.optInt("x"),
                        minTemp = item.optInt("n"),
                    ),
                )
            }
        }
    }

    /* ---------- Lieux enregistrés (multi-villes) ---------- */

    fun loadPlaces(context: Context): List<ManualPlace> {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PLACES, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                val lat = item.optDouble("lat", Double.NaN)
                val lon = item.optDouble("lon", Double.NaN)
                if (name.isEmpty() || lat.isNaN() || lon.isNaN()) continue
                add(ManualPlace(name, lat, lon))
            }
        }
    }

    fun savePlaces(context: Context, places: List<ManualPlace>) {
        val array = JSONArray()
        places.forEach { place ->
            array.put(
                JSONObject()
                    .put("name", place.city)
                    .put("lat", place.latitude)
                    .put("lon", place.longitude),
            )
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_PLACES, array.toString())
            .apply()
    }

    fun setActivePlace(context: Context, index: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt(KEY_ACTIVE_PLACE, index)
            .apply()
    }

    fun activePlaceIndex(context: Context): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_ACTIVE_PLACE, -1)

    /** Lieu actif, ou le premier enregistré si l'index a dérivé, sinon null. */
    fun activePlace(context: Context): ManualPlace? {
        val places = loadPlaces(context)
        if (places.isEmpty()) return null
        val index = activePlaceIndex(context)
        return places.getOrNull(index) ?: places.first()
    }

    /* ---------- Compat ancienne API mono-ville ---------- */

    fun loadManual(context: Context): ManualPlace? = activePlace(context)

    fun saveManual(context: Context, place: ManualPlace) {
        val places = loadPlaces(context).toMutableList()
        places.removeAll { it.city.equals(place.city, ignoreCase = true) }
        places.add(0, place)
        if (places.size > 8) places.subList(8, places.size).clear()
        savePlaces(context, places)
        setActivePlace(context, 0)
    }

    fun clearManual(context: Context) {
        val places = loadPlaces(context).toMutableList()
        val index = activePlaceIndex(context)
        if (index in places.indices) {
            places.removeAt(index)
            savePlaces(context, places)
            setActivePlace(context, if (places.isEmpty()) -1 else index.coerceAtMost(places.size - 1))
        }
    }

    private const val KEY_TEMP = "temp"
    private const val KEY_CODE = "code"
    private const val KEY_IS_DAY = "is_day"
    private const val KEY_HUMIDITY = "humidity"
    private const val KEY_WIND = "wind"
    private const val KEY_TEMP_MIN = "temp_min"
    private const val KEY_TEMP_MAX = "temp_max"
    private const val KEY_RAIN = "rain_prob"
    private const val KEY_CITY = "city"
    private const val KEY_UPDATED = "updated_at"
    private const val KEY_FORECAST = "forecast_week"
    private const val KEY_PLACES = "manual_places"
    private const val KEY_ACTIVE_PLACE = "active_place"
    private const val KEY_SUNRISE = "sunrise"
    private const val KEY_SUNSET = "sunset"
}

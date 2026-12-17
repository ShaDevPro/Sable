package com.dualphone.app.feature.widget

import android.content.Context

/**
 * Cache du widget : dernière météo complète affichée instantanément,
 * pendant que le rafraîchissement (toutes les 30 min, ou à la demande)
 * va chercher les données fraîches.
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
    )

    private const val FILE = "assistant_widget"

    /**
     * Ville choisie par l'utilisateur dans la recherche du widget : prime sur
     * la géolocalisation IP quand le service de localisation est coupé, et
     * sert de repli fiable quand aucun fix n'est disponible.
     */
    data class ManualPlace(
        val city: String,
        val latitude: Double,
        val longitude: Double,
    )

    fun loadManual(context: Context): ManualPlace? {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val city = prefs.getString(KEY_MANUAL_CITY, null)?.trim().orEmpty()
        if (city.isEmpty()) return null
        val latitude = Double.fromBits(prefs.getLong(KEY_MANUAL_LAT, 0L))
        val longitude = Double.fromBits(prefs.getLong(KEY_MANUAL_LON, 0L))
        if (latitude == 0.0 && longitude == 0.0) return null
        return ManualPlace(city, latitude, longitude)
    }

    fun saveManual(context: Context, place: ManualPlace) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_MANUAL_CITY, place.city)
            .putLong(KEY_MANUAL_LAT, place.latitude.toRawBits())
            .putLong(KEY_MANUAL_LON, place.longitude.toRawBits())
            .apply()
    }

    fun clearManual(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .remove(KEY_MANUAL_CITY)
            .remove(KEY_MANUAL_LAT)
            .remove(KEY_MANUAL_LON)
            .apply()
    }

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
            apply()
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
    private const val KEY_MANUAL_CITY = "manual_city"
    private const val KEY_MANUAL_LAT = "manual_lat"
    private const val KEY_MANUAL_LON = "manual_lon"
}

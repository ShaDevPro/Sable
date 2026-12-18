package com.dualphone.app.feature.widget

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.view.View
import android.widget.RemoteViews
import com.dualphone.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Widget « Assistant » premium : date/jour, heure bicolore (TextClock —
 * toujours juste sans code), assistant compact, météo complète aux icônes
 * colorées, chip « choisir la ville » ouvrant [WeatherLocationActivity], et
 * prévisions de la semaine en bas. Un appui ailleurs ouvre le dialogue vocal.
 *
 * États de la zone météo :
 * 1. Permission absente → pill « Activer la météo » (demande la permission).
 * 2. Permission accordée → météo affichée : position auto si le service de
 *    localisation est actif, sinon le lieu choisi (multi-villes) puis l'IP.
 */
class AssistantWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, render(context))
        WeatherRefreshWorker.enqueuePeriodic(context)
        WeatherRefreshWorker.enqueueNow(context)
    }

    override fun onEnabled(context: Context) {
        // Premier widget posé : lance la météo immédiatement sans attendre
        // le prochain cycle, pour un affichage dès la première minute.
        WeatherRefreshWorker.enqueueNow(context)
    }

    companion object {
        /** Couleurs des libellés jour de la semaine (aujourd'hui accentué). */
        private val WEEK_TODAY_COLOR = 0xFF3DDC97.toInt()
        private val WEEK_DAY_COLOR = 0xFF9FB7AA.toInt()

        fun render(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_assistant)
            views.setOnClickPendingIntent(R.id.widget_root, assistantIntent(context))
            views.setOnClickPendingIntent(R.id.widget_weather_content, assistantIntent(context))
            views.setOnClickPendingIntent(R.id.widget_city_picker, weatherLocationIntent(context))
            val permitted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (!permitted) {
                views.setViewVisibility(R.id.widget_weather_content, View.GONE)
                views.setViewVisibility(R.id.widget_week, View.GONE)
                views.setViewVisibility(R.id.widget_weather_enable, View.VISIBLE)
                views.setTextViewText(R.id.widget_weather_enable, context.getString(R.string.widget_weather_enable))
                views.setOnClickPendingIntent(R.id.widget_weather_enable, weatherLocationIntent(context))
            } else {
                views.setViewVisibility(R.id.widget_weather_enable, View.GONE)
                renderWeather(views, context)
            }
            return views
        }

        private fun renderWeather(views: RemoteViews, context: Context) {
            views.setViewVisibility(R.id.widget_weather_content, View.VISIBLE)
            val snapshot = WeatherStore.load(context)
            if (snapshot.temp == null) {
                views.setTextViewText(R.id.widget_city, context.getString(R.string.widget_weather_pending))
                views.setTextViewText(R.id.widget_condition, "")
                views.setViewVisibility(R.id.widget_week, View.GONE)
                views.setViewVisibility(R.id.widget_sun_footer, View.GONE)
                return
            }
            val code = snapshot.code ?: 3
            views.setImageViewResource(R.id.widget_weather_icon, iconRes(code, snapshot.isDay))
            views.setTextViewText(R.id.widget_temp, context.getString(R.string.widget_temp_value, snapshot.temp))
            views.setTextViewText(R.id.widget_city, snapshot.city?.takeIf { it.isNotBlank() } ?: "")
            views.setTextViewText(R.id.widget_condition, context.getString(conditionRes(code)))
            snapshot.windKmh?.let { wind ->
                views.setTextViewText(R.id.widget_wind, context.getString(R.string.widget_wind_value, wind))
            }
            snapshot.humidity?.let { humidity ->
                views.setTextViewText(R.id.widget_humidity, context.getString(R.string.widget_humidity_value, humidity))
            }
            val minTemp = snapshot.minTemp
            val maxTemp = snapshot.maxTemp
            if (minTemp != null && maxTemp != null) {
                views.setViewVisibility(R.id.widget_temp_range, View.VISIBLE)
                views.setTextViewText(R.id.widget_temp_max, context.getString(R.string.widget_temp_value, maxTemp))
                views.setTextViewText(R.id.widget_temp_min, context.getString(R.string.widget_temp_value, minTemp))
            } else {
                views.setViewVisibility(R.id.widget_temp_range, View.GONE)
            }
            snapshot.rainProb?.let { rain ->
                views.setViewVisibility(R.id.widget_rain_group, View.VISIBLE)
                views.setTextViewText(R.id.widget_rain, context.getString(R.string.widget_rain_value, rain))
            } ?: views.setViewVisibility(R.id.widget_rain_group, View.GONE)
            renderWeek(views, context, snapshot.forecast)
            renderSunLine(views, snapshot.sunrise, snapshot.sunset)
        }

        /** Ligne soleil du bas : lever / coucher du jour, masquée sans données. */
        private fun renderSunLine(views: RemoteViews, sunrise: Long, sunset: Long) {
            if (sunrise <= 0L || sunset <= 0L) {
                views.setViewVisibility(R.id.widget_sun_footer, View.GONE)
                return
            }
            val format = SimpleDateFormat("HH:mm", Locale.getDefault())
            views.setViewVisibility(R.id.widget_sun_footer, View.VISIBLE)
            views.setTextViewText(R.id.widget_sunrise, format.format(Date(sunrise * 1000)))
            views.setTextViewText(R.id.widget_sunset, format.format(Date(sunset * 1000)))
        }

        /** Bande des 7 jours : jour abrégé, icône colorée, max/min. */
        private fun renderWeek(
            views: RemoteViews,
            context: Context,
            forecast: List<WeatherClient.DailyPoint>,
        ) {
            if (forecast.isEmpty()) {
                views.setViewVisibility(R.id.widget_week, View.GONE)
                return
            }
            views.setViewVisibility(R.id.widget_week, View.VISIBLE)
            val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())
            for (i in 0 until 7) {
                val columnId = when (i) {
                    0 -> R.id.wd_col_0; 1 -> R.id.wd_col_1; 2 -> R.id.wd_col_2
                    3 -> R.id.wd_col_3; 4 -> R.id.wd_col_4; 5 -> R.id.wd_col_5
                    else -> R.id.wd_col_6
                }
                val point = forecast.getOrNull(i)
                if (point == null) {
                    views.setViewVisibility(columnId, View.INVISIBLE)
                    continue
                }
                views.setViewVisibility(columnId, View.VISIBLE)
                // Carte du jour : fond accentué + libellé vert pour aujourd'hui.
                views.setInt(
                    columnId,
                    "setBackgroundResource",
                    if (i == 0) R.drawable.widget_week_card_today else R.drawable.widget_week_card,
                )
                val dayId = when (i) {
                    0 -> R.id.wd_day_0; 1 -> R.id.wd_day_1; 2 -> R.id.wd_day_2
                    3 -> R.id.wd_day_3; 4 -> R.id.wd_day_4; 5 -> R.id.wd_day_5
                    else -> R.id.wd_day_6
                }
                val iconId = when (i) {
                    0 -> R.id.wd_icon_0; 1 -> R.id.wd_icon_1; 2 -> R.id.wd_icon_2
                    3 -> R.id.wd_icon_3; 4 -> R.id.wd_icon_4; 5 -> R.id.wd_icon_5
                    else -> R.id.wd_icon_6
                }
                val maxId = when (i) {
                    0 -> R.id.wd_max_0; 1 -> R.id.wd_max_1; 2 -> R.id.wd_max_2
                    3 -> R.id.wd_max_3; 4 -> R.id.wd_max_4; 5 -> R.id.wd_max_5
                    else -> R.id.wd_max_6
                }
                val minId = when (i) {
                    0 -> R.id.wd_min_0; 1 -> R.id.wd_min_1; 2 -> R.id.wd_min_2
                    3 -> R.id.wd_min_3; 4 -> R.id.wd_min_4; 5 -> R.id.wd_min_5
                    else -> R.id.wd_min_6
                }
                views.setTextViewText(
                    dayId,
                    if (i == 0) context.getString(R.string.widget_week_today)
                    else dayFormat.format(Date(point.dayEpoch * 1000)),
                )
                views.setTextColor(dayId, if (i == 0) WEEK_TODAY_COLOR else WEEK_DAY_COLOR)
                views.setImageViewResource(iconId, iconRes(point.code, isDay = true))
                views.setTextViewText(maxId, context.getString(R.string.widget_temp_value, point.maxTemp))
                views.setTextViewText(minId, context.getString(R.string.widget_temp_value, point.minTemp))
            }
        }

        /** Redessine tous les widgets posés (appelé par le worker après météo). */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, AssistantWidgetProvider::class.java))
            for (id in ids) manager.updateAppWidget(id, render(context))
        }

        /** Service de localisation système actif (réseau ou GPS) ? */
        fun isLocationServiceOn(context: Context): Boolean {
            val manager = context.getSystemService(LocationManager::class.java) ?: return false
            return runCatching {
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            }.getOrDefault(false)
        }

        /** Icône vectorielle premium selon le code WMO et le moment de la journée. */
        private fun iconRes(code: Int, isDay: Boolean): Int = when {
            code == 0 -> if (isDay) R.drawable.ic_w_clear_day else R.drawable.ic_w_clear_night
            code == 1 || code == 2 -> if (isDay) R.drawable.ic_w_partly_day else R.drawable.ic_w_partly_night
            code == 3 -> R.drawable.ic_w_cloudy
            code == 45 || code == 48 -> R.drawable.ic_w_fog
            code in 51..57 -> R.drawable.ic_w_drizzle
            code in 61..67 || code in 80..82 -> R.drawable.ic_w_rain
            code in 71..77 || code == 85 || code == 86 -> R.drawable.ic_w_snow
            code in 95..99 -> R.drawable.ic_w_storm
            else -> R.drawable.ic_w_cloudy
        }


        /** Libellé de condition, localisé fr / en / ar. */
        private fun conditionRes(code: Int): Int = when {
            code == 0 -> R.string.widget_cond_clear
            code == 1 || code == 2 -> R.string.widget_cond_partly
            code == 3 -> R.string.widget_cond_cloudy
            code == 45 || code == 48 -> R.string.widget_cond_fog
            code in 51..57 -> R.string.widget_cond_drizzle
            code in 61..67 || code in 80..82 -> R.string.widget_cond_rain
            code in 71..77 || code == 85 || code == 86 -> R.string.widget_cond_snow
            code in 95..99 -> R.string.widget_cond_storm
            else -> R.string.widget_cond_cloudy
        }

        private fun assistantIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context,
                REQUEST_ASSISTANT,
                Intent(context, AssistantWidgetActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun weatherLocationIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context,
                REQUEST_WEATHER,
                Intent(context, WeatherLocationActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private const val REQUEST_ASSISTANT = 8100
        private const val REQUEST_WEATHER = 8101
    }
}

package com.dualphone.app.feature.widget

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.widget.RemoteViews
import com.dualphone.app.R

/**
 * Widget « Sable Assistant IA » 4×2 : heure locale (TextClock, toujours
 * juste), météo complète (icône, température, ville, condition, vent,
 * humidité) rafraîchie toutes les 30 min — la ville suit les déplacements —
 * et un appui ouvre le dialogue vocal sans ouvrir l'app. La popup se referme
 * seule dès qu'une action confirmée est exécutée.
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
        fun render(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_assistant)
            views.setOnClickPendingIntent(R.id.widget_root, assistantIntent(context))
            views.setOnClickPendingIntent(R.id.widget_weather_content, assistantIntent(context))
            val permitted = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            val snapshot = WeatherStore.load(context)
            when {
                !permitted -> {
                    views.setViewVisibility(R.id.widget_weather_content, View.GONE)
                    views.setViewVisibility(R.id.widget_weather_enable, View.VISIBLE)
                    views.setOnClickPendingIntent(R.id.widget_weather_enable, weatherPermissionIntent(context))
                }
                snapshot.temp == null -> {
                    views.setViewVisibility(R.id.widget_weather_content, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_weather_enable, View.GONE)
                    views.setTextViewText(R.id.widget_city, context.getString(R.string.widget_weather_pending))
                }
                else -> {
                    views.setViewVisibility(R.id.widget_weather_content, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_weather_enable, View.GONE)
                    val code = snapshot.code ?: 3
                    views.setImageViewResource(R.id.widget_weather_icon, iconRes(code, snapshot.isDay))
                    views.setTextViewText(R.id.widget_temp, context.getString(R.string.widget_temp_value, snapshot.temp))
                    val condition = context.getString(conditionRes(code))
                    val city = snapshot.city?.takeIf { it.isNotBlank() }
                    views.setTextViewText(
                        R.id.widget_city,
                        if (city != null) context.getString(R.string.widget_city_condition, city, condition) else condition,
                    )
                    snapshot.windKmh?.let { wind ->
                        views.setTextViewText(R.id.widget_wind, context.getString(R.string.widget_wind_value, wind))
                    }
                    snapshot.humidity?.let { humidity ->
                        views.setTextViewText(R.id.widget_humidity, context.getString(R.string.widget_humidity_value, humidity))
                    }
                }
            }
            return views
        }

        /** Redessine tous les widgets posés (appelé par le worker après météo). */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, AssistantWidgetProvider::class.java))
            for (id in ids) manager.updateAppWidget(id, render(context))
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

        private fun weatherPermissionIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context,
                REQUEST_WEATHER,
                Intent(context, WeatherPermissionActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private const val REQUEST_ASSISTANT = 8100
        private const val REQUEST_WEATHER = 8101
    }
}

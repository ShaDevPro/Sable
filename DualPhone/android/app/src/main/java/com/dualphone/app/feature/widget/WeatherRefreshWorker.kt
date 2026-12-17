package com.dualphone.app.feature.widget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Rafraîchit la météo du widget : position (coarse) → température + ville.
 * Cycle toutes les 30 minutes via WorkManager — en voyage, la ville et la
 * météo suivent automatiquement au cycle suivant. La position « dernière
 * connue » suffit la plupart du temps ; un fix réseau unique (borne 8 s)
 * complète quand elle est trop vieille.
 */
class WeatherRefreshWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val permitted = app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (permitted) {
            // Priorité à la position réelle (le GPS n'a pas besoin d'être
            // activé : la localisation réseau suffit) ; sinon position IP —
            // la météo reste disponible même sans aucun service de localisation.
            val location = locate(app) ?: WeatherClient.ipLocation()
            if (location != null) {
                val now = WeatherClient.fetch(
                    location.first,
                    location.second,
                    Locale.getDefault().toLanguageTag(),
                )
                if (now != null) {
                    WeatherStore.save(
                        app,
                        WeatherStore.Snapshot(
                            temp = now.temp,
                            code = now.code,
                            isDay = now.isDay,
                            humidity = now.humidity,
                            windKmh = now.windKmh,
                            city = now.city,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
        AssistantWidgetProvider.refreshAll(app)
        return Result.success()
    }

    private suspend fun locate(app: Context): Pair<Double, Double>? {
        val manager = app.getSystemService(LocationManager::class.java) ?: return null
        val last = PROVIDERS
            .mapNotNull { provider ->
                runCatching {
                    if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
                }.getOrNull()
            }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < STALE_LIMIT_MS) {
            return last.latitude to last.longitude
        }
        val fresh = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<Pair<Double, Double>?> { continuation ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (continuation.isActive) continuation.resume(location.latitude to location.longitude)
                    }

                    override fun onProviderDisabled(provider: String) {}
                    override fun onProviderEnabled(provider: String) {}
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                }
                try {
                    manager.requestSingleUpdate(
                        LocationManager.NETWORK_PROVIDER,
                        listener,
                        Looper.getMainLooper(),
                    )
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resume(null)
                }
                continuation.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
            }
        }
        return fresh ?: last?.let { it.latitude to it.longitude }
    }

    companion object {
        private val PROVIDERS = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        private const val STALE_LIMIT_MS = 45 * 60_000L
        private const val UNIQUE_PERIODIC = "assistant-weather-periodic"
        private const val UNIQUE_NOW = "assistant-weather-now"

        /** Cycle fixe : toutes les 30 minutes (météo + ville qui suivent les déplacements). */
        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(connected())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setConstraints(connected())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NOW,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        private fun connected() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }
}

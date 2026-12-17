package com.dualphone.app.feature.widget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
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
 * Rafraîchit la météo du widget : position (coarse) → température, condition,
 * ville, vent, humidité. Cycle toutes les 30 minutes via WorkManager — en
 * voyage, la ville et la météo suivent automatiquement au cycle suivant.
 *
 * Position : dernière connue si fraîche, sinon un fix unique sur le premier
 * provider qui répond (réseau ET GPS en parallèle, 20 s). Si le service de
 * localisation vient d'être activé, le premier fix peut dépasser le délai :
 * une relance à 2 minutes récupère alors la vraie position (au lieu de
 * retomber définitivement sur la position IP, moins précise).
 */
class WeatherRefreshWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val permitted = app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        var fellBackToIp = false
        if (permitted) {
            val location = locate(app)
            val resolved = if (location != null) location else {
                fellBackToIp = true
                WeatherClient.ipLocation()
            }
            if (resolved != null) {
                val now = WeatherClient.fetch(
                    resolved.first,
                    resolved.second,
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
        if (fellBackToIp && AssistantWidgetProvider.isLocationServiceOn(app)) {
            // Localisation active mais aucun fix à temps (activation récente) :
            // retente dans 2 minutes — la vraie position remplacera l'IP.
            enqueueRetry(app)
        }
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
        val activeProviders = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
        ).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        if (activeProviders.isEmpty()) return last?.let { it.latitude to it.longitude }

        val fresh = withTimeoutOrNull(FIX_TIMEOUT_MS) {
            suspendCancellableCoroutine<Pair<Double, Double>?> { continuation ->
                val listeners = mutableListOf<LocationListener>()
                val stopAll = {
                    listeners.forEach { listener -> runCatching { manager.removeUpdates(listener) } }
                }
                activeProviders.forEach { provider ->
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (continuation.isActive) {
                                stopAll()
                                continuation.resume(location.latitude to location.longitude)
                            }
                        }

                        override fun onProviderDisabled(provider: String) {}
                        override fun onProviderEnabled(provider: String) {}
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    }
                    listeners.add(listener)
                    runCatching {
                        manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                    }.onFailure { runCatching { manager.removeUpdates(listener) } }
                }
                continuation.invokeOnCancellation { stopAll() }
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
        private const val FIX_TIMEOUT_MS = 20_000L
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

        private fun enqueueRetry(context: Context) {
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setInitialDelay(2, TimeUnit.MINUTES)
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

package com.dualphone.app.feature.widget

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Rafraîchit la météo du widget : position (coarse) → température, condition,
 * ville, vent, humidité, min/max du jour, probabilité de pluie. Cycle toutes
 * les 30 minutes via WorkManager — en voyage, la ville et la météo suivent
 * automatiquement au cycle suivant.
 *
 * Chaîne de localisation à la Halio : fix frais via le FusedLocationProvider
 * de Google Play Services (équilibré 3,5 s, puis haute précision 4,5 s — bien
 * plus rapide et fiable que requestSingleUpdate), puis dernier connu
 * multi-providers récent (6 h), puis géolocalisation IP (avec la ville), et
 * enfin dernier connu quel que soit son âge. Si le service de localisation
 * vient d'être activé, une relance à 2 minutes récupère la vraie position.
 */
class WeatherRefreshWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    private data class Resolved(
        val latitude: Double,
        val longitude: Double,
        val ipCity: String?,
        val fromIp: Boolean,
    )

    override suspend fun doWork(): Result {
        val app = applicationContext
        val permitted = hasPermission(app)
        var fellBackToIp = false
        if (permitted) {
            val resolved = resolve(app)
            if (resolved != null) {
                fellBackToIp = resolved.fromIp
                val now = WeatherClient.fetch(
                    app,
                    resolved.latitude,
                    resolved.longitude,
                    Locale.getDefault().toLanguageTag(),
                    resolved.ipCity,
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
                            minTemp = now.minTemp,
                            maxTemp = now.maxTemp,
                            rainProb = now.rainProb,
                            city = now.city,
                            updatedAt = System.currentTimeMillis(),
                            forecast = now.forecast,
                            sunrise = now.sunrise,
                            sunset = now.sunset,
                        ),
                    )
                }
            }
        }
        AssistantWidgetProvider.refreshAll(app)
        if (fellBackToIp && AssistantWidgetProvider.isLocationServiceOn(app)) {
            // Localisation active mais aucun fix à temps (activation récente) :
            // relances rapprochées — la vraie position remplace l'IP dès que le
            // système a produit un premier fix, sans attendre 30 minutes.
            enqueueRetry(app, inputData.getInt(KEY_ATTEMPT, 0) + 1)
        }
        return Result.success()
    }

    /**
     * Chaîne de localisation :
     *  - service de localisation coupé → ville choisie manuellement (recherche
     *    du widget), sinon géolocalisation IP ;
     *  - service actif → fix frais via le FusedLocationProvider de Google Play
     *    Services (équilibré 5 s, puis haute précision 8 s), dernier connu
     *    récent (6 h), ville manuelle, IP, dernier connu quel que soit son âge.
     */
    private suspend fun resolve(app: Context): Resolved? {
        val manual = WeatherStore.loadManual(app)
        if (!isLocationServiceOn(app)) {
            manual?.let {
                return Resolved(it.latitude, it.longitude, null, fromIp = false)
            }
            WeatherClient.ipLocation()?.let { ip ->
                return Resolved(ip.latitude, ip.longitude, ip.city, fromIp = true)
            }
            return null
        }
        fusedLocation(app, Priority.PRIORITY_BALANCED_POWER_ACCURACY, BALANCED_TIMEOUT_MS)
            ?.let { return it.toResolved(false) }
        fusedLocation(app, Priority.PRIORITY_HIGH_ACCURACY, HIGH_ACCURACY_TIMEOUT_MS)
            ?.let { return it.toResolved(false) }
        lastKnown(app, STALE_LIMIT_MS)?.let { return it.toResolved(false) }
        manual?.let {
            return Resolved(it.latitude, it.longitude, null, fromIp = false)
        }
        WeatherClient.ipLocation()?.let { ip ->
            return Resolved(ip.latitude, ip.longitude, ip.city, fromIp = true)
        }
        return lastKnown(app, Long.MAX_VALUE)?.let { it.toResolved(false) }
    }

    private fun Location.toResolved(fromIp: Boolean) = Resolved(latitude, longitude, null, fromIp)

    private fun hasPermission(context: Context): Boolean {
        val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /** Fix frais via le FusedLocationProvider (Play Services), annulable et borné. */
    @SuppressLint("MissingPermission")
    private suspend fun fusedLocation(
        context: Context,
        priority: Int,
        timeoutMs: Long,
    ): Location? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { continuation ->
            val cancellation = CancellationTokenSource()
            continuation.invokeOnCancellation { cancellation.cancel() }
            try {
                if (!isLocationServiceOn(context)) {
                    if (continuation.isActive) continuation.resume(null)
                    return@suspendCancellableCoroutine
                }
                LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(priority, cancellation.token)
                    .addOnSuccessListener { location ->
                        if (continuation.isActive) continuation.resume(location)
                    }
                    .addOnFailureListener {
                        if (continuation.isActive) continuation.resume(null)
                    }
            } catch (_: Throwable) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    /** Meilleur dernier connu sur GPS / réseau / passif, borné par un âge maximum. */
    private fun lastKnown(context: Context, maxAgeMs: Long): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        if (!isLocationServiceOn(context)) return null
        val now = System.currentTimeMillis()
        return PROVIDERS
            .mapNotNull { provider ->
                runCatching {
                    if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
                }.getOrNull()
            }
            .filter { now - it.time in 0..maxAgeMs }
            .maxByOrNull { it.time }
    }

    companion object {
        private val PROVIDERS = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        private const val STALE_LIMIT_MS = 6 * 60 * 60_000L
        private const val BALANCED_TIMEOUT_MS = 5_000L
        private const val HIGH_ACCURACY_TIMEOUT_MS = 8_000L
        private const val UNIQUE_PERIODIC = "assistant-weather-periodic"
        private const val UNIQUE_NOW = "assistant-weather-now"
        private const val UNIQUE_RETRY = "assistant-weather-retry"
        private const val KEY_ATTEMPT = "attempt"

        /** Service de localisation système actif (réseau ou GPS) ? */
        fun isLocationServiceOn(context: Context): Boolean {
            val manager = context.getSystemService(LocationManager::class.java) ?: return false
            return runCatching {
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            }.getOrDefault(false)
        }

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

        /**
         * Relances rapprochées après une activation de la localisation :
         * 45 s, puis 2 min, puis 5 min — le premier fix système arrive en
         * quelques secondes, la ville exacte remplace l'IP presque tout de
         * suite. Les noms uniques sont distincts de la demande immédiate pour
         * ne pas s'annuler mutuellement.
         */
        private fun enqueueRetry(context: Context, attempt: Int) {
            if (attempt > 3) return
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setInitialDelay(if (attempt == 1) 45L else if (attempt == 2) 120L else 300L, TimeUnit.SECONDS)
                .setInputData(androidx.work.workDataOf(KEY_ATTEMPT to attempt))
                .setConstraints(connected())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_RETRY,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        private fun connected() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }
}

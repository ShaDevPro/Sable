package com.dualphone.app.feature.widget

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/**
 * Trampoline lancé par le widget : fenêtre translucide, deux étapes selon
 * ce qui manque, puis fermeture — l'utilisateur reste sur son écran
 * d'accueil.
 *
 * 1. Permission de localisation approximative absente → dialogue système.
 * 2. Service de localisation coupé (GPS OFF sur ColorOS) → ouvre les
 *    réglages de localisation ; au retour, la vraie position remplace
 *    immédiatement la position IP du widget.
 * 3. Tout est prêt → rafraîchissement immédiat de la météo.
 */
class WeatherPermissionActivity : AppCompatActivity() {

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) continueFlow() else finish()
        }

    private val locationSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            // Retour des réglages : rafraîchit tout de suite, le widget passe
            // de la position IP à la vraie position sans attendre 30 min.
            WeatherRefreshWorker.enqueueNow(this)
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val granted = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) continueFlow() else requestPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    private fun continueFlow() {
        if (isLocationServiceOn()) {
            WeatherRefreshWorker.enqueueNow(this)
            finish()
        } else {
            runCatching {
                locationSettings.launch(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }.onFailure {
                // Réglages inaccessibles : la météo IP reste disponible.
                WeatherRefreshWorker.enqueueNow(this)
                finish()
            }
        }
    }

    private fun isLocationServiceOn(): Boolean {
        val manager = getSystemService(LocationManager::class.java) ?: return false
        return runCatching {
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
    }
}

package com.dualphone.app.feature.widget

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/**
 * Demande la permission de localisation approximative depuis le widget :
 * fenêtre translucide, un seul dialogue système, puis rafraîchissement
 * immédiat de la météo et fermeture — l'utilisateur reste sur son écran
 * d'accueil. Accepter vaut pour les voyages aussi : chaque cycle de 30 min
 * re-localise, la ville suit automatiquement.
 */
class WeatherPermissionActivity : AppCompatActivity() {

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) WeatherRefreshWorker.enqueueNow(this)
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val granted = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            WeatherRefreshWorker.enqueueNow(this)
            finish()
        } else {
            requestPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }
}

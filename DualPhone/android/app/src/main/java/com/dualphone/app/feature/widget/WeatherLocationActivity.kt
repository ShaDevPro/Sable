package com.dualphone.app.feature.widget

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.dualphone.app.R
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Réglage de la position du widget météo, ouvert depuis la pill du widget.
 *
 * Deux chemins, à la Halio :
 *  1. « Utiliser ma position » → trampoline [WeatherPermissionActivity]
 *     (permission + réglages si le service est coupé, puis fix immédiat) ;
 *  2. Recherche de ville : l'utilisateur tape sa ville, choisit un résultat
 *     Nominatim — la météo l'utilise en priorité tant que le service de
 *     localisation est coupé (l'IP seule peut être à des centaines de km).
 *
 * La ville choisie se retire en un tap, et chaque action relance la météo
 * immédiatement : le widget se met à jour sans attendre 30 minutes.
 */
class WeatherLocationActivity : AppCompatActivity() {

    private lateinit var state: TextView
    private lateinit var resultsTitle: TextView
    private lateinit var resultsBox: LinearLayout
    private lateinit var clear: TextView
    private var searchRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_weather_location)
        state = findViewById(R.id.weather_location_state)
        resultsTitle = findViewById(R.id.weather_location_results_title)
        resultsBox = findViewById(R.id.weather_location_results)
        clear = findViewById(R.id.weather_location_clear)

        findViewById<TextView>(R.id.weather_location_gps).setOnClickListener {
            startActivity(
                android.content.Intent(this, WeatherPermissionActivity::class.java),
            )
        }
        findViewById<TextView>(R.id.weather_location_close).setOnClickListener { finish() }
        findViewById<TextView>(R.id.weather_location_clear).setOnClickListener {
            WeatherStore.clearManual(this)
            WeatherRefreshWorker.enqueueNow(this)
            renderState()
            Toast.makeText(this, R.string.widget_location_cleared, Toast.LENGTH_SHORT).show()
        }
        val query = findViewById<EditText>(R.id.weather_location_query)
        findViewById<TextView>(R.id.weather_location_search).setOnClickListener {
            search(query.text.toString())
        }
        query.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                search(query.text.toString())
                true
            } else {
                false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        renderState()
    }

    private fun renderState() {
        val manual = WeatherStore.loadManual(this)
        if (manual != null) {
            state.text = getString(R.string.widget_location_manual_set, manual.city)
            clear.visibility = View.VISIBLE
        } else if (WeatherRefreshWorker.isLocationServiceOn(this)) {
            state.text = getString(R.string.widget_location_state_auto)
            clear.visibility = View.GONE
        } else {
            state.text = getString(R.string.widget_location_state_ip)
            clear.visibility = View.GONE
        }
    }

    private fun search(rawQuery: String) {
        if (searchRunning) return
        val query = rawQuery.trim()
        if (query.length < 2) return
        searchRunning = true
        resultsBox.removeAllViews()
        resultsTitle.visibility = View.VISIBLE
        resultsTitle.text = getString(R.string.widget_location_searching)
        val localeTag = Locale.getDefault().toLanguageTag()
        thread {
            val found = runCatching { WeatherClient.searchCity(query, localeTag) }
                .getOrDefault(emptyList())
            runOnUiThread {
                searchRunning = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                resultsBox.removeAllViews()
                if (found.isEmpty()) {
                    resultsTitle.text = getString(R.string.widget_location_no_result)
                    return@runOnUiThread
                }
                resultsTitle.text = getString(R.string.widget_location_results)
                found.forEach { result -> resultsBox.addView(resultView(result)) }
            }
        }
    }

    private fun resultView(result: WeatherClient.CityResult): View {
        val line = TextView(this)
        val details = listOfNotNull(result.region, result.country).joinToString(", ")
        line.text = if (details.isBlank()) result.name else "${result.name} — $details"
        line.setPadding(0, 26, 0, 26)
        line.textSize = 15f
        line.setTextColor(0xFFECEFF4.toInt())
        line.isClickable = true
        line.gravity = Gravity.START
        line.setOnClickListener {
            WeatherStore.saveManual(
                this,
                WeatherStore.ManualPlace(result.name, result.latitude, result.longitude),
            )
            WeatherRefreshWorker.enqueueNow(this)
            Toast.makeText(this, getString(R.string.widget_location_set, result.name), Toast.LENGTH_SHORT).show()
            renderState()
            finish()
        }
        return line
    }
}

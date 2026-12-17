package com.dualphone.app.feature.widget

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import com.dualphone.app.R
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Réglage de la position du widget météo, ouvert depuis la chip ville.
 *
 *  1. « Utiliser ma position » → trampoline [WeatherPermissionActivity]
 *     (permission + réglages si besoin, puis fix immédiat) : tant que le
 *     service de localisation est actif, la position automatique prime.
 *  2. Lieux enregistrés : plusieurs villes, tap pour rendre active (la météo
 *     l'utilise dès que la localisation est coupée), ✕ pour retirer.
 *  3. Recherche de ville (Nominatim) : chaque résultat ajouté devient actif.
 *
 * Chaque action relance la météo immédiatement : le widget se met à jour sans
 * attendre 30 minutes.
 */
class WeatherLocationActivity : AppCompatActivity() {

    private lateinit var state: TextView
    private lateinit var placesBox: LinearLayout
    private lateinit var resultsTitle: TextView
    private lateinit var resultsBox: LinearLayout
    private var searchRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_weather_location)
        state = findViewById(R.id.weather_location_state)
        placesBox = findViewById(R.id.weather_location_places)
        resultsTitle = findViewById(R.id.weather_location_results_title)
        resultsBox = findViewById(R.id.weather_location_results)

        findViewById<TextView>(R.id.weather_location_gps).setOnClickListener {
            startActivity(
                android.content.Intent(this, WeatherPermissionActivity::class.java),
            )
        }
        findViewById<TextView>(R.id.weather_location_close).setOnClickListener { finish() }
        findViewById<TextView>(R.id.weather_location_search).setOnClickListener {
            search(findViewById<EditText>(R.id.weather_location_query).text.toString())
        }
        val query = findViewById<EditText>(R.id.weather_location_query)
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
        renderPlaces()
        renderState()
    }

    private fun renderState() {
        val places = WeatherStore.loadPlaces(this)
        val active = WeatherStore.activePlace(this)
        state.text = when {
            WeatherRefreshWorker.isLocationServiceOn(this) ->
                getString(R.string.widget_location_state_auto)
            active != null -> getString(R.string.widget_location_manual_set, active.city)
            places.isEmpty() -> getString(R.string.widget_location_none)
            else -> getString(R.string.widget_location_state_ip)
        }
    }

    /** Liste des lieux enregistrés : tap = activer, ✕ = retirer. */
    private fun renderPlaces() {
        placesBox.removeAllViews()
        val places = WeatherStore.loadPlaces(this)
        val activeIndex = WeatherStore.activePlaceIndex(this)
        val typeface = typeface()
        places.forEachIndexed { index, place ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(14), dp(11), dp(8), dp(11))
            row.background = androidx.appcompat.content.res.AppCompatResources.getDrawable(this, 
                if (index == activeIndex) R.drawable.bg_location_item_active
                else R.drawable.bg_location_item,
            )
            row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = if (placesBox.childCount == 0) 0 else dp(7) }

            val name = TextView(this)
            name.text = place.city
            name.textSize = 13.5f
            name.typeface = typeface
            name.setTextColor(0xFFEAF4EE.toInt())
            name.layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f,
            )
            row.addView(name)

            if (index == activeIndex) {
                val badge = TextView(this)
                badge.text = getString(R.string.widget_location_active)
                badge.textSize = 11f
                badge.typeface = typeface
                badge.setTextColor(0xFF7EE2B8.toInt())
                badge.setPadding(dp(9), dp(4), dp(9), dp(4))
                badge.background = androidx.appcompat.content.res.AppCompatResources.getDrawable(this, R.drawable.bg_location_accent)
                row.addView(badge)
            }

            val remove = TextView(this)
            remove.text = "✕"
            remove.textSize = 14f
            remove.typeface = typeface
            remove.setTextColor(0xFF5F7268.toInt())
            remove.setPadding(dp(10), dp(6), dp(10), dp(6))
            remove.isClickable = true
            remove.isFocusable = true
            remove.setOnClickListener {
                removePlace(index)
            }
            row.addView(remove)

            row.isClickable = true
            row.isFocusable = true
            row.setOnClickListener {
                WeatherStore.setActivePlace(this, index)
                WeatherRefreshWorker.enqueueNow(this)
                renderPlaces()
                renderState()
            }
            placesBox.addView(row)
        }
        renderState()
    }

    private fun removePlace(index: Int) {
        val places = WeatherStore.loadPlaces(this).toMutableList()
        if (index !in places.indices) return
        val removed = places.removeAt(index)
        WeatherStore.savePlaces(this, places)
        val activeIndex = WeatherStore.activePlaceIndex(this)
        when {
            places.isEmpty() -> WeatherStore.setActivePlace(this, -1)
            index == activeIndex -> WeatherStore.setActivePlace(
                this,
                index.coerceAtMost(places.size - 1),
            )
            index < activeIndex -> WeatherStore.setActivePlace(this, activeIndex - 1)
        }
        WeatherRefreshWorker.enqueueNow(this)
        Toast.makeText(this, getString(R.string.widget_location_removed, removed.city), Toast.LENGTH_SHORT).show()
        renderPlaces()
        renderState()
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
        val row = LinearLayout(this)
        row.orientation = LinearLayout.VERTICAL
        row.setPadding(dp(14), dp(10), dp(14), dp(10))
        row.background = androidx.appcompat.content.res.AppCompatResources.getDrawable(this, R.drawable.bg_location_item)
        row.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = if (resultsBox.childCount == 0) 0 else dp(7) }
        val details = listOfNotNull(result.region, result.country).joinToString(", ")
        val name = TextView(this)
        name.text = result.name
        name.textSize = 13.5f
        name.typeface = typeface()
        name.setTextColor(0xFFEAF4EE.toInt())
        row.addView(name)
        if (details.isNotBlank()) {
            val sub = TextView(this)
            sub.text = details
            sub.textSize = 11f
            sub.typeface = typeface()
            sub.setTextColor(0xFF8FA79B.toInt())
            row.addView(sub)
        }
        row.isClickable = true
        row.isFocusable = true
        row.setOnClickListener {
            addPlace(result)
        }
        return row
    }

    private fun addPlace(result: WeatherClient.CityResult) {
        val places = WeatherStore.loadPlaces(this).toMutableList()
        val existing = places.indexOfFirst { it.city.equals(result.name, ignoreCase = true) }
        val index: Int
        if (existing >= 0) {
            index = existing
        } else {
            places.add(0, WeatherStore.ManualPlace(result.name, result.latitude, result.longitude))
            if (places.size > 8) places.subList(8, places.size).clear()
            index = 0
            WeatherStore.savePlaces(this, places)
        }
        WeatherStore.setActivePlace(this, index)
        WeatherRefreshWorker.enqueueNow(this)
        Toast.makeText(this, getString(R.string.widget_location_added, result.name), Toast.LENGTH_SHORT).show()
        renderPlaces()
        renderState()
    }

    private fun typeface() = ResourcesCompat.getFont(this, R.font.space_grotesk)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

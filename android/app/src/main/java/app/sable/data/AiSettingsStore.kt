package app.sable.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.aiSettingsDataStore by preferencesDataStore(name = "sable_ai_settings")

data class AiSettings(
    val cloudEnabled: Boolean = false,
)

class AiSettingsStore(context: Context) {
    private val dataStore = context.applicationContext.aiSettingsDataStore

    val flow: Flow<AiSettings> = dataStore.data
        .map { preferences ->
            AiSettings(cloudEnabled = preferences[Keys.cloudEnabled] ?: false)
        }
        .catch { emit(AiSettings()) }

    suspend fun setCloudEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.cloudEnabled] = enabled
            removeLegacySettings(preferences)
        }
    }

    suspend fun clearLegacySettings() {
        dataStore.edit(::removeLegacySettings)
    }

    private fun removeLegacySettings(
        preferences: androidx.datastore.preferences.core.MutablePreferences,
    ) {
        preferences.asMap().keys
            .filter {
                it.name == "provider" || it.name.startsWith("model_") ||
                    it.name.startsWith("api_key_") || it.name.startsWith("base_url_")
            }
            .map { stringPreferencesKey(it.name) }
            .forEach { key -> preferences.remove(key) }
    }

    private object Keys {
        val cloudEnabled = booleanPreferencesKey("cloud_enabled")
    }
}

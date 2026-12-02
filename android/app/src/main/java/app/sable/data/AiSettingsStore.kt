package app.sable.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.sable.ai.AiProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aiSettingsDataStore by preferencesDataStore(name = "sable_ai_settings")

data class AiSettings(
    val provider: AiProvider = AiProvider.OPENAI,
    val modelId: String = "",
    val hasApiKey: Boolean = false,
    val customBaseUrl: String = "",
)

class AiSettingsStore(context: Context, private val vault: Vault) {
    private val dataStore = context.applicationContext.aiSettingsDataStore

    val flow: Flow<AiSettings> = dataStore.data
        .map { preferences ->
            val provider = AiProvider.fromId(preferences[Keys.provider])
            AiSettings(
                provider = provider,
                modelId = preferences[modelKey(provider)].orEmpty(),
                hasApiKey = !preferences[apiKeyKey(provider)].isNullOrBlank(),
                customBaseUrl = preferences[customBaseUrlKey(provider)].orEmpty(),
            )
        }
        .catch { emit(AiSettings()) }

    suspend fun selectProvider(provider: AiProvider) {
        dataStore.edit { it[Keys.provider] = provider.id }
    }

    suspend fun saveModel(provider: AiProvider, modelId: String) {
        require(modelId.isNotBlank()) { "ai_model_required" }
        dataStore.edit { it[modelKey(provider)] = modelId.trim() }
    }

    suspend fun clearModel(provider: AiProvider) {
        dataStore.edit { it.remove(modelKey(provider)) }
    }

    suspend fun saveApiKey(provider: AiProvider, apiKey: String) {
        val normalized = apiKey.trim()
        require(normalized.isNotBlank()) { "ai_key_required" }
        val encrypted = vault.encrypt(normalized)
        dataStore.edit { it[apiKeyKey(provider)] = encrypted }
    }

    suspend fun apiKeyOrNull(provider: AiProvider): String? {
        val encrypted = dataStore.data.first()[apiKeyKey(provider)].orEmpty()
        return encrypted.takeIf(String::isNotBlank)?.let(vault::decrypt)
    }

    suspend fun removeApiKey(provider: AiProvider) {
        dataStore.edit { it.remove(apiKeyKey(provider)) }
    }

    suspend fun saveCustomBaseUrl(provider: AiProvider, url: String) {
        dataStore.edit {
            val trimmed = url.trim().removeSuffix("/")
            if (trimmed.isBlank()) it.remove(customBaseUrlKey(provider))
            else it[customBaseUrlKey(provider)] = trimmed
        }
    }

    suspend fun customBaseUrlOrNull(provider: AiProvider): String? {
        return dataStore.data.first()[customBaseUrlKey(provider)]?.takeIf(String::isNotBlank)
    }

    private fun modelKey(provider: AiProvider) = stringPreferencesKey("model_${provider.id}")
    private fun apiKeyKey(provider: AiProvider) = stringPreferencesKey("api_key_${provider.id}")
    private fun customBaseUrlKey(provider: AiProvider) = stringPreferencesKey("base_url_${provider.id}")

    private object Keys {
        val provider = stringPreferencesKey("provider")
    }
}

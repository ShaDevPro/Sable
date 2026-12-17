package com.dualphone.app.agent

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.util.UUID

private val Context.agentDataStore by preferencesDataStore(name = "dualphone_agent_prefs")

data class AgentPrefs(
    /** Identifiant stable de l'appareil pour les quotas côté serveur. */
    val deviceId: String = "",
    /** Kill switch : désactive complètement l'assistant. */
    val agentEnabled: Boolean = true,
    /** Clé Cartesia personnelle (BYO) — l'app appelle alors l'API directement. */
    val personalKey: String = "",
    /** Identifiant de voix Cartesia choisi par l'utilisateur (clé perso). */
    val voiceId: String = "",
)

class AgentPrefsStore(private val context: Context) {
    private val dataStore = context.applicationContext.agentDataStore

    val flow: Flow<AgentPrefs> = dataStore.data
        .map { preferences ->
            AgentPrefs(
                deviceId = preferences[Keys.deviceId].orEmpty(),
                agentEnabled = preferences[Keys.agentEnabled] ?: true,
                personalKey = preferences[Keys.personalKey].orEmpty(),
                voiceId = preferences[Keys.voiceId].orEmpty(),
            )
        }
        .catch { emit(AgentPrefs(deviceId = UUID.randomUUID().toString())) }

    /** Identifiant d'appareil stable, créé au premier accès. */
    fun deviceId(): String = runBlocking {
        val current = flow.first().deviceId
        if (current.isNotBlank()) {
            current
        } else {
            val fresh = UUID.randomUUID().toString()
            dataStore.edit { preferences -> preferences[Keys.deviceId] = fresh }
            fresh
        }
    }

    suspend fun setAgentEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[Keys.agentEnabled] = enabled }
    }

    suspend fun setPersonalKey(key: String) {
        dataStore.edit { preferences ->
            if (key.isBlank()) preferences.remove(Keys.personalKey)
            else preferences[Keys.personalKey] = key.trim()
        }
    }

    suspend fun setVoiceId(id: String) {
        dataStore.edit { preferences ->
            if (id.isBlank()) preferences.remove(Keys.voiceId)
            else preferences[Keys.voiceId] = id.trim()
        }
    }

    private object Keys {
        val deviceId = stringPreferencesKey("device_id")
        val agentEnabled = booleanPreferencesKey("agent_enabled")
        val personalKey = stringPreferencesKey("cartesia_key")
        val voiceId = stringPreferencesKey("cartesia_voice")
    }
}

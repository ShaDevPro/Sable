package com.dualphone.app.core.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dualphone.app.core.telecom.CallForwardRule
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Présentation du numéro : afficher ou masquer (CLIR). */
enum class CallerIdMode { SHOW, HIDE }

/**
 * Persistance du dernier état commandé des services opérateur, par SIM.
 * Il s'agit de l'état affiché (dernier code envoyé réussi) — l'état réel du
 * réseau n'est jamais interrogé automatiquement : seul un envoi utilisateur
 * le met à jour.
 */
@Singleton
class CarrierServiceStore @Inject constructor(
    private val store: DataStore<Preferences>,
) {
    private fun callWaitingKey(subId: Int) = booleanPreferencesKey("svc_${subId}_wait")
    private fun callerIdKey(subId: Int) = stringPreferencesKey("svc_${subId}_clir")
    private fun creditKey(subId: Int) = stringPreferencesKey("svc_${subId}_credit")
    private fun forwardKey(subId: Int, rule: CallForwardRule) =
        stringPreferencesKey("svc_${subId}_fwd_${rule.code}")

    /** Flux brut, pour une UI réactive. */
    val prefs: Flow<Preferences> get() = store.data

    fun callWaiting(all: Preferences, subId: Int): Boolean? =
        all[callWaitingKey(subId)]

    fun callerId(all: Preferences, subId: Int): CallerIdMode? =
        all[callerIdKey(subId)]?.let { raw ->
            CallerIdMode.entries.firstOrNull { it.name == raw }
        }

    /** null = renvoi désactivé (jamais activé ou réinitialisé). */
    fun forward(all: Preferences, subId: Int, rule: CallForwardRule): String? =
        all[forwardKey(subId, rule)]?.takeIf { it.isNotBlank() }

    /** Code USSD de consultation du crédit saisi par l'utilisateur, null si absent. */
    fun creditCode(all: Preferences, subId: Int): String? =
        all[creditKey(subId)]?.takeIf { it.isNotBlank() }

    suspend fun setCallWaiting(subId: Int, enabled: Boolean) {
        store.edit { it[callWaitingKey(subId)] = enabled }
    }

    suspend fun setCallerId(subId: Int, mode: CallerIdMode) {
        store.edit { it[callerIdKey(subId)] = mode.name }
    }

    suspend fun setForward(subId: Int, rule: CallForwardRule, number: String?) {
        store.edit { prefs ->
            val key = forwardKey(subId, rule)
            if (number.isNullOrBlank()) prefs.remove(key) else prefs[key] = number.trim()
        }
    }

    suspend fun setCreditCode(subId: Int, code: String?) {
        store.edit { prefs ->
            val key = creditKey(subId)
            if (code.isNullOrBlank()) prefs.remove(key) else prefs[key] = code.trim()
        }
    }

    /** Remise à zéro des quatre renvois (après ##002#). */
    suspend fun clearForwards(subId: Int) {
        store.edit { prefs ->
            CallForwardRule.entries.forEach { prefs.remove(forwardKey(subId, it)) }
        }
    }
}

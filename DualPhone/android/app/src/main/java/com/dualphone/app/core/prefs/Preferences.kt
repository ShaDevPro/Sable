package com.dualphone.app.core.prefs

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.BlockAction
import com.dualphone.app.core.common.BlockMode
import com.dualphone.app.core.common.NameOrder
import com.dualphone.app.core.common.NightPolicy
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.common.UserPreferences
import com.dualphone.app.core.common.blockDecision
import com.dualphone.app.core.common.decodeBlockMode
import com.dualphone.app.core.common.decodeLanguage
import com.dualphone.app.core.common.decodeNameOrder
import com.dualphone.app.core.common.decodeTheme
import com.dualphone.app.core.common.languageTag
import com.dualphone.app.core.common.toNightPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private const val REPLY_SEPARATOR = "\u001F"

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private fun String.hexToBytes(): ByteArray =
    chunked(2).map { it.toInt(16).toByte() }.toByteArray()

/** Empreinte salée du code PIN (jamais stocké en clair). */
private fun hashPin(pin: String, salt: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(salt)
    digest.update(pin.toByteArray())
    return digest.digest().toHex()
}

class PreferencesRepository(private val store: DataStore<Preferences>) {
    val preferences: Flow<UserPreferences> = store.data.map { prefs -> prefs.toUser() }
    val onlineCallerIdEnabled: Flow<Boolean> =
        store.data.map { it[Keys.ONLINE_CALLER_ID_ENABLED] ?: false }

    suspend fun setTheme(mode: ThemeMode) = store.edit { it[Keys.THEME] = mode.name }
    suspend fun setLanguage(language: AppLanguage) = store.edit { it[Keys.LANGUAGE] = language.name }
    suspend fun setNameOrder(order: NameOrder) = store.edit { it[Keys.NAME_ORDER] = order.name }
    suspend fun setSortByFamily(value: Boolean) = store.edit { it[Keys.SORT_FAMILY] = value }
    suspend fun setPreferredSim(id: Int?) = store.edit {
        if (id == null) it.remove(Keys.PREFERRED_SIM) else it[Keys.PREFERRED_SIM] = id
    }
    suspend fun setBlockUnknown(value: Boolean) =
        setBlockMode(if (value) BlockMode.BLOCK_UNKNOWN else BlockMode.BLACKLIST)
    suspend fun setBlockMode(mode: BlockMode) = store.edit { it[Keys.BLOCK_MODE] = mode.name }
    suspend fun setBlockSuspicious(value: Boolean) = store.edit { it[Keys.BLOCK_SUSPICIOUS] = value }
    suspend fun setSilentWindow(enabled: Boolean, startMin: Int, endMin: Int) = store.edit {
        it[Keys.SILENT_ENABLED] = enabled
        it[Keys.SILENT_START] = startMin.coerceIn(0, 24 * 60 - 1)
        it[Keys.SILENT_END] = endMin.coerceIn(0, 24 * 60 - 1)
    }
    suspend fun setOnboardingDone(value: Boolean) = store.edit { it[Keys.ONBOARDING] = value }
    suspend fun setSplashSeen(value: Boolean) = store.edit { it[Keys.SPLASH_SEEN] = value }
    suspend fun setHaptics(value: Boolean) = store.edit { it[Keys.HAPTICS] = value }
    suspend fun setVibrateOnAnswer(value: Boolean) = store.edit { it[Keys.VIBRATE_ON_ANSWER] = value }
    suspend fun setVibrateOnHangup(value: Boolean) = store.edit { it[Keys.VIBRATE_ON_HANGUP] = value }
    suspend fun setCallerIdEnabled(value: Boolean) = store.edit { it[Keys.CALLER_ID_ENABLED] = value }
    suspend fun setCallerIdOnline(value: Boolean) = store.edit { it[Keys.CALLER_ID_ONLINE] = value }
    suspend fun setOnlineCallerIdEnabled(value: Boolean) =
        store.edit { it[Keys.ONLINE_CALLER_ID_ENABLED] = value }
    suspend fun setQuickReplies(replies: List<String>) = store.edit {
        it[Keys.QUICK_REPLIES] = replies.map(String::trim).filter(String::isNotEmpty).joinToString(REPLY_SEPARATOR)
    }

    suspend fun restore(preferences: UserPreferences) = store.edit {
        it[Keys.THEME] = preferences.themeMode.name
        it[Keys.LANGUAGE] = preferences.language.name
        it[Keys.NAME_ORDER] = preferences.nameOrder.name
        it[Keys.SORT_FAMILY] = preferences.sortByFamily
        if (preferences.preferredSubscriptionId == null) it.remove(Keys.PREFERRED_SIM)
        else it[Keys.PREFERRED_SIM] = preferences.preferredSubscriptionId
        it[Keys.BLOCK_MODE] = preferences.blockMode.name
        it[Keys.BLOCK_SUSPICIOUS] = preferences.blockSuspicious
        it[Keys.SILENT_ENABLED] = preferences.silentEnabled
        it[Keys.SILENT_START] = preferences.silentStartMin.coerceIn(0, 24 * 60 - 1)
        it[Keys.SILENT_END] = preferences.silentEndMin.coerceIn(0, 24 * 60 - 1)
        it[Keys.ONBOARDING] = preferences.onboardingDone
        it[Keys.SPLASH_SEEN] = preferences.splashSeen
        it[Keys.HAPTICS] = preferences.haptics
        it[Keys.VIBRATE_ON_ANSWER] = preferences.vibrateOnAnswer
        it[Keys.VIBRATE_ON_HANGUP] = preferences.vibrateOnHangup
        it[Keys.QUICK_REPLIES] = preferences.quickReplies
            .map(String::trim)
            .filter(String::isNotEmpty)
            .joinToString(REPLY_SEPARATOR)
        it[Keys.CALLER_ID_ENABLED] = preferences.callerIdEnabled
        it[Keys.CALLER_ID_ONLINE] = preferences.callerIdOnline
    }

    /** Verrouillage de la partie filtrage : true si un code PIN à 6 chiffres est défini. */
    val screeningLockEnabled: Flow<Boolean> = store.data.map { it[Keys.SCREENING_PIN_HASH] != null }

    /** Définit (ou retire si [pin] est null) le code PIN de verrouillage du filtrage. */
    suspend fun setScreeningPin(pin: String?) = store.edit {
        if (pin.isNullOrBlank()) {
            it.remove(Keys.SCREENING_PIN_SALT)
            it.remove(Keys.SCREENING_PIN_HASH)
        } else {
            val salt = ByteArray(8).also { bytes -> SecureRandom().nextBytes(bytes) }
            it[Keys.SCREENING_PIN_SALT] = salt.toHex()
            it[Keys.SCREENING_PIN_HASH] = hashPin(pin, salt)
        }
    }

    /** Vérifie le code PIN saisi contre l'empreinte enregistrée. */
    suspend fun screeningPinMatches(pin: String): Boolean {
        val prefs = store.data.first()
        val saltHex = prefs[Keys.SCREENING_PIN_SALT] ?: return false
        val expected = prefs[Keys.SCREENING_PIN_HASH] ?: return false
        return hashPin(pin, saltHex.hexToBytes()) == expected
    }

    private fun Preferences.toUser() = UserPreferences(
        themeMode = decodeTheme(this[Keys.THEME]),
        language = decodeLanguage(this[Keys.LANGUAGE]),
        nameOrder = decodeNameOrder(this[Keys.NAME_ORDER]),
        sortByFamily = this[Keys.SORT_FAMILY] ?: false,
        preferredSubscriptionId = this[Keys.PREFERRED_SIM],
        blockMode = decodeBlockMode(this[Keys.BLOCK_MODE])
            ?: if (this[Keys.BLOCK_UNKNOWN] == true) BlockMode.BLOCK_UNKNOWN else BlockMode.BLACKLIST,
        blockSuspicious = this[Keys.BLOCK_SUSPICIOUS] ?: false,
        silentEnabled = this[Keys.SILENT_ENABLED] ?: false,
        silentStartMin = this[Keys.SILENT_START] ?: 22 * 60,
        silentEndMin = this[Keys.SILENT_END] ?: 7 * 60,
        onboardingDone = this[Keys.ONBOARDING] ?: false,
        splashSeen = this[Keys.SPLASH_SEEN] ?: false,
        haptics = this[Keys.HAPTICS] ?: true,
        vibrateOnAnswer = this[Keys.VIBRATE_ON_ANSWER] ?: true,
        vibrateOnHangup = this[Keys.VIBRATE_ON_HANGUP] ?: true,
        quickReplies = this[Keys.QUICK_REPLIES]
            ?.takeIf { it.isNotEmpty() }
            ?.split(REPLY_SEPARATOR)
            ?: emptyList(),
        callerIdEnabled = this[Keys.CALLER_ID_ENABLED] ?: true,
        callerIdOnline = this[Keys.CALLER_ID_ONLINE] ?: true,
    )

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("app_language")
        val NAME_ORDER = stringPreferencesKey("name_order")
        val SORT_FAMILY = booleanPreferencesKey("sort_family")
        val PREFERRED_SIM = intPreferencesKey("preferred_sim")
        val BLOCK_UNKNOWN = booleanPreferencesKey("block_unknown")
        val BLOCK_MODE = stringPreferencesKey("block_mode")
        val BLOCK_SUSPICIOUS = booleanPreferencesKey("block_suspicious")
        val SILENT_ENABLED = booleanPreferencesKey("silent_enabled")
        val SILENT_START = intPreferencesKey("silent_start_min")
        val SILENT_END = intPreferencesKey("silent_end_min")
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val SPLASH_SEEN = booleanPreferencesKey("splash_seen")
        val HAPTICS = booleanPreferencesKey("haptics")
        val VIBRATE_ON_ANSWER = booleanPreferencesKey("vibrate_on_answer")
        val VIBRATE_ON_HANGUP = booleanPreferencesKey("vibrate_on_hangup")
        val QUICK_REPLIES = stringPreferencesKey("quick_replies")
        val CALLER_ID_ENABLED = booleanPreferencesKey("caller_id_enabled")
        val CALLER_ID_ONLINE = booleanPreferencesKey("caller_id_online")
        val ONLINE_CALLER_ID_ENABLED = booleanPreferencesKey("online_caller_id_enabled")
        val SCREENING_PIN_SALT = stringPreferencesKey("screening_pin_salt")
        val SCREENING_PIN_HASH = stringPreferencesKey("screening_pin_hash")
    }
}

interface NightModeApplier {
    fun apply(mode: ThemeMode)
}

interface LocaleApplier {
    fun apply(language: AppLanguage)
}

@Singleton
class AndroidAppearance @Inject constructor(
    @ApplicationContext private val context: Context,
) : NightModeApplier, LocaleApplier {
    private val cache = context.getSharedPreferences(CACHE, Context.MODE_PRIVATE)

    override fun apply(mode: ThemeMode) {
        cache.edit().putString(CACHE_KEY, mode.name).apply()
        AppCompatDelegate.setDefaultNightMode(mode.toNightPolicy().toAppCompat())
    }

    fun applyCachedOr(mode: ThemeMode?) {
        val resolved = mode ?: decodeTheme(cache.getString(CACHE_KEY, null))
        AppCompatDelegate.setDefaultNightMode(resolved.toNightPolicy().toAppCompat())
    }

    override fun apply(language: AppLanguage) {
        val tags = language.languageTag()
        val locales = if (tags == null) LocaleListCompat.getEmptyLocaleList()
        else LocaleListCompat.forLanguageTags(tags)
        AppCompatDelegate.setApplicationLocales(locales)
    }

    private fun NightPolicy.toAppCompat(): Int = when (this) {
        NightPolicy.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        NightPolicy.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        NightPolicy.FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    companion object {
        const val CACHE = "theme_cache"
        const val CACHE_KEY = "theme"
    }
}

object BlockPolicyCache {
    @Volatile var blockUnknown: Boolean = false
    @Volatile var blockedKeys: Set<String> = emptySet()
    @Volatile var allowedKeys: Set<String> = emptySet()
    @Volatile var mode: BlockMode = BlockMode.BLACKLIST
    /** Politique « Bloquer les appels suspects » : lue depuis les réglages de blocage. */
    @Volatile var blockSuspicious: Boolean = false
    @Volatile var silentEnabled: Boolean = false
    @Volatile var silentStartMin: Int = 22 * 60
    @Volatile var silentEndMin: Int = 7 * 60
    @Volatile var screeningRoleHeld: Boolean = false

    /** Instant présent exprimé en minutes depuis minuit (heure locale de l'appareil). */
    fun nowMinuteOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
        return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    }

    /** Plage horaire à appliquer au screening, ou `null` lorsque le mode silencieux est inactif. */
    fun silentWindowOrNull(): Pair<Int, Int>? =
        if (silentEnabled) silentStartMin to silentEndMin else null

    /** Numéro explicitement présent dans la liste noire (priorité absolue sur la liste blanche). */
    fun isBlockedNumber(number: String?): Boolean {
        val key = PhoneNumbers.comparisonKey(number)
        if (key.isEmpty()) return false
        return blockedKeys.any { PhoneNumbers.comparisonKey(it) == key || it == key }
    }

    /** Applique la politique courante à un appel entrant (screening toujours actif ici). */
    fun decide(
        number: String?,
        inContacts: Boolean,
        suspicious: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
    ): BlockAction {
        val window = silentWindowOrNull()
        return blockDecision(
            number = number,
            inContacts = inContacts,
            blocked = blockedKeys,
            screeningActive = true,
            allowed = allowedKeys,
            mode = mode,
            silentStartMin = window?.first,
            silentEndMin = window?.second,
            nowMin = nowMinuteOfDay(nowMillis),
            suspicious = suspicious && blockSuspicious,
        )
    }

    /** Motif de blocage lisible, journalisé pour la page dédiée aux appels bloqués. */
    fun reasonFor(number: String?, mode: BlockMode, suspicious: Boolean = false): String {
        if (BlockPolicyCache.isBlockedNumber(number)) return "BLACKLIST"
        if (suspicious) return "SUSPICIOUS"
        return when (mode) {
            BlockMode.WHITELIST -> "WHITELIST"
            BlockMode.CONTACTS_ONLY, BlockMode.BLOCK_UNKNOWN -> "UNKNOWN"
            BlockMode.BLACKLIST -> "POLICY"
        }
    }

    fun replace(keys: Set<String>) {
        blockedKeys = keys
    }
}

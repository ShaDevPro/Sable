package app.sable.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "sable_settings")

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

data class Settings(
    val undoSeconds: Int = 5,
    val deliveryReports: Boolean = true,
    val mmsDownload: String = "always",
    val mmsRoaming: Boolean = false,
    val defaultSubId: Int = -1,
    val easternDigits: Boolean = false,
    val language: String = "",
    val theme: String = "",
    val otpMask: Boolean = false,
    val otpDeleteDays: Int = 0,
    val linkExpand: Boolean = false,
    val swipeStart: String = "archive",
    val swipeEnd: String = "read",
    val bubbles: Boolean = true,
    val perContactChannel: Boolean = false,
    val appLock: Boolean = false,
    val backupTree: String = "",
    val backupDays: Int = 0,
    val backupPass: String = "",
    val onboardingDone: Boolean = false,
    val imported: Boolean = false,
    val splashSeen: Boolean = false,
)

/**
 * Politique de blocage partagée entre Sable et DualPhone.
 * [mode] reprend l'énumération `BlockMode` côté DualPhone.
 */
data class BlockPolicy(
    val mode: String = "BLACKLIST",
    val silentEnabled: Boolean = false,
    val silentStartMin: Int = 22 * 60,
    val silentEndMin: Int = 7 * 60,
) {
    val windowOrNull: Pair<Int, Int>? get() = if (silentEnabled) silentStartMin to silentEndMin else null
}

class SettingsStore(context: Context, private val vault: Vault = Vault(context)) {
    private val dataStore = context.applicationContext.settingsDataStore

    val flow: Flow<Settings> = dataStore.data
        .map { it.toSettings() }
        .catch { emit(Settings()) }

    val sharedBlockedFlow: Flow<Set<String>> = dataStore.data
        .map { parseSharedBlocks(it[Keys.sharedBlockedNumbers]) }
        .catch { emit(emptySet()) }

    val sharedAllowedFlow: Flow<Set<String>> = dataStore.data
        .map { parseSharedBlocks(it[Keys.sharedAllowedNumbers]) }
        .catch { emit(emptySet()) }

    val blockPolicyFlow: Flow<BlockPolicy> = dataStore.data
        .map { it.toPolicy() }
        .catch { emit(BlockPolicy()) }

    /** Verrouillage du filtrage : true si un code PIN à 6 chiffres est défini. */
    val screeningLockFlow: Flow<Boolean> = dataStore.data
        .map { it[Keys.screeningPinHash] != null }
        .catch { emit(false) }

    val hiddenPasswordSetFlow: Flow<Boolean> = dataStore.data
        .map { it[Keys.hiddenPasswordHash] != null }
        .catch { emit(false) }

    val onlineCallerIdEnabledFlow: Flow<Boolean> = dataStore.data
        .map { it[Keys.onlineCallerIdEnabled] ?: false }
        .catch { emit(false) }

    val onlineCallerIdConnectedFlow: Flow<Boolean> = dataStore.data
        .map { it[Keys.onlineCallerIdSession1] != null || it[Keys.onlineCallerIdSession2] != null }
        .catch { emit(false) }

    suspend fun get(): Settings = flow.first()

    suspend fun setOnlineCallerIdEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.onlineCallerIdEnabled] = enabled }
    }

    suspend fun saveOnlineCallerIdSession(slot: Int, installationId: String?) {
        val key = onlineCallerIdSessionKey(slot)
        val encrypted = installationId?.takeIf(String::isNotBlank)?.let(vault::encrypt)
        dataStore.edit { values ->
            if (encrypted == null) values.remove(key) else values[key] = encrypted
        }
    }

    suspend fun onlineCallerIdSession(slot: Int): String? {
        val encrypted = dataStore.data.first()[onlineCallerIdSessionKey(slot)] ?: return null
        return vault.decrypt(encrypted)
    }

    /** Marque le splash de première installation comme déjà vu (jamais rejoué ensuite). */
    suspend fun setSplashSeen(value: Boolean) {
        update { it.copy(splashSeen = value) }
    }

    /** Marque l'onboarding comme terminé : ne sera plus affiché au lancement suivant. */
    suspend fun setOnboardingDone(value: Boolean) {
        update { it.copy(onboardingDone = value) }
    }

    suspend fun update(block: (Settings) -> Settings) {
        val current = get()
        val next = block(current)
        dataStore.edit { prefs -> prefs.write(next) }
    }

    suspend fun sharedAppearance(seedTheme: String, seedLanguage: String): Pair<String, String> {
        val prefs = dataStore.edit { values ->
            if (values[Keys.sharedAppearanceInitialized] != true) {
                if (values[Keys.theme].isNullOrBlank() && seedTheme.isNotBlank()) values[Keys.theme] = seedTheme
                if (values[Keys.language].isNullOrBlank() && seedLanguage.isNotBlank()) values[Keys.language] = seedLanguage
                values[Keys.sharedAppearanceInitialized] = true
            }
        }
        return (prefs[Keys.theme] ?: "") to (prefs[Keys.language] ?: "")
    }

    suspend fun setSharedAppearance(theme: String?, language: String?) {
        dataStore.edit { values ->
            theme?.let { values[Keys.theme] = it }
            language?.let { values[Keys.language] = it }
            values[Keys.sharedAppearanceInitialized] = true
        }
    }

    suspend fun sharedContactSim(contactId: Long): Int? {
        if (contactId <= 0L) return null
        return dataStore.data.first()[Keys.sharedContactSims]
            ?.split(';')
            ?.firstNotNullOfOrNull { entry ->
                val parts = entry.split(':', limit = 2)
                val id = parts.getOrNull(0)?.toLongOrNull()
                val subscriptionId = parts.getOrNull(1)?.toIntOrNull()
                if (id == contactId && subscriptionId != null) subscriptionId else null
            }
    }

    suspend fun setSharedContactSim(contactId: Long, subscriptionId: Int?) {
        if (contactId <= 0L) return
        dataStore.edit { values ->
            val entries = values[Keys.sharedContactSims]
                ?.split(';')
                ?.mapNotNull { entry ->
                    val parts = entry.split(':', limit = 2)
                    val id = parts.getOrNull(0)?.toLongOrNull()
                    val sim = parts.getOrNull(1)?.toIntOrNull()
                    if (id != null && sim != null) id to sim else null
                }
                .orEmpty()
                .toMap()
                .toMutableMap()
            if (subscriptionId == null) entries.remove(contactId)
            else entries[contactId] = subscriptionId
            if (entries.isEmpty()) values.remove(Keys.sharedContactSims)
            else values[Keys.sharedContactSims] = entries.entries.joinToString(";") { "${it.key}:${it.value}" }
        }
    }

    suspend fun sharedBlockedNumbers(): Set<String> =
        parseSharedBlocks(dataStore.data.first()[Keys.sharedBlockedNumbers])

    suspend fun seedSharedBlockedNumbers(source: String, numbers: Collection<String>) {
        val marker = when (source) {
            "app.sable", "com.dualphone.app" -> booleanPreferencesKey("shared_blocks_seeded_$source")
            else -> return
        }
        dataStore.edit { values ->
            if (values[marker] != true) {
                val merged = parseSharedBlocks(values[Keys.sharedBlockedNumbers]).toMutableSet()
                numbers.mapNotNullTo(merged, ::canonicalBlockedNumber)
                values[Keys.sharedBlockedNumbers] = merged.sorted().joinToString("\n")
                values[marker] = true
            }
        }
    }

    suspend fun setSharedBlockedNumber(number: String, blocked: Boolean) {
        val key = canonicalBlockedNumber(number) ?: return
        dataStore.edit { values ->
            val numbers = parseSharedBlocks(values[Keys.sharedBlockedNumbers]).toMutableSet()
            if (blocked) numbers.add(key) else numbers.remove(key)
            values[Keys.sharedBlockedNumbers] = numbers.sorted().joinToString("\n")
        }
    }

    suspend fun sharedAllowedNumbers(): Set<String> =
        parseSharedBlocks(dataStore.data.first()[Keys.sharedAllowedNumbers])

    suspend fun seedSharedAllowedNumbers(source: String, numbers: Collection<String>) {
        val marker = when (source) {
            "app.sable", "com.dualphone.app" -> booleanPreferencesKey("shared_allowed_seeded_$source")
            else -> return
        }
        dataStore.edit { values ->
            if (values[marker] != true) {
                val merged = parseSharedBlocks(values[Keys.sharedAllowedNumbers]).toMutableSet()
                numbers.mapNotNullTo(merged, ::canonicalBlockedNumber)
                values[Keys.sharedAllowedNumbers] = merged.sorted().joinToString("\n")
                values[marker] = true
            }
        }
    }

    suspend fun setSharedAllowedNumber(number: String, allowed: Boolean) {
        val key = canonicalBlockedNumber(number) ?: return
        dataStore.edit { values ->
            val numbers = parseSharedBlocks(values[Keys.sharedAllowedNumbers]).toMutableSet()
            if (allowed) numbers.add(key) else numbers.remove(key)
            values[Keys.sharedAllowedNumbers] = numbers.sorted().joinToString("\n")
        }
    }

    suspend fun blockPolicy(): BlockPolicy = dataStore.data.first().toPolicy()

    suspend fun setBlockPolicy(policy: BlockPolicy) {
        dataStore.edit { values ->
            values[Keys.blockMode] = policy.mode
            values[Keys.silentEnabled] = policy.silentEnabled
            values[Keys.silentStart] = policy.silentStartMin.coerceIn(0, 24 * 60 - 1)
            values[Keys.silentEnd] = policy.silentEndMin.coerceIn(0, 24 * 60 - 1)
        }
    }

    /** Définit (ou retire si [pin] est null) le code PIN de verrouillage du filtrage. */
    suspend fun setScreeningPin(pin: String?) {
        dataStore.edit { values ->
            if (pin.isNullOrBlank()) {
                values.remove(Keys.screeningPinSalt)
                values.remove(Keys.screeningPinHash)
            } else {
                val salt = ByteArray(8).also { bytes -> SecureRandom().nextBytes(bytes) }
                values[Keys.screeningPinSalt] = salt.toHex()
                values[Keys.screeningPinHash] = hashPin(pin, salt)
            }
        }
    }

    /** Vérifie le code PIN saisi contre l'empreinte enregistrée. */
    suspend fun screeningPinMatches(pin: String): Boolean {
        val prefs = dataStore.data.first()
        val saltHex = prefs[Keys.screeningPinSalt] ?: return false
        val expected = prefs[Keys.screeningPinHash] ?: return false
        return hashPin(pin, saltHex.hexToBytes()) == expected
    }

    suspend fun setHiddenPassword(password: String?) {
        require(password == null || password.length >= 4) { "Hidden-space password must be at least 4 characters." }
        dataStore.edit { values ->
            if (password == null) {
                values.remove(Keys.hiddenPasswordSalt)
                values.remove(Keys.hiddenPasswordHash)
            } else {
                val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                values[Keys.hiddenPasswordSalt] = salt.toHex()
                values[Keys.hiddenPasswordHash] = hashPin(password, salt)
            }
        }
    }

    suspend fun hiddenPasswordMatches(password: String): Boolean {
        val prefs = dataStore.data.first()
        val saltHex = prefs[Keys.hiddenPasswordSalt] ?: return false
        val expected = prefs[Keys.hiddenPasswordHash] ?: return false
        return MessageDigest.isEqual(
            expected.hexToBytes(),
            hashPin(password, saltHex.hexToBytes()).hexToBytes(),
        )
    }

    private fun Preferences.toPolicy() = BlockPolicy(
        mode = this[Keys.blockMode]?.takeIf { it.isNotBlank() } ?: "BLACKLIST",
        silentEnabled = this[Keys.silentEnabled] ?: false,
        silentStartMin = this[Keys.silentStart] ?: 22 * 60,
        silentEndMin = this[Keys.silentEnd] ?: 7 * 60,
    )

    private fun parseSharedBlocks(value: String?): Set<String> =
        value.orEmpty().lineSequence().mapNotNull(::canonicalBlockedNumber).toSet()

    private fun canonicalBlockedNumber(number: String): String? {
        val trimmed = number.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any(Char::isLetter)) return trimmed.lowercase()
        val normalized = trimmed.filter { it.isDigit() || it == '+' }
        return normalized.takeIf(String::isNotEmpty)?.let {
            if (it.startsWith("00")) "+${it.drop(2)}" else it
        }
    }

    private fun Preferences.toSettings() = Settings(
        undoSeconds = (this[Keys.undo] ?: 5).coerceIn(3, 10),
        deliveryReports = this[Keys.delivery] ?: true,
        mmsDownload = this[Keys.mmsDownload] ?: "always",
        mmsRoaming = this[Keys.mmsRoaming] ?: false,
        defaultSubId = this[Keys.subId] ?: -1,
        easternDigits = this[Keys.eastern] ?: false,
        language = this[Keys.language] ?: "",
        theme = this[Keys.theme] ?: "",
        otpMask = this[Keys.otpMask] ?: false,
        otpDeleteDays = this[Keys.otpDays] ?: 0,
        linkExpand = this[Keys.linkExpand] ?: false,
        swipeStart = this[Keys.swipeStart] ?: "archive",
        swipeEnd = this[Keys.swipeEnd] ?: "read",
        bubbles = this[Keys.bubbles] ?: true,
        perContactChannel = this[Keys.perContact] ?: false,
        appLock = this[Keys.appLock] ?: false,
        backupTree = this[Keys.backupTree] ?: "",
        backupDays = this[Keys.backupDays] ?: 0,
        backupPass = this[Keys.backupPass] ?: "",
        onboardingDone = this[Keys.onboarding] ?: false,
        imported = this[Keys.imported] ?: false,
        splashSeen = this[Keys.splashSeen] ?: false,
    )

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: Settings) {
        this[Keys.undo] = s.undoSeconds.coerceIn(3, 10)
        this[Keys.delivery] = s.deliveryReports
        this[Keys.mmsDownload] = s.mmsDownload
        this[Keys.mmsRoaming] = s.mmsRoaming
        this[Keys.subId] = s.defaultSubId
        this[Keys.eastern] = s.easternDigits
        this[Keys.language] = s.language
        this[Keys.theme] = s.theme
        this[Keys.otpMask] = s.otpMask
        this[Keys.otpDays] = s.otpDeleteDays
        this[Keys.linkExpand] = s.linkExpand
        this[Keys.swipeStart] = s.swipeStart
        this[Keys.swipeEnd] = s.swipeEnd
        this[Keys.bubbles] = s.bubbles
        this[Keys.perContact] = s.perContactChannel
        this[Keys.appLock] = s.appLock
        this[Keys.backupTree] = s.backupTree
        this[Keys.backupDays] = s.backupDays
        this[Keys.backupPass] = s.backupPass
        this[Keys.onboarding] = s.onboardingDone
        this[Keys.imported] = s.imported
        this[Keys.splashSeen] = s.splashSeen
    }

    private object Keys {
        val undo = intPreferencesKey("undo")
        val delivery = booleanPreferencesKey("delivery")
        val mmsDownload = stringPreferencesKey("mms_download")
        val mmsRoaming = booleanPreferencesKey("mms_roaming")
        val subId = intPreferencesKey("sub_id")
        val eastern = booleanPreferencesKey("eastern")
        val language = stringPreferencesKey("language")
        val theme = stringPreferencesKey("theme")
        val otpMask = booleanPreferencesKey("otp_mask_preview")
        val otpDays = intPreferencesKey("otp_days")
        val linkExpand = booleanPreferencesKey("link_expand")
        val swipeStart = stringPreferencesKey("swipe_start")
        val swipeEnd = stringPreferencesKey("swipe_end")
        val bubbles = booleanPreferencesKey("bubbles")
        val perContact = booleanPreferencesKey("per_contact")
        val appLock = booleanPreferencesKey("app_lock")
        val backupTree = stringPreferencesKey("backup_tree")
        val backupDays = intPreferencesKey("backup_days")
        val backupPass = stringPreferencesKey("backup_pass")
        val onboarding = booleanPreferencesKey("onboarding")
        val imported = booleanPreferencesKey("imported")
        val splashSeen = booleanPreferencesKey("splash_seen")
        val sharedAppearanceInitialized = booleanPreferencesKey("shared_appearance_initialized")
        val sharedContactSims = stringPreferencesKey("shared_contact_sims")
        val sharedBlockedNumbers = stringPreferencesKey("shared_blocked_numbers")
        val sharedAllowedNumbers = stringPreferencesKey("shared_allowed_numbers")
        val blockMode = stringPreferencesKey("block_mode")
        val silentEnabled = booleanPreferencesKey("silent_enabled")
        val silentStart = intPreferencesKey("silent_start_min")
        val silentEnd = intPreferencesKey("silent_end_min")
        val screeningPinSalt = stringPreferencesKey("screening_pin_salt")
        val screeningPinHash = stringPreferencesKey("screening_pin_hash")
        val hiddenPasswordSalt = stringPreferencesKey("hidden_password_salt")
        val hiddenPasswordHash = stringPreferencesKey("hidden_password_hash")
        val onlineCallerIdEnabled = booleanPreferencesKey("online_caller_id_enabled")
        val onlineCallerIdSession1 = stringPreferencesKey("online_caller_id_session_1")
        val onlineCallerIdSession2 = stringPreferencesKey("online_caller_id_session_2")
    }

    private fun onlineCallerIdSessionKey(slot: Int) = when (slot) {
        0 -> Keys.onlineCallerIdSession1
        1 -> Keys.onlineCallerIdSession2
        else -> throw IllegalArgumentException("SIM slot must be 0 or 1")
    }
}

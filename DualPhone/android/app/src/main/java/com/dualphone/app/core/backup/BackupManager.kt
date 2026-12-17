package com.dualphone.app.core.backup

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.util.Base64
import androidx.core.content.ContextCompat
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.BlockMode
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.NameOrder
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.common.UserPreferences
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.common.EmailField
import com.dualphone.app.core.common.PhoneField
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.SaveResult
import com.dualphone.app.core.common.draftIsSavable
import com.dualphone.app.core.contacts.ContactDirectory
import com.dualphone.app.core.contacts.PhoneIndexSource
import com.dualphone.app.core.database.AllowedEntity
import com.dualphone.app.core.database.AppDatabase
import com.dualphone.app.core.database.BlockedCallEntity
import com.dualphone.app.core.database.BlockedEntity
import com.dualphone.app.core.database.CallerEntryEntity
import com.dualphone.app.core.database.ContactSimEntity
import com.dualphone.app.core.database.ContactSimStore
import com.dualphone.app.core.database.FavoriteOrderEntity
import com.dualphone.app.core.database.SpeedDialEntity
import com.dualphone.app.core.prefs.PreferencesRepository
import com.dualphone.app.core.telecom.CallLogSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class BackupOptions(
    val preferences: Boolean = true,
    val localData: Boolean = true,
    val callLog: Boolean = false,
    /** Contacts gérés par l'app : désormais inclus dans le JSON chiffré (T8). */
    val contacts: Boolean = true,
)

class BackupException(val code: String, cause: Throwable? = null) : Exception(code, cause)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val preferences: PreferencesRepository,
    private val callLog: CallLogSource,
    private val directory: ContactDirectory,
    private val index: PhoneIndexSource,
    private val contactSims: ContactSimStore,
) {
    suspend fun exportJson(uri: Uri, passphrase: String?): Int =
        exportJson(uri, passphrase, BackupOptions())

    suspend fun exportJson(uri: Uri, passphrase: String?, options: BackupOptions): Int {
        require(options.preferences || options.localData || options.callLog || options.contacts) {
            "Select at least one backup section."
        }
        val root = JSONObject()
            .put("version", FORMAT_VERSION)
            .put("exportedAt", System.currentTimeMillis())
        var count = 0

        if (options.preferences) {
            root.put("preferences", encodePreferences(preferences.preferences.first()))
            count++
        }
        if (options.localData) {
            val local = encodeLocalData()
            root.put("localData", local.first)
            count += local.second
        }
        if (options.contacts) {
            val contacts = encodeContacts()
            root.put("contacts", contacts.first)
            count += contacts.second
        }
        if (options.callLog) {
            if (!callLog.canRead()) throw BackupException(ERROR_PERMISSION)
            val entries = when (val resource = callLog.observe().first()) {
                is Resource.Ready -> resource.data
                Resource.PermissionRequired -> throw BackupException(ERROR_PERMISSION)
                is Resource.Error -> throw BackupException(ERROR_CALL_LOG, IllegalStateException(resource.code))
                Resource.Loading -> throw BackupException(ERROR_CALL_LOG)
            }
            val array = JSONArray()
            entries.forEach { entry ->
                array.put(
                    JSONObject()
                        .put("number", entry.number)
                        .put("type", callType(entry.kind))
                        .put("dateMillis", entry.dateMillis)
                        .put("durationSec", entry.durationSec)
                        .put("name", entry.name ?: JSONObject.NULL),
                )
            }
            root.put("callLog", array)
            count += array.length()
        }

        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        val output = if (passphrase.isNullOrBlank()) bytes else encrypt(bytes, passphrase)
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw BackupException(ERROR_WRITE)
        stream.use { it.write(output) }
        return count
    }

    suspend fun import(uri: Uri, passphrase: String?): Int = import(uri, passphrase, includeCallLog = true)

    suspend fun import(uri: Uri, passphrase: String?, includeCallLog: Boolean): Int =
        import(uri, passphrase, includeCallLog, includeContacts = true)

    suspend fun import(uri: Uri, passphrase: String?, includeCallLog: Boolean, includeContacts: Boolean): Int {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw BackupException(ERROR_READ)
        val text = bytes.toString(Charsets.UTF_8)
        val decoded = if (text.startsWith(ENCRYPTED_HEADER)) decrypt(text, passphrase) else bytes
        val root = try {
            JSONObject(decoded.toString(Charsets.UTF_8))
        } catch (error: JSONException) {
            throw BackupException(ERROR_INVALID_FILE, error)
        }
        if (root.optInt("version", -1) != FORMAT_VERSION) throw BackupException(ERROR_VERSION)

        var restored = 0
        try {
            root.objectOrNull("localData")?.let { restored += restoreLocalData(it) }
            if (includeCallLog) root.arrayOrNull("callLog")?.let { restored += restoreCallLog(it) }
            if (includeContacts) root.arrayOrNull("contacts")?.let { restored += restoreContacts(it) }
            root.objectOrNull("preferences")?.let {
                preferences.restore(decodePreferences(it))
                restored++
            }
        } catch (error: BackupException) {
            throw error
        } catch (error: JSONException) {
            throw BackupException(ERROR_INVALID_FILE, error)
        } catch (error: IllegalArgumentException) {
            throw BackupException(ERROR_INVALID_FILE, error)
        } catch (error: SecurityException) {
            throw BackupException(ERROR_PERMISSION, error)
        } catch (error: IOException) {
            throw BackupException(ERROR_WRITE, error)
        }
        return restored
    }

    private suspend fun encodeLocalData(): Pair<JSONObject, Int> {
        val dao = database.localDao()
        val blocked = dao.blockedNow()
        val allowed = dao.allowedNow()
        val speed = dao.speedNow()
        val favorites = dao.favoritesNow()
        val sims = dao.contactSimsNow()
        val blockedCalls = dao.blockedCallsNow()
        val callers = dao.callersNow()

        return JSONObject()
            .put("blockedNumbers", JSONArray().apply {
                blocked.forEach { put(JSONObject().put("normalized", it.normalized).put("display", it.display).put("createdAt", it.createdAt)) }
            })
            .put("allowedNumbers", JSONArray().apply {
                allowed.forEach { put(JSONObject().put("normalized", it.normalized).put("display", it.display).put("createdAt", it.createdAt)) }
            })
            .put("speedDial", JSONArray().apply {
                speed.forEach { put(JSONObject().put("slot", it.slot).put("contactId", it.contactId).put("number", it.number).put("name", it.name)) }
            })
            .put("favoriteOrder", JSONArray().apply {
                favorites.forEach { put(JSONObject().put("contactId", it.contactId).put("position", it.position)) }
            })
            .put("contactSim", JSONArray().apply {
                sims.forEach { put(JSONObject().put("contactId", it.contactId).put("subscriptionId", it.subscriptionId)) }
            })
            .put("blockedCallLogs", JSONArray().apply {
                blockedCalls.forEach {
                    put(
                        JSONObject()
                            .put("number", it.number)
                            .put("normalized", it.normalized)
                            .put("name", it.name ?: JSONObject.NULL)
                            .put("at", it.at)
                            .put("reason", it.reason),
                    )
                }
            })
            .put("callerDirectory", JSONArray().apply {
                callers.forEach {
                    put(
                        JSONObject()
                            .put("key", it.key)
                            .put("displayNumber", it.displayNumber)
                            .put("name", it.name)
                            .put("badge", it.badge ?: JSONObject.NULL)
                            .put("source", it.source)
                            .put("isSpam", it.isSpam)
                            .put("updatedAt", it.updatedAt),
                    )
                }
            }) to (blocked.size + allowed.size + speed.size + favorites.size + sims.size + blockedCalls.size + callers.size)
    }

    private suspend fun restoreLocalData(local: JSONObject): Int {
        val dao = database.localDao()
        var count = 0

        val blocked = local.array("blockedNumbers").objects().map {
            BlockedEntity(it.getString("normalized"), it.getString("display"), it.optLong("createdAt"))
        }
        dao.restoreBlocks(blocked)
        count += blocked.size

        val allowed = local.array("allowedNumbers").objects().map {
            AllowedEntity(it.getString("normalized"), it.getString("display"), it.optLong("createdAt"))
        }
        dao.restoreAllowed(allowed)
        count += allowed.size

        val speed = local.array("speedDial").objects().map {
            SpeedDialEntity(it.getInt("slot"), it.getLong("contactId"), it.getString("number"), it.getString("name"))
        }
        dao.restoreSpeed(speed)
        count += speed.size

        val favorites = local.array("favoriteOrder").objects().map {
            FavoriteOrderEntity(it.getLong("contactId"), it.getInt("position"))
        }
        dao.restoreFavorites(favorites)
        count += favorites.size

        val sims = local.array("contactSim").objects().map {
            ContactSimEntity(it.getLong("contactId"), it.getInt("subscriptionId"))
        }
        dao.restoreContactSims(sims)
        count += sims.size

        local.array("blockedCallLogs").objects().forEach { item ->
            val number = item.getString("number")
            val at = item.getLong("at")
            val reason = item.getString("reason")
            if (dao.blockedCallExists(number, at, reason) == 0) {
                dao.insertBlockedCall(
                    BlockedCallEntity(
                        number = number,
                        normalized = item.getString("normalized"),
                        name = item.nullableString("name"),
                        at = at,
                        reason = reason,
                    ),
                )
                count++
            }
        }

        val callers = local.array("callerDirectory").objects().map {
            CallerEntryEntity(
                key = it.getString("key"),
                displayNumber = it.getString("displayNumber"),
                name = it.getString("name"),
                badge = it.nullableString("badge"),
                source = it.getString("source"),
                isSpam = it.getBoolean("isSpam"),
                updatedAt = it.getLong("updatedAt"),
            )
        }
        dao.restoreCallers(callers)
        count += callers.size
        return count
    }

    private suspend fun restoreCallLog(entries: JSONArray): Int {
        if (!hasPermission(Manifest.permission.WRITE_CALL_LOG)) throw BackupException(ERROR_PERMISSION)
        var count = 0
        val resolver = context.contentResolver
        entries.objects().forEach { entry ->
            val number = entry.getString("number")
            val type = entry.getInt("type")
            if (type !in CALL_TYPES) throw BackupException(ERROR_INVALID_FILE)
            val date = entry.getLong("dateMillis")
            val duration = entry.getLong("durationSec")
            val exists = resolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID),
                "${CallLog.Calls.NUMBER}=? AND ${CallLog.Calls.TYPE}=? AND ${CallLog.Calls.DATE}=?",
                arrayOf(number, type.toString(), date.toString()),
                null,
            )?.use { it.moveToFirst() } ?: false
            if (exists) return@forEach
            val values = ContentValues().apply {
                put(CallLog.Calls.NUMBER, number)
                put(CallLog.Calls.TYPE, type)
                put(CallLog.Calls.DATE, date)
                put(CallLog.Calls.DURATION, duration)
                entry.nullableString("name")?.let { put(CallLog.Calls.CACHED_NAME, it) }
            }
            resolver.insert(CallLog.Calls.CONTENT_URI, values) ?: throw BackupException(ERROR_WRITE)
            count++
        }
        return count
    }

    /**
     * Chantier T8 : contacts gérés par l'app (nom, numéros, e-mails, favoris,
     * SIM par contact) sérialisés dans le JSON de sauvegarde chiffré.
     */
    private suspend fun encodeContacts(): Pair<JSONArray, Int> {
        if (!directory.canRead()) throw BackupException(ERROR_PERMISSION)
        val summaries = when (val resource = directory.observeSummaries().first()) {
            is Resource.Ready -> resource.data
            Resource.PermissionRequired -> throw BackupException(ERROR_PERMISSION)
            is Resource.Error -> throw BackupException(ERROR_CONTACTS, IllegalStateException(resource.code))
            Resource.Loading -> throw BackupException(ERROR_CONTACTS)
        }
        val array = JSONArray()
        summaries.forEach { summary ->
            val detail = directory.details(summary.id) ?: return@forEach
            val phones = detail.phones.filter { it.value.isNotBlank() }
            val emails = detail.emails.filter { it.value.isNotBlank() }
            if (phones.isEmpty() && emails.isEmpty() &&
                detail.summary.displayName.isBlank() &&
                detail.summary.givenName.isBlank() && detail.summary.familyName.isBlank()
            ) {
                return@forEach
            }
            val sim = runCatching { contactSims.get(summary.id) }.getOrNull()
            array.put(
                JSONObject()
                    .put("displayName", detail.summary.displayName)
                    .put("givenName", detail.summary.givenName)
                    .put("familyName", detail.summary.familyName)
                    .put("organization", detail.summary.organization)
                    .put("starred", detail.summary.starred)
                    .put(
                        "phones",
                        JSONArray().apply {
                            phones.forEach { phone ->
                                put(
                                    JSONObject()
                                        .put("value", phone.value)
                                        .put("type", phone.type)
                                        .put("primary", phone.primary),
                                )
                            }
                        },
                    )
                    .put(
                        "emails",
                        JSONArray().apply {
                            emails.forEach { email ->
                                put(JSONObject().put("value", email.value).put("type", email.type))
                            }
                        },
                    )
                    .put("sim", sim ?: JSONObject.NULL),
            )
        }
        return array to array.length()
    }

    /** Restaure les contacts du JSON : dédoublonnage par numéro, puis favoris + SIM. */
    private suspend fun restoreContacts(items: JSONArray): Int {
        if (!directory.canWrite()) throw BackupException(ERROR_PERMISSION)
        val parsed = items.objects()
            .map { it to decodeContact(it) }
            .filter { draftIsSavable(it.second) }
        if (parsed.isEmpty()) return 0

        val existingKeys = index.observe().first()
            .mapTo(mutableSetOf()) { entry ->
                PhoneNumbers.comparisonKey(entry.number).ifBlank { PhoneNumbers.digits(entry.number) }
            }
        data class PendingMeta(val draft: ContactDraft, val starred: Boolean, val sim: Int?)

        val pending = mutableListOf<PendingMeta>()
        var count = 0
        parsed.forEach { (item, draft) ->
            val keys = draft.phones.map { phone ->
                PhoneNumbers.comparisonKey(phone.number).ifBlank { PhoneNumbers.digits(phone.number) }
            }.filter(String::isNotEmpty)
            // Dédoublonnage : un contact existant possède déjà l'un des numéros.
            if (keys.isNotEmpty() && keys.any { it in existingKeys }) return@forEach
            existingKeys.addAll(keys)
            val sim = if (item.isNull("sim")) null else item.optInt("sim").takeIf { it >= 0 }
            if (directory.save(draft) is SaveResult.Saved) {
                pending += PendingMeta(draft, draft.starred, sim)
                count++
            }
        }
        if (pending.isEmpty()) return count

        // Favoris + SIM : après insertion, on retrouve chaque nouveau contact par son numéro.
        val freshByKey = index.observe().first()
            .mapNotNull { entry ->
                val key = PhoneNumbers.comparisonKey(entry.number).ifBlank { PhoneNumbers.digits(entry.number) }
                if (key.isEmpty()) null else key to entry.contactId
            }
            .toMap()
        pending.forEach { meta ->
            val key = meta.draft.phones.firstOrNull { it.number.isNotBlank() }
                ?.let { PhoneNumbers.comparisonKey(it.number).ifBlank { PhoneNumbers.digits(it.number) } }
                ?: return@forEach
            val contactId = freshByKey[key] ?: return@forEach
            if (meta.starred) runCatching { directory.setStarred(contactId, true) }
            meta.sim?.let { sim -> runCatching { contactSims.set(contactId, sim) } }
        }
        return count
    }

    private fun decodeContact(item: JSONObject): ContactDraft {
        val phones = (item.optJSONArray("phones")?.objects().orEmpty()).map { phone ->
            PhoneField(
                number = phone.getString("value"),
                type = phone.optInt("type", 2),
                primary = phone.optBoolean("primary", false),
            )
        }.let { parsed ->
            when {
                parsed.isEmpty() -> listOf(PhoneField(primary = true))
                parsed.none { it.primary } -> parsed.mapIndexed { idx, field ->
                    if (idx == 0) field.copy(primary = true) else field
                }
                else -> parsed
            }
        }
        val emails = (item.optJSONArray("emails")?.objects().orEmpty()).map { email ->
            EmailField(value = email.getString("value"), type = email.optInt("type", 1))
        }
        return ContactDraft(
            givenName = item.optString("givenName"),
            familyName = item.optString("familyName"),
            company = item.optString("organization"),
            phones = phones,
            emails = emails,
            starred = item.optBoolean("starred", false),
        )
    }

    private fun encodePreferences(value: UserPreferences): JSONObject = JSONObject()
        .put("themeMode", value.themeMode.name)
        .put("language", value.language.name)
        .put("nameOrder", value.nameOrder.name)
        .put("sortByFamily", value.sortByFamily)
        .put("preferredSubscriptionId", value.preferredSubscriptionId ?: JSONObject.NULL)
        .put("blockMode", value.blockMode.name)
        .put("silentEnabled", value.silentEnabled)
        .put("silentStartMin", value.silentStartMin)
        .put("silentEndMin", value.silentEndMin)
        .put("onboardingDone", value.onboardingDone)
        .put("splashSeen", value.splashSeen)
        .put("haptics", value.haptics)
        .put("vibrateOnAnswer", value.vibrateOnAnswer)
        .put("vibrateOnHangup", value.vibrateOnHangup)
        .put("quickReplies", JSONArray(value.quickReplies))
        .put("callerIdEnabled", value.callerIdEnabled)
        .put("callerIdOnline", value.callerIdOnline)

    private fun decodePreferences(json: JSONObject): UserPreferences = UserPreferences(
        themeMode = parseEnum(json.getString("themeMode")),
        language = parseEnum(json.getString("language")),
        nameOrder = parseEnum(json.getString("nameOrder")),
        sortByFamily = json.getBoolean("sortByFamily"),
        preferredSubscriptionId = if (json.isNull("preferredSubscriptionId")) null else json.getInt("preferredSubscriptionId"),
        blockMode = parseEnum(json.getString("blockMode")),
        silentEnabled = json.getBoolean("silentEnabled"),
        silentStartMin = json.getInt("silentStartMin"),
        silentEndMin = json.getInt("silentEndMin"),
        onboardingDone = json.getBoolean("onboardingDone"),
        splashSeen = json.getBoolean("splashSeen"),
        haptics = json.getBoolean("haptics"),
        vibrateOnAnswer = json.getBoolean("vibrateOnAnswer"),
        vibrateOnHangup = json.getBoolean("vibrateOnHangup"),
        quickReplies = json.getJSONArray("quickReplies").let { array ->
            (0 until array.length()).map(array::getString)
        },
        callerIdEnabled = json.getBoolean("callerIdEnabled"),
        callerIdOnline = json.getBoolean("callerIdOnline"),
    )

    private fun encrypt(bytes: ByteArray, passphrase: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(128, iv))
        val payload = cipher.doFinal(bytes)
        return buildString {
            append(ENCRYPTED_HEADER)
            append(Base64.encodeToString(salt, Base64.NO_WRAP)).append('\n')
            append(Base64.encodeToString(iv, Base64.NO_WRAP)).append('\n')
            append(Base64.encodeToString(payload, Base64.NO_WRAP))
        }.toByteArray(Charsets.UTF_8)
    }

    private fun decrypt(text: String, passphrase: String?): ByteArray {
        if (passphrase.isNullOrBlank()) throw BackupException(ERROR_PASSWORD_REQUIRED)
        try {
            val lines = text.split('\n')
            if (lines.size != 4 || lines[0] != ENCRYPTED_HEADER.trimEnd()) throw BackupException(ERROR_INVALID_FILE)
            val salt = Base64.decode(lines[1], Base64.NO_WRAP)
            val iv = Base64.decode(lines[2], Base64.NO_WRAP)
            val payload = Base64.decode(lines[3], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(128, iv))
            return cipher.doFinal(payload)
        } catch (error: BackupException) {
            throw error
        } catch (error: AEADBadTagException) {
            throw BackupException(ERROR_BAD_PASSWORD, error)
        } catch (error: IllegalArgumentException) {
            throw BackupException(ERROR_INVALID_FILE, error)
        } catch (error: GeneralSecurityException) {
            throw BackupException(ERROR_BAD_PASSWORD, error)
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return try {
            SecretKeySpec(
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
                "AES",
            )
        } finally {
            spec.clearPassword()
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun callType(kind: CallKind): Int = when (kind) {
        CallKind.INCOMING -> CallLog.Calls.INCOMING_TYPE
        CallKind.OUTGOING -> CallLog.Calls.OUTGOING_TYPE
        CallKind.MISSED -> CallLog.Calls.MISSED_TYPE
        CallKind.REJECTED -> CallLog.Calls.REJECTED_TYPE
        CallKind.BLOCKED -> CallLog.Calls.BLOCKED_TYPE
        CallKind.VOICEMAIL -> CallLog.Calls.VOICEMAIL_TYPE
        CallKind.ANSWERED_EXTERNALLY -> CallLog.Calls.ANSWERED_EXTERNALLY_TYPE
        CallKind.UNKNOWN -> CallLog.Calls.OUTGOING_TYPE
    }

    private inline fun <reified T : Enum<T>> parseEnum(value: String): T =
        enumValues<T>().firstOrNull { it.name == value } ?: throw BackupException(ERROR_INVALID_FILE)

    private fun JSONObject.array(key: String): JSONArray =
        (arrayOrNull(key) ?: JSONArray())

    private fun JSONObject.arrayOrNull(key: String): JSONArray? {
        if (!has(key)) return null
        return optJSONArray(key) ?: throw BackupException(ERROR_INVALID_FILE)
    }

    private fun JSONObject.objectOrNull(key: String): JSONObject? {
        if (!has(key)) return null
        return optJSONObject(key) ?: throw BackupException(ERROR_INVALID_FILE)
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { index ->
        optJSONObject(index) ?: throw BackupException(ERROR_INVALID_FILE)
    }

    private fun JSONObject.nullableString(key: String): String? =
        if (isNull(key)) null else getString(key)

    companion object {
        private const val FORMAT_VERSION = 1
        private const val ENCRYPTED_HEADER = "DPHONEENC1\n"
        private const val PBKDF2_ITERATIONS = 150_000
        private val CALL_TYPES = setOf(
            CallLog.Calls.INCOMING_TYPE,
            CallLog.Calls.OUTGOING_TYPE,
            CallLog.Calls.MISSED_TYPE,
            CallLog.Calls.REJECTED_TYPE,
            CallLog.Calls.BLOCKED_TYPE,
            CallLog.Calls.VOICEMAIL_TYPE,
            CallLog.Calls.ANSWERED_EXTERNALLY_TYPE,
        )
        const val ERROR_INVALID_FILE = "invalid_file"
        const val ERROR_VERSION = "unsupported_version"
        const val ERROR_PASSWORD_REQUIRED = "password_required"
        const val ERROR_BAD_PASSWORD = "bad_password"
        const val ERROR_PERMISSION = "permission"
        const val ERROR_READ = "read_failed"
        const val ERROR_WRITE = "write_failed"
        const val ERROR_CALL_LOG = "call_log_failed"
        const val ERROR_CONTACTS = "contacts_failed"
    }
}

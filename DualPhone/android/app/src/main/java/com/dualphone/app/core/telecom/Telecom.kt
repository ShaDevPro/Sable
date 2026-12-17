package com.dualphone.app.core.telecom

import android.Manifest
import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.dualphone.app.core.common.AudioRouteKind
import com.dualphone.app.core.common.BlockOutcome
import com.dualphone.app.core.common.CallEntry
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.PlaceCallResult
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.database.BlockDirectory
import com.dualphone.app.core.permissions.granted
import com.dualphone.app.core.prefs.BlockPolicyCache
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

interface CallLogSource {
    fun observe(): Flow<Resource<List<CallEntry>>>
    fun refresh()
    suspend fun delete(ids: List<Long>): Int
    suspend fun deleteAll(): Int
    suspend fun markRead(ids: List<Long>): Boolean
    fun canRead(): Boolean
}

interface TelecomGateway {
    fun observeSims(): Flow<List<SimLine>>
    fun isDefaultDialer(): Boolean
    fun dialerRoleIntent(): Intent?
    fun isCallScreeningRoleHeld(): Boolean
    fun screeningRoleIntent(): Intent?
    fun placeCall(number: String, subscriptionId: Int?): PlaceCallResult
    fun sendServiceCode(code: String, subscriptionId: Int?): ServiceCodeResult
    /** IMEI de l'appareil, un par emplacement ; vide si la permission manque. Aucune SIM requise. */
    fun imeiNumbers(): List<String>

    /**
     * Exécute un numéro OU un code USSD/MMI sur le compte donné. Les codes partent
     * toujours avec un compte explicite (le composeur système n'est jamais sollicité) :
     * c'est la voie qui fonctionne de façon fiable sur les appareils bi-SIM.
     */
    fun dial(number: String, subscriptionId: Int?): PlaceCallResult

    /**
     * API USSD officielle (TelephonyManager.sendUssdRequest) : exécute le code
     * localement et renvoie la réponse. null si indisponible ou échec.
     */
    suspend fun ussdRequest(code: String, subscriptionId: Int?): String?
    fun voiceMailNumber(subscriptionId: Int?): String?
    fun silenceRinger()
    fun handoffCall(number: String): Intent
    suspend fun blockNumber(number: String, directory: BlockDirectory): BlockOutcome
    suspend fun unblockNumber(number: String, directory: BlockDirectory)
    fun systemBlockedNumbers(): List<String>
    fun canUseSystemBlock(): Boolean
    fun simLines(): List<SimLine>
}

@Singleton
class AndroidCallLogSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val telecom: TelecomGateway,
) : CallLogSource {
    private val resolver get() = context.contentResolver
    private val refreshRequests = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override fun canRead() = context.granted(Manifest.permission.READ_CALL_LOG)

    override fun refresh() {
        refreshRequests.tryEmit(Unit)
    }

    override fun observe(): Flow<Resource<List<CallEntry>>> = merge(
        callbackFlow {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) { trySend(Unit) }
            }
            val observing = canRead()
            if (observing) {
                resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
                resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
            }
            trySend(Unit)
            awaitClose {
                if (observing) resolver.unregisterContentObserver(observer)
            }
        },
        refreshRequests,
    ).map {
        if (!canRead()) Resource.PermissionRequired
        else try {
            Resource.Ready(load())
        } catch (e: SecurityException) {
            Resource.PermissionRequired
        } catch (e: Exception) {
            Resource.Error(e.javaClass.simpleName)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun delete(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        if (!context.granted(Manifest.permission.WRITE_CALL_LOG)) return@withContext 0
        var count = 0
        ids.distinct().forEach { id ->
            count += resolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID}=?", arrayOf(id.toString()))
        }
        count
    }

    override suspend fun deleteAll(): Int = withContext(Dispatchers.IO) {
        if (!context.granted(Manifest.permission.WRITE_CALL_LOG)) return@withContext 0
        resolver.delete(CallLog.Calls.CONTENT_URI, null, null)
    }

    override suspend fun markRead(ids: List<Long>): Boolean = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext true
        if (!context.granted(Manifest.permission.WRITE_CALL_LOG)) return@withContext false
        val values = ContentValues().apply {
            put(CallLog.Calls.NEW, 0)
            put(CallLog.Calls.IS_READ, 1)
        }
        ids.distinct().forEach { id ->
            resolver.update(
                CallLog.Calls.CONTENT_URI,
                values,
                "${CallLog.Calls._ID}=? AND ${CallLog.Calls.TYPE}=?",
                arrayOf(id.toString(), CallLog.Calls.MISSED_TYPE.toString()),
            )
        }
        true
    }

    private fun load(): List<CallEntry> {
        val sims = telecom.simLines()
        val out = mutableListOf<CallEntry>()
        val projection = mutableListOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID,
            CallLog.Calls.NUMBER_PRESENTATION,
            CallLog.Calls.NEW,
        )
        projection += CallLog.Calls.CACHED_PHOTO_URI
        queryCallLog(projection)?.use { c ->
            val photoColumn = c.getColumnIndex(CallLog.Calls.CACHED_PHOTO_URI)
            while (c.moveToNext()) {
                val restricted = c.int(CallLog.Calls.NUMBER_PRESENTATION) == CallLog.Calls.PRESENTATION_RESTRICTED
                val number = if (restricted) "" else c.str(CallLog.Calls.NUMBER).orEmpty()
                val accountId = c.str(CallLog.Calls.PHONE_ACCOUNT_ID)
                val kind = mapKind(c.int(CallLog.Calls.TYPE))
                // Les appels interceptés par le filtre quittent le journal principal :
                // ils restent consultables dans la page « Appels bloqués ».
                if (kind == CallKind.BLOCKED || BlockPolicyCache.isBlockedNumber(number)) continue
                out += CallEntry(
                    id = c.lng(CallLog.Calls._ID),
                    number = number,
                    normalized = PhoneNumbers.normalize(number),
                    presentationRestricted = restricted,
                    name = c.str(CallLog.Calls.CACHED_NAME)?.takeIf { it.isNotBlank() },
                    photoUri = photoColumn.takeIf { it >= 0 }?.let(c::getString)?.takeIf { it.isNotBlank() },
                    kind = kind,
                    dateMillis = c.lng(CallLog.Calls.DATE),
                    durationSec = c.lng(CallLog.Calls.DURATION),
                    phoneAccountId = accountId,
                    simLabel = labelFor(accountId, sims),
                    isNew = c.int(CallLog.Calls.NEW) == 1,
                )
            }
        }
        return out
    }

    private fun queryCallLog(projection: List<String>): Cursor? {
        return try {
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                projection.toTypedArray(),
                null,
                null,
                "${CallLog.Calls.DATE} DESC, ${CallLog.Calls._ID} DESC",
            )
        } catch (error: IllegalArgumentException) {
            if (CallLog.Calls.CACHED_PHOTO_URI !in projection) throw error
            Log.w(TAG, "Call log provider rejected its optional cached photo column; retrying without it.", error)
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                projection.filterNot { it == CallLog.Calls.CACHED_PHOTO_URI }.toTypedArray(),
                null,
                null,
                "${CallLog.Calls.DATE} DESC, ${CallLog.Calls._ID} DESC",
            )
        }
    }

    private companion object {
        const val TAG = "DualPhoneCallLog"
    }

    private fun labelFor(accountId: String?, sims: List<SimLine>): String? {
        if (accountId.isNullOrBlank()) return null
        val asInt = accountId.toIntOrNull()
        sims.firstOrNull { it.subscriptionId == asInt || accountId.contains(it.subscriptionId.toString()) }?.let {
            return it.carrier.ifBlank { it.displayName }.ifBlank { "SIM ${it.slotIndex + 1}" }
        }
        return accountId.take(18)
    }

    private fun mapKind(type: Int): CallKind = when (type) {
        CallLog.Calls.INCOMING_TYPE -> CallKind.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> CallKind.OUTGOING
        CallLog.Calls.MISSED_TYPE -> CallKind.MISSED
        CallLog.Calls.REJECTED_TYPE -> CallKind.REJECTED
        CallLog.Calls.BLOCKED_TYPE -> CallKind.BLOCKED
        CallLog.Calls.VOICEMAIL_TYPE -> CallKind.VOICEMAIL
        CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> CallKind.ANSWERED_EXTERNALLY
        else -> CallKind.UNKNOWN
    }
}

@Singleton
class AndroidTelecomGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : TelecomGateway {

    private companion object {
        const val TAG = "DualPhoneTelecom"
    }

    private val telecom: TelecomManager?
        get() = context.getSystemService(TelecomManager::class.java)

    private val subscriptions: SubscriptionManager?
        get() = context.getSystemService(SubscriptionManager::class.java)

    override fun isDefaultDialer(): Boolean {
        val tm = telecom ?: return false
        return if (Build.VERSION.SDK_INT >= 29) {
            val role = context.getSystemService(android.app.role.RoleManager::class.java)
            role?.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER) == true
        } else {
            tm.defaultDialerPackage == context.packageName
        }
    }

    override fun dialerRoleIntent(): Intent? {
        if (Build.VERSION.SDK_INT >= 29) {
            val role = context.getSystemService(android.app.role.RoleManager::class.java) ?: return null
            if (!role.isRoleAvailable(android.app.role.RoleManager.ROLE_DIALER)) return null
            if (role.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER)) return null
            return role.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER)
        }
        return Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
            .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
    }

    override fun isCallScreeningRoleHeld(): Boolean {
        if (Build.VERSION.SDK_INT < 29) return isDefaultDialer()
        val role = context.getSystemService(android.app.role.RoleManager::class.java) ?: return false
        return role.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING) || isDefaultDialer()
    }

    override fun screeningRoleIntent(): Intent? {
        if (Build.VERSION.SDK_INT < 29) return null
        val role = context.getSystemService(android.app.role.RoleManager::class.java) ?: return null
        if (!role.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)) return null
        if (role.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)) return null
        return role.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING)
    }

    override fun observeSims(): Flow<List<SimLine>> = callbackFlow {
        val manager = subscriptions
        val observesSubscriptions = manager != null && context.granted(Manifest.permission.READ_PHONE_STATE)
        val listener = withContext(Dispatchers.Main.immediate) {
            object : SubscriptionManager.OnSubscriptionsChangedListener() {
                override fun onSubscriptionsChanged() { trySend(simLines()) }
            }
        }
        trySend(simLines())
        if (observesSubscriptions) {
            withContext(Dispatchers.Main.immediate) {
                manager?.addOnSubscriptionsChangedListener(ContextCompat.getMainExecutor(context), listener)
            }
        }
        awaitClose {
            if (observesSubscriptions) {
                ContextCompat.getMainExecutor(context).execute {
                    manager?.removeOnSubscriptionsChangedListener(listener)
                }
            }
        }
    }.flowOn(Dispatchers.Default)

    override fun simLines(): List<SimLine> {
        if (!context.granted(Manifest.permission.READ_PHONE_STATE)) return emptyList()
        val manager = subscriptions ?: return emptyList()
        val activeIds = manager.activeSubscriptionInfoList.orEmpty().map { it.subscriptionId }.toSet()
        return manager.activeSubscriptionInfoList.orEmpty().map { info ->
            val number = readNumber(manager, info.subscriptionId, info.number)
            SimLine(
                subscriptionId = info.subscriptionId,
                slotIndex = info.simSlotIndex,
                carrier = info.carrierName?.toString().orEmpty(),
                number = number,
                displayName = info.displayName?.toString().orEmpty(),
                active = info.subscriptionId in activeIds,
            )
        }.sortedBy { it.slotIndex }
    }

    override fun placeCall(number: String, subscriptionId: Int?): PlaceCallResult {
        val sanitized = PhoneNumbers.sanitizeDialInput(number)
        if (PhoneNumbers.digits(sanitized).isEmpty() && sanitized.none { it == '*' || it == '#' }) {
            return PlaceCallResult.EmptyNumber
        }
        if (!isDefaultDialer()) return PlaceCallResult.NeedsRole(sanitized)
        if (!context.granted(Manifest.permission.CALL_PHONE)) return PlaceCallResult.PermissionRequired
        val tm = telecom ?: return PlaceCallResult.Failed("NO_TELECOM")
        return try {
            val extras = Bundle()
            subscriptionId?.let { id -> handleFor(id) }?.let { handle ->
                extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
            }
            tm.placeCall(Uri.fromParts("tel", sanitized, null), extras)
            if (PhoneNumbers.isEmergency(sanitized) && context.granted(Manifest.permission.READ_PHONE_STATE)) {
                val handler = Handler(Looper.getMainLooper())
                val bringToFront = Runnable {
                    try {
                        tm.showInCallScreen(false)
                    } catch (_: SecurityException) {
                    } catch (_: Exception) {
                    }
                }
                handler.postDelayed(bringToFront, 450L)
                handler.postDelayed(bringToFront, 1100L)
            }
            PlaceCallResult.Placed
        } catch (_: SecurityException) {
            PlaceCallResult.NeedsRole(sanitized)
        } catch (e: Exception) {
            PlaceCallResult.Failed(e.javaClass.simpleName)
        }
    }

    override fun handoffCall(number: String): Intent =
        Intent(Intent.ACTION_CALL, Uri.fromParts("tel", PhoneNumbers.sanitizeDialInput(number), null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Envoie un code de service opérateur (MMI/SS) via TelecomManager.placeCall :
     * le système traite le code et affiche son propre dialogue de résultat.
     * Pas de garde "composeur par défaut" : les MMI sont traités par Telecom
     * avec la permission CALL_PHONE, déjà requise au manifest.
     */
    override fun sendServiceCode(code: String, subscriptionId: Int?): ServiceCodeResult {
        val sanitized = PhoneNumbers.sanitizeDialInput(code)
        if (sanitized.none { it == '*' || it == '#' } && PhoneNumbers.digits(sanitized).isEmpty()) {
            return ServiceCodeResult.Failed
        }
        if (!context.granted(Manifest.permission.CALL_PHONE)) return ServiceCodeResult.PermissionRequired
        val tm = telecom ?: return ServiceCodeResult.Failed
        return try {
            val extras = Bundle()
            subscriptionId?.let { id -> handleFor(id) }?.let { handle ->
                extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
            }
            tm.placeCall(Uri.fromParts("tel", sanitized, null), extras)
            ServiceCodeResult.Placed
        } catch (_: SecurityException) {
            ServiceCodeResult.PermissionRequired
        } catch (_: Exception) {
            ServiceCodeResult.Failed
        }
    }

    /**
     * IMEI par emplacement, lu localement dans TelephonyManager : aucun appel,
     * aucune SIM et aucun compte Telecom ne sont nécessaires (*#06#).
     * Android 10+ verrouille getImei pour les apps tierces (même composeur par
     * défaut) : chaque tentative est journalisée pour diagnostiquer l'appareil.
     */
    override fun imeiNumbers(): List<String> {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return emptyList()
        if (!context.granted(Manifest.permission.READ_PHONE_STATE)) {
            Log.d(TAG, "imei: READ_PHONE_STATE absent")
            return emptyList()
        }
        val out = mutableListOf<String>()
        try {
            val slots = if (Build.VERSION.SDK_INT >= 30) tm.activeModemCount else tm.phoneCount
            for (slot in 0 until slots) {
                try {
                    val imei = if (Build.VERSION.SDK_INT >= 26) tm.getImei(slot) else @Suppress("DEPRECATION") tm.getDeviceId(slot)
                    Log.d(TAG, "imei slot=$slot -> ${if (imei.isNullOrBlank()) "indisponible" else "ok"}")
                    if (!imei.isNullOrBlank()) out.add(imei)
                } catch (error: Exception) {
                    Log.d(TAG, "imei slot=$slot refus=${error.javaClass.simpleName}")
                }
            }
        } catch (error: Exception) {
            Log.d(TAG, "imei slots refus=${error.javaClass.simpleName}")
        }
        if (out.isEmpty()) {
            // Dernier recours : propriétés système Qualcomm (souvent vides, jamais bloquant).
            for (key in listOf("ril.gsm.imei", "gsm.imei", "persist.radio.imei", "ril.imei1")) {
                val value = systemProperty(key)
                Log.d(TAG, "imei prop=$key -> ${if (value.isNullOrBlank()) "vide" else "présente"}")
                if (!value.isNullOrBlank()) {
                    out.addAll(
                        value.split(",").map { it.trim() }.filter { it.length >= 14 },
                    )
                    break
                }
            }
        }
        return out.distinct()
    }

    private fun systemProperty(key: String): String? = try {
        val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
        get.invoke(null, key) as? String
    } catch (_: Throwable) {
        null
    }

    /**
     * Les codes USSD/MMI partent via sendServiceCode (compte explicite obligatoire,
     * exécution directe par le framework) ; les numéros normaux via placeCall.
     */
    override fun dial(number: String, subscriptionId: Int?): PlaceCallResult =
        if (PhoneNumbers.isMmiCode(number)) {
            when (sendServiceCode(number, subscriptionId)) {
                ServiceCodeResult.Placed -> PlaceCallResult.Placed
                ServiceCodeResult.PermissionRequired -> PlaceCallResult.PermissionRequired
                ServiceCodeResult.Failed -> PlaceCallResult.Failed("MMI_CODE")
            }
        } else placeCall(number, subscriptionId)

    /**
     * API USSD officielle : le code est traité localement par la téléphonie et la
     * réponse revient dans l'app (aucun appel Telecom, aucune sélection de SIM).
     * Tentatives successives : abonnement actif, puis gestionnaire par défaut.
     * Chaque échec (avec son code système) est journalisé pour le diagnostic.
     */
    override suspend fun ussdRequest(code: String, subscriptionId: Int?): String? {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return null
        if (!context.granted(Manifest.permission.CALL_PHONE)) {
            Log.d(TAG, "ussd: CALL_PHONE absent")
            return null
        }
        val attempts = try {
            buildList {
                if (subscriptionId != null && Build.VERSION.SDK_INT >= 24) {
                    add("sub$subscriptionId" to tm.createForSubscriptionId(subscriptionId))
                }
                add("default" to tm)
            }
        } catch (error: Exception) {
            Log.d(TAG, "ussd: createForSubscriptionId refus=${error.javaClass.simpleName}")
            listOf("default" to tm)
        }
        for ((label, scoped) in attempts) {
            val response = try {
                withTimeoutOrNull(9_000L) {
                    suspendCancellableCoroutine<String?> { cont ->
                        fun resumeOnce(value: String?) {
                            if (cont.isActive) cont.resume(value)
                        }
                        try {
                            val callback = object : TelephonyManager.UssdResponseCallback() {
                                override fun onReceiveUssdResponse(tm: TelephonyManager, request: String?, response: CharSequence?) {
                                    resumeOnce(response?.toString())
                                }

                                override fun onReceiveUssdResponseFailed(tm: TelephonyManager, request: String?, failureCode: Int) {
                                    Log.d(TAG, "ussd[$label] code=$code échec système=$failureCode")
                                    resumeOnce(null)
                                }
                            }
                            scoped.sendUssdRequest(code, callback, Handler(Looper.getMainLooper()))
                        } catch (error: SecurityException) {
                            Log.d(TAG, "ussd[$label] refus=SecurityException")
                            resumeOnce(null)
                        } catch (error: Exception) {
                            Log.d(TAG, "ussd[$label] refus=${error.javaClass.simpleName}")
                            resumeOnce(null)
                        }
                    }
                }
            } catch (_: Exception) {
                null
            }
            Log.d(TAG, "ussd[$label] réponse=${if (response.isNullOrBlank()) "vide" else "reçue"}")
            if (!response.isNullOrBlank()) return response
        }
        return null
    }

    override fun voiceMailNumber(subscriptionId: Int?): String? {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return null
        val scoped = if (subscriptionId != null && Build.VERSION.SDK_INT >= 24) {
            tm.createForSubscriptionId(subscriptionId)
        } else tm
        val number = try {
            if (context.granted(Manifest.permission.READ_PHONE_STATE)) scoped.getVoiceMailNumber() else null
        } catch (_: SecurityException) {
            null
        }
        if (!number.isNullOrBlank()) return number
        val telecomNumber = try {
            subscriptionId?.let { handleFor(it) }?.let { telecom?.getVoiceMailNumber(it) }
        } catch (_: SecurityException) {
            null
        }
        return telecomNumber?.takeIf { it.isNotBlank() }
    }

    override fun silenceRinger() {
        try {
            telecom?.silenceRinger()
        } catch (_: SecurityException) {
            // Only the dialer role may silence. The UI reports the restricted state.
        }
    }

    override suspend fun blockNumber(number: String, directory: BlockDirectory): BlockOutcome = withContext(Dispatchers.IO) {
        val key = directory.blockLocal(number)
        val local = key.isNotEmpty()
        var system = false
        if (canUseSystemBlock()) {
            try {
                val values = android.content.ContentValues().apply {
                    put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
                }
                system = resolverInsert(values)
            } catch (_: SecurityException) {
                system = false
            }
        }
        BlockOutcome(local, system)
    }

    override suspend fun unblockNumber(number: String, directory: BlockDirectory) {
        withContext(Dispatchers.IO) {
            directory.unblockLocal(number)
            if (!canUseSystemBlock()) return@withContext
            try {
                val targetKeys = setOf(
                    PhoneNumbers.comparisonKey(number),
                    PhoneNumbers.key(number),
                ).filter(String::isNotEmpty).toSet()
                systemBlockedNumbers()
                    .filter { blocked ->
                        setOf(
                            PhoneNumbers.comparisonKey(blocked),
                            PhoneNumbers.key(blocked),
                        ).any { it.isNotEmpty() && it in targetKeys }
                    }
                    .forEach { blocked ->
                        context.contentResolver.delete(
                            BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                            "${BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER}=?",
                            arrayOf(blocked),
                        )
                    }
            } catch (_: Exception) {
                // System block list is optional.
            }
        }
    }

    override fun systemBlockedNumbers(): List<String> {
        if (!canUseSystemBlock()) return emptyList()
        return try {
            val out = mutableListOf<String>()
            context.contentResolver.query(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                null,
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) c.str(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)?.let(out::add)
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    override fun canUseSystemBlock(): Boolean = try {
        BlockedNumberContract.canCurrentUserBlockNumbers(context)
    } catch (_: Exception) {
        false
    }

    fun handleFor(subscriptionId: Int): PhoneAccountHandle? {
        val tm = telecom ?: return null
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val handles = try {
            tm.callCapablePhoneAccounts
        } catch (_: SecurityException) {
            emptyList()
        }
        if (Build.VERSION.SDK_INT >= 30 && telephony != null) {
            handles.firstOrNull { runCatching { telephony.getSubscriptionId(it) }.getOrNull() == subscriptionId }
                ?.let { return it }
        }
        return handles.firstOrNull { it.id == subscriptionId.toString() || it.id.endsWith(subscriptionId.toString()) }
    }

    private fun readNumber(manager: SubscriptionManager, subId: Int, legacy: String?): String? {
        val modern = if (Build.VERSION.SDK_INT >= 33) {
            try {
                manager.getPhoneNumber(subId)
            } catch (_: SecurityException) {
                null
            }
        } else null
        return modern?.takeIf { it.isNotBlank() } ?: legacy?.takeIf { it.isNotBlank() }
    }

    private fun resolverInsert(values: android.content.ContentValues): Boolean =
        context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values) != null
}

fun audioKindFromRoute(route: Int): AudioRouteKind = when (route) {
    android.telecom.CallAudioState.ROUTE_SPEAKER -> AudioRouteKind.SPEAKER
    android.telecom.CallAudioState.ROUTE_BLUETOOTH -> AudioRouteKind.BLUETOOTH
    android.telecom.CallAudioState.ROUTE_WIRED_HEADSET -> AudioRouteKind.WIRED_HEADSET
    else -> AudioRouteKind.EARPIECE
}

private fun Cursor.str(col: String): String? {
    val i = getColumnIndex(col)
    return if (i < 0 || isNull(i)) null else getString(i)
}

private fun Cursor.lng(col: String): Long {
    val i = getColumnIndex(col)
    return if (i < 0 || isNull(i)) 0L else getLong(i)
}

private fun Cursor.int(col: String): Int {
    val i = getColumnIndex(col)
    return if (i < 0 || isNull(i)) 0 else getInt(i)
}

package app.sable.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import app.sable.SableApp
import app.sable.domain.CallerContextExtractor
import app.sable.telephony.Addresses
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

object CompanionContract {
    const val AUTHORITY = "app.sable.companion"
    const val PATH_APPEARANCE = "appearance"
    const val PATH_CONTACT_SIMS = "contact-sims"
    const val PATH_BLOCKED = "blocked"
    const val PATH_ALLOWED = "allowed"
    const val PATH_POLICY = "block-policy"
    const val PATH_CALLER = "caller"

    const val GET_APPEARANCE = "get_appearance"
    const val SET_APPEARANCE = "set_appearance"
    const val GET_CONTACT_SIM = "get_contact_sim"
    const val SET_CONTACT_SIM = "set_contact_sim"
    const val GET_SHARED_BLOCKS = "get_shared_blocks"
    const val SET_SHARED_BLOCK = "set_shared_block"
    const val SEED_SHARED_BLOCKS = "seed_shared_blocks"
    const val GET_SHARED_ALLOWED = "get_shared_allowed"
    const val SET_SHARED_ALLOWED = "set_shared_allowed"
    const val SEED_SHARED_ALLOWED = "seed_shared_allowed"
    const val GET_BLOCK_POLICY = "get_block_policy"
    const val SET_BLOCK_POLICY = "set_block_policy"
    const val GET_CALLER_INFO = "get_caller_info"
    const val RUN_AGENT_TOOL = "run_agent_tool"

    const val KEY_TOOL = "tool"
    const val KEY_ARGS = "args"
    const val KEY_JSON = "json"
    const val KEY_ERROR = "error"

    const val KEY_THEME = "theme"
    const val KEY_LANGUAGE = "language"
    const val KEY_CONTACT_ID = "contact_id"
    const val KEY_SUBSCRIPTION_ID = "subscription_id"
    const val KEY_FOUND = "found"
    const val KEY_OK = "ok"
    const val KEY_NUMBER = "number"
    const val KEY_NUMBERS = "numbers"
    const val KEY_BLOCKED = "blocked"
    const val KEY_MODE = "mode"
    const val KEY_SILENT_ENABLED = "silent_enabled"
    const val KEY_SILENT_START = "silent_start_min"
    const val KEY_SILENT_END = "silent_end_min"
    const val KEY_NAME = "name"
    const val KEY_CATEGORY = "category"
    const val KEY_IS_SPAM = "is_spam"
    const val KEY_CLUE_SOURCE = "clue_source"

    val APPEARANCE_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_APPEARANCE")
    val CONTACT_SIMS_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_CONTACT_SIMS")
    val BLOCKED_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_BLOCKED")
    val ALLOWED_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_ALLOWED")
    val POLICY_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_POLICY")
    val CALLER_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_CALLER")
}

data class SharedContactSim(
    val providerAvailable: Boolean,
    val found: Boolean,
    val subscriptionId: Int? = null,
)

object CompanionBridge {
    suspend fun readContactSim(context: android.content.Context, contactId: Long): SharedContactSim =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                val result = context.contentResolver.call(
                    CompanionContract.CONTACT_SIMS_URI,
                    CompanionContract.GET_CONTACT_SIM,
                    null,
                    Bundle().apply { putLong(CompanionContract.KEY_CONTACT_ID, contactId) },
                )
                if (result?.getBoolean(CompanionContract.KEY_OK) != true) {
                    SharedContactSim(providerAvailable = false, found = false)
                } else {
                    SharedContactSim(
                        providerAvailable = true,
                        found = result.getBoolean(CompanionContract.KEY_FOUND),
                        subscriptionId = if (result.containsKey(CompanionContract.KEY_SUBSCRIPTION_ID)) {
                            result.getInt(CompanionContract.KEY_SUBSCRIPTION_ID)
                        } else null,
                    )
                }
            }.getOrElse { SharedContactSim(providerAvailable = false, found = false) }
        }

    suspend fun writeContactSim(context: android.content.Context, contactId: Long, subscriptionId: Int): Boolean =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    CompanionContract.CONTACT_SIMS_URI,
                    CompanionContract.SET_CONTACT_SIM,
                    null,
                    Bundle().apply {
                        putLong(CompanionContract.KEY_CONTACT_ID, contactId)
                        putInt(CompanionContract.KEY_SUBSCRIPTION_ID, subscriptionId)
                    },
                )?.getBoolean(CompanionContract.KEY_OK) == true
            }.getOrDefault(false)
        }

    suspend fun writeSharedBlock(context: android.content.Context, number: String, blocked: Boolean): Boolean =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    CompanionContract.BLOCKED_URI,
                    CompanionContract.SET_SHARED_BLOCK,
                    null,
                    Bundle().apply {
                        putString(CompanionContract.KEY_NUMBER, number)
                        putBoolean(CompanionContract.KEY_BLOCKED, blocked)
                    },
                )?.getBoolean(CompanionContract.KEY_OK) == true
            }.getOrDefault(false)
        }
}

data class SharedBlockedSnapshot(
    val ready: Boolean,
    val numbers: Set<String> = emptySet(),
    val allowed: Set<String> = emptySet(),
    val policy: BlockPolicy = BlockPolicy(),
)

/** Valeurs acceptées pour le mode de blocage partagé (aligné sur `BlockMode` DualPhone). */
private val BLOCK_MODES = setOf("BLACKLIST", "WHITELIST", "CONTACTS_ONLY", "BLOCK_UNKNOWN")

object SharedBlockCache {
    private val mutableSnapshot = MutableStateFlow(SharedBlockedSnapshot(ready = false))
    val snapshot: StateFlow<SharedBlockedSnapshot> = mutableSnapshot.asStateFlow()

    fun replace(numbers: Set<String>) {
        mutableSnapshot.value = mutableSnapshot.value.copy(ready = true, numbers = numbers)
    }

    fun replaceAllowed(allowed: Set<String>) {
        mutableSnapshot.value = mutableSnapshot.value.copy(ready = true, allowed = allowed)
    }

    fun replacePolicy(policy: BlockPolicy) {
        mutableSnapshot.value = mutableSnapshot.value.copy(ready = true, policy = policy)
    }

    fun contains(number: String): Boolean =
        Addresses.normalize(number) in mutableSnapshot.value.numbers

    /**
     * Applique la politique de blocage partagée à un SMS entrant.
     * Reproduit l'ordre de décision de `blockDecision` (DualPhone) :
     * plage horaire → liste noire → liste blanche → mode.
     */
    fun blocks(number: String, inContacts: Boolean, nowMin: Int): Boolean {
        val snap = mutableSnapshot.value
        if (!snap.ready) return false
        val key = Addresses.normalize(number)
        val window = snap.policy.windowOrNull
        if (window != null && !withinSilentWindow(nowMin, window.first, window.second)) return false
        if (key.isNotEmpty() && key in snap.numbers) return true
        if (key.isNotEmpty() && key in snap.allowed) return false
        return when (snap.policy.mode) {
            "WHITELIST" -> true
            "CONTACTS_ONLY", "BLOCK_UNKNOWN" -> key.isNotEmpty() && !inContacts
            else -> false
        }
    }

    /** Vrai si [nowMin] tombe dans [startMin, endMin), en gérant le passage de minuit. */
    fun withinSilentWindow(nowMin: Int, startMin: Int, endMin: Int): Boolean {
        if (startMin == endMin) return false
        return if (startMin < endMin) nowMin in startMin until endMin else nowMin >= startMin || nowMin < endMin
    }

    /** Instant présent en minutes depuis minuit (heure locale). */
    fun nowMinuteOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
        return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    }
}

class CompanionProvider : ContentProvider() {
    private val settings by lazy { SettingsStore(requireNotNull(context).applicationContext) }

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        return runBlocking(Dispatchers.IO) {
            when (method) {
                CompanionContract.GET_APPEARANCE -> {
                    val appearance = settings.sharedAppearance(
                        seedTheme = extras?.getString(CompanionContract.KEY_THEME).orEmpty(),
                        seedLanguage = extras?.getString(CompanionContract.KEY_LANGUAGE).orEmpty(),
                    )
                    Bundle().apply {
                        putString(CompanionContract.KEY_THEME, appearance.first)
                        putString(CompanionContract.KEY_LANGUAGE, appearance.second)
                        putBoolean(CompanionContract.KEY_OK, true)
                    }
                }
                CompanionContract.SET_APPEARANCE -> {
                    val theme = extras?.getString(CompanionContract.KEY_THEME)
                    val language = extras?.getString(CompanionContract.KEY_LANGUAGE)
                    if ((theme != null && theme !in setOf("", "light", "dark")) ||
                        (language != null && language !in setOf("", "fr", "en", "ar")) ||
                        (theme == null && language == null)
                    ) {
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, false) }
                    } else {
                        settings.setSharedAppearance(theme, language)
                        requireNotNull(context).contentResolver.notifyChange(CompanionContract.APPEARANCE_URI, null)
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, true) }
                    }
                }
                CompanionContract.GET_CONTACT_SIM -> {
                    val contactId = extras?.getLong(CompanionContract.KEY_CONTACT_ID, -1L) ?: -1L
                    val subscriptionId = settings.sharedContactSim(contactId)
                    Bundle().apply {
                        putBoolean(CompanionContract.KEY_OK, true)
                        putBoolean(CompanionContract.KEY_FOUND, subscriptionId != null)
                        if (subscriptionId != null) putInt(CompanionContract.KEY_SUBSCRIPTION_ID, subscriptionId)
                    }
                }
                CompanionContract.SET_CONTACT_SIM -> {
                    val contactId = extras?.getLong(CompanionContract.KEY_CONTACT_ID, -1L) ?: -1L
                    val subscriptionId = extras?.getInt(CompanionContract.KEY_SUBSCRIPTION_ID, Int.MIN_VALUE)
                        ?: Int.MIN_VALUE
                    if (contactId <= 0L || subscriptionId == Int.MIN_VALUE) {
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, false) }
                    } else {
                        settings.setSharedContactSim(contactId, subscriptionId)
                        requireNotNull(context).contentResolver.notifyChange(CompanionContract.CONTACT_SIMS_URI, null)
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, true) }
                    }
                }
                CompanionContract.GET_SHARED_BLOCKS -> {
                    Bundle().apply {
                        putBoolean(CompanionContract.KEY_OK, true)
                        putStringArrayList(CompanionContract.KEY_NUMBERS, ArrayList(settings.sharedBlockedNumbers()))
                    }
                }
                CompanionContract.SET_SHARED_BLOCK -> {
                    val number = extras?.getString(CompanionContract.KEY_NUMBER).orEmpty()
                    if (number.isBlank() || extras?.containsKey(CompanionContract.KEY_BLOCKED) != true) {
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, false) }
                    } else {
                        settings.setSharedBlockedNumber(
                            number,
                            extras?.getBoolean(CompanionContract.KEY_BLOCKED) == true,
                        )
                        requireNotNull(context).contentResolver.notifyChange(CompanionContract.BLOCKED_URI, null)
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, true) }
                    }
                }
                CompanionContract.SEED_SHARED_BLOCKS -> {
                    val numbers = extras?.getStringArrayList(CompanionContract.KEY_NUMBERS).orEmpty()
                    settings.seedSharedBlockedNumbers("com.dualphone.app", numbers)
                    requireNotNull(context).contentResolver.notifyChange(CompanionContract.BLOCKED_URI, null)
                    Bundle().apply { putBoolean(CompanionContract.KEY_OK, true) }
                }
                CompanionContract.GET_SHARED_ALLOWED -> {
                    Bundle().apply {
                        putBoolean(CompanionContract.KEY_OK, true)
                        putStringArrayList(CompanionContract.KEY_NUMBERS, ArrayList(settings.sharedAllowedNumbers()))
                    }
                }
                CompanionContract.SET_SHARED_ALLOWED -> {
                    val number = extras?.getString(CompanionContract.KEY_NUMBER).orEmpty()
                    if (number.isBlank() || extras?.containsKey(CompanionContract.KEY_BLOCKED) != true) {
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, false) }
                    } else {
                        settings.setSharedAllowedNumber(
                            number,
                            extras?.getBoolean(CompanionContract.KEY_BLOCKED) == true,
                        )
                        requireNotNull(context).contentResolver.notifyChange(CompanionContract.ALLOWED_URI, null)
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, true) }
                    }
                }
                CompanionContract.SEED_SHARED_ALLOWED -> {
                    val numbers = extras?.getStringArrayList(CompanionContract.KEY_NUMBERS).orEmpty()
                    settings.seedSharedAllowedNumbers("com.dualphone.app", numbers)
                    requireNotNull(context).contentResolver.notifyChange(CompanionContract.ALLOWED_URI, null)
                    Bundle().apply { putBoolean(CompanionContract.KEY_OK, true) }
                }
                CompanionContract.GET_BLOCK_POLICY -> {
                    val policy = settings.blockPolicy()
                    Bundle().apply {
                        putBoolean(CompanionContract.KEY_OK, true)
                        putString(CompanionContract.KEY_MODE, policy.mode)
                        putBoolean(CompanionContract.KEY_SILENT_ENABLED, policy.silentEnabled)
                        putInt(CompanionContract.KEY_SILENT_START, policy.silentStartMin)
                        putInt(CompanionContract.KEY_SILENT_END, policy.silentEndMin)
                    }
                }
                CompanionContract.SET_BLOCK_POLICY -> {
                    val current = settings.blockPolicy()
                    val mode = extras?.getString(CompanionContract.KEY_MODE)
                    if (mode != null && mode !in BLOCK_MODES) {
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, false) }
                    } else {
                        settings.setBlockPolicy(
                            BlockPolicy(
                                mode = mode ?: current.mode,
                                silentEnabled = if (extras?.containsKey(CompanionContract.KEY_SILENT_ENABLED) == true) {
                                    extras.getBoolean(CompanionContract.KEY_SILENT_ENABLED)
                                } else current.silentEnabled,
                                silentStartMin = extras?.getInt(CompanionContract.KEY_SILENT_START, current.silentStartMin)
                                    ?: current.silentStartMin,
                                silentEndMin = extras?.getInt(CompanionContract.KEY_SILENT_END, current.silentEndMin)
                                    ?: current.silentEndMin,
                            ),
                        )
                        requireNotNull(context).contentResolver.notifyChange(CompanionContract.POLICY_URI, null)
                        Bundle().apply { putBoolean(CompanionContract.KEY_OK, true) }
                    }
                }
                CompanionContract.GET_CALLER_INFO -> {
                    lookupCaller(extras?.getString(CompanionContract.KEY_NUMBER).orEmpty())
                }
                CompanionContract.RUN_AGENT_TOOL -> {
                    runAgentTool(extras)
                }
                else -> null
            }
        }
    }

    private suspend fun lookupCaller(number: String): Bundle {
        val db = (context?.applicationContext as? SableApp)?.graph?.db
        if (number.isBlank() || db == null) {
            return Bundle().apply {
                putBoolean(CompanionContract.KEY_OK, true)
                putBoolean(CompanionContract.KEY_FOUND, false)
            }
        }
        val conversations = db.conversations().all().filter { !it.privateLocked && !it.isGroup }
        val direct = conversations.firstOrNull { CallerContextExtractor.phoneEquivalent(it.addressKey, number) }
        var resolvedName: String? = null
        var clueSource: String? = null
        var category: String? = null
        var isSpam = false
        if (direct != null) {
            category = direct.categoryOverride ?: direct.category
            isSpam = direct.spam || direct.blocked
            val incoming = db.messages().recent(direct.id)
                .filter { it.direction == "in" && it.body.isNotBlank() }
                .map { it.body }
            resolvedName = CallerContextExtractor.extractFromConversation(direct.title, direct.addressKey, incoming)
            if (resolvedName != null) clueSource = "thread"
        }
        if (resolvedName == null && !isSpam) {
            val digits = CallerContextExtractor.digitsOnly(number)
            if (digits.length >= 7) {
                val tail4 = digits.takeLast(4)
                val mentions = db.messages().recentMentioning(tail4)
                for (msg in mentions) {
                    val found = CallerContextExtractor.extractFromMention(msg.body, number)
                    if (found != null) {
                        resolvedName = found
                        clueSource = "mention"
                        break
                    }
                }
            }
        }
        val hasCategorySignal = category != null && category != "PERSONAL"
        val found = resolvedName != null || isSpam || hasCategorySignal
        return Bundle().apply {
            putBoolean(CompanionContract.KEY_OK, true)
            putBoolean(CompanionContract.KEY_FOUND, found)
            if (resolvedName != null) putString(CompanionContract.KEY_NAME, resolvedName)
            if (category != null) putString(CompanionContract.KEY_CATEGORY, category)
            putBoolean(CompanionContract.KEY_IS_SPAM, isSpam)
            if (clueSource != null) putString(CompanionContract.KEY_CLUE_SOURCE, clueSource)
        }
    }

    /**
     * Exécute un outil de l'assistant Sable pour le compte de DualPhone
     * (envoi/lecture de SMS). Le permission signature protège l'accès ;
     * les outils confirmRequired sont gardés par le consentement côté
     * DualPhone, l'exécution ici suit le chemin réel de l'app (journal,
     * choix de SIM, transport).
     */
    private suspend fun runAgentTool(extras: Bundle?): Bundle {
        val tool = extras?.getString(CompanionContract.KEY_TOOL).orEmpty()
        val args = extras?.getString(CompanionContract.KEY_ARGS).orEmpty()
        if (tool.isBlank()) {
            return Bundle().apply { putBoolean(CompanionContract.KEY_OK, false) }
        }
        return try {
            val app = context?.applicationContext as? SableApp
                ?: return Bundle().apply { putBoolean(CompanionContract.KEY_OK, false) }
            val result = withTimeout(20_000L) { app.graph.agent.tools.execute(tool, args) }
            Bundle().apply {
                putBoolean(CompanionContract.KEY_OK, true)
                putString(CompanionContract.KEY_JSON, result.json)
            }
        } catch (error: Exception) {
            Bundle().apply {
                putBoolean(CompanionContract.KEY_OK, false)
                putString(CompanionContract.KEY_ERROR, error.message)
            }
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

package com.dualphone.app.feature.phone

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import android.content.Context
import com.dualphone.app.core.backup.BackupException
import com.dualphone.app.core.backup.BackupManager
import com.dualphone.app.core.backup.BackupOptions
import com.dualphone.app.core.companion.CompanionBridge
import com.dualphone.app.core.companion.SharedBlockPolicy
import com.dualphone.app.core.common.AccountKind
import com.dualphone.app.core.common.AccountRef
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.AudioRouteKind
import com.dualphone.app.core.common.BlockMode
import com.dualphone.app.core.common.CallFilter
import com.dualphone.app.core.common.CallGroup
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.ContactDetails
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.common.ContactFilter
import com.dualphone.app.core.common.ContactGroup
import com.dualphone.app.core.common.GroupMutationResult
import com.dualphone.app.core.common.ContactSummary
import com.dualphone.app.core.common.DialAction
import com.dualphone.app.core.common.DuplicateHit
import com.dualphone.app.core.common.InCallSnapshot
import com.dualphone.app.core.common.LiveCall
import com.dualphone.app.core.common.NameOrder
import com.dualphone.app.core.common.PhoneField
import com.dualphone.app.core.common.EmailField
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.selectLastUsedContactNumber
import com.dualphone.app.core.common.PhoneIndexEntry
import com.dualphone.app.core.common.PlaceCallResult
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.SaveResult
import com.dualphone.app.core.common.SimChoicePlan
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.common.SpeedSlot
import com.dualphone.app.core.common.SyncStatus
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.common.UserPreferences
import com.dualphone.app.core.common.appendPhoneToDraft
import com.dualphone.app.core.common.applyCallFilter
import com.dualphone.app.core.common.applyContactView
import com.dualphone.app.core.common.callIdsInGroups
import com.dualphone.app.core.common.globalSearch
import com.dualphone.app.core.common.groupCalls
import com.dualphone.app.core.common.moveFavorite
import com.dualphone.app.core.common.orderFavorites
import com.dualphone.app.core.common.planSim
import com.dualphone.app.core.common.reduceDialpad
import com.dualphone.app.core.common.suggestNumbers
import com.dualphone.app.core.common.toggleCallGroupSelection
import com.dualphone.app.core.callerid.CallerIdResolver
import com.dualphone.app.core.callerid.CallerResolution
import com.dualphone.app.core.contacts.ContactDirectory
import com.dualphone.app.core.contacts.PhoneIndexSource
import com.dualphone.app.core.database.BlockDirectory
import com.dualphone.app.core.database.BlockedCallEntity
import com.dualphone.app.core.database.BlockedCallStore
import com.dualphone.app.core.database.BlockedEntity
import com.dualphone.app.core.database.AllowedEntity
import com.dualphone.app.core.database.CallNoteEntity
import com.dualphone.app.core.database.CallNoteStore
import com.dualphone.app.core.database.CallerDirectoryStore
import com.dualphone.app.core.database.CallerEntryEntity
import com.dualphone.app.core.database.ContactSimStore
import com.dualphone.app.core.database.FavoriteOrderStore
import com.dualphone.app.core.database.SpeedDialStore
import com.dualphone.app.core.prefs.BlockPolicyCache
import com.dualphone.app.core.prefs.LocaleApplier
import com.dualphone.app.core.prefs.NightModeApplier
import com.dualphone.app.core.prefs.PreferencesRepository
import com.dualphone.app.core.telecom.CallLogSource
import com.dualphone.app.core.telecom.InCallSession
import com.dualphone.app.core.telecom.TelecomGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONException

enum class UserMessage {
    COPIED, PASTED, CLIPBOARD_EMPTY, CALL_NEEDS_ROLE, CALL_FAILED,
    CALL_PERMISSION, CALL_LOG_WRITE_PERMISSION, SPEED_EMPTY, SAVED, SAVE_EMPTY, SAVE_FAILED, BLOCKED, UNBLOCKED,
    DELETED, IMPORT_OK, IMPORT_EMPTY, IMPORT_PERMISSION, IMPORT_FAILED, EXPORT_EMPTY, RESTORE_DONE, MERGE_DONE, MERGE_FAILED,
    SYNC_ASKED, SYNC_UNAVAILABLE, INVALID_BIRTHDAY,
}

@HiltViewModel
class ShellViewModel @Inject constructor(
    private val prefs: PreferencesRepository,
    private val night: NightModeApplier,
    private val locales: LocaleApplier,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val preferences = prefs.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    /** Flux brut, sans valeur initiale : permet de distinguer « pas encore lu sur disque ». */
    val preferencesFlow: Flow<UserPreferences> = prefs.preferences

    fun setTheme(mode: ThemeMode) = viewModelScope.launch {
        prefs.setTheme(mode)
        night.apply(mode)
        CompanionBridge.writeTheme(context, mode)
    }

    fun setLanguage(language: AppLanguage) = viewModelScope.launch {
        prefs.setLanguage(language)
        locales.apply(language)
        CompanionBridge.writeLanguage(context, language)
    }

    fun setNameOrder(order: NameOrder) = viewModelScope.launch { prefs.setNameOrder(order) }
    fun setSortByFamily(value: Boolean) = viewModelScope.launch { prefs.setSortByFamily(value) }
    fun setHaptics(value: Boolean) = viewModelScope.launch { prefs.setHaptics(value) }
    fun setVibrateOnAnswer(value: Boolean) = viewModelScope.launch { prefs.setVibrateOnAnswer(value) }
    fun setVibrateOnHangup(value: Boolean) = viewModelScope.launch { prefs.setVibrateOnHangup(value) }
    fun setCallerIdEnabled(value: Boolean) = viewModelScope.launch { prefs.setCallerIdEnabled(value) }
    fun setCallerIdOnline(value: Boolean) = viewModelScope.launch { prefs.setCallerIdOnline(value) }

    /** Mode de blocage global : écrit en local puis propage la politique partagée à Sable. */
    fun setBlockMode(mode: BlockMode) = viewModelScope.launch {
        prefs.setBlockMode(mode)
        CompanionBridge.writeBlockPolicy(
            context,
            SharedBlockPolicy(
                providerAvailable = true,
                mode = mode,
                silentEnabled = BlockPolicyCache.silentEnabled,
                silentStartMin = BlockPolicyCache.silentStartMin,
                silentEndMin = BlockPolicyCache.silentEndMin,
            ),
        )
    }

    /** Politique « Bloquer les appels suspects » : score spam fort rejeté au screening. */
    fun setBlockSuspicious(value: Boolean) = viewModelScope.launch { prefs.setBlockSuspicious(value) }

    /** Plage horaire « silencieuse » : la politique ne s'applique qu'à l'intérieur. */
    fun setSilentWindow(enabled: Boolean, startMin: Int, endMin: Int) = viewModelScope.launch {
        prefs.setSilentWindow(enabled, startMin, endMin)
        CompanionBridge.writeBlockPolicy(
            context,
            SharedBlockPolicy(
                providerAvailable = true,
                mode = BlockPolicyCache.mode,
                silentEnabled = enabled,
                silentStartMin = startMin,
                silentEndMin = endMin,
            ),
        )
    }

    fun setPreferredSim(id: Int?) = viewModelScope.launch { prefs.setPreferredSim(id) }
    fun setQuickReplies(replies: List<String>) = viewModelScope.launch { prefs.setQuickReplies(replies) }

    /** Verrouillage du filtrage : état courant (code PIN défini ou non). */
    val screeningLockEnabled = prefs.screeningLockEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Définit ou retire (null) le code PIN à 6 chiffres protégeant la partie filtrage. */
    fun setScreeningPin(pin: String?) = viewModelScope.launch { prefs.setScreeningPin(pin) }

    suspend fun screeningPinMatches(pin: String) = prefs.screeningPinMatches(pin)
    fun finishOnboarding() = viewModelScope.launch { prefs.setOnboardingDone(true) }

    /** Marque le splash de première installation comme déjà vu (il ne réapparaît plus ensuite). */
    fun finishSplash() = viewModelScope.launch { prefs.setSplashSeen(true) }
}

/** Contenu du dialogue IMEI : identifiants trouvés, ou aide quand le système les masque. */
data class ImeiUi(val values: List<String>, val guidance: Boolean)

@HiltViewModel
class DialpadViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val index: PhoneIndexSource,
    private val telecom: TelecomGateway,
    private val prefs: PreferencesRepository,
    private val speed: SpeedDialStore,
    private val simsStore: ContactSimStore,
) : ViewModel() {
    private val savedDigits = saved
    val digits: StateFlow<String> = saved.getStateFlow("digits", "")
    val sims = telecom.observeSims().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val suggestions: StateFlow<List<PhoneIndexEntry>> = combine(digits, index.observe()) { d, entries ->
        suggestNumbers(d, entries)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()
    private val _askSim = MutableSharedFlow<Pair<String, List<SimLine>>>(extraBufferCapacity = 1)
    val askSim = _askSim.asSharedFlow()
    private val _handoff = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val handoff = _handoff.asSharedFlow()

    /** IMEI à afficher pour le code *#06# ; null = aucun dialogue. */
    private val _imei = MutableStateFlow<ImeiUi?>(null)
    val imei: StateFlow<ImeiUi?> = _imei.asStateFlow()
    fun dismissImei() {
        _imei.value = null
    }

    fun onKey(value: String) = update(DialAction.Key(value))
    fun backspace() = update(DialAction.Backspace)
    fun clear() = update(DialAction.Clear)
    fun setDigits(value: String) { savedDigits["digits"] = value }

    fun paste(raw: String?) {
        if (raw.isNullOrBlank()) {
            _messages.tryEmit(UserMessage.CLIPBOARD_EMPTY)
            return
        }
        update(DialAction.Paste(raw))
        _messages.tryEmit(UserMessage.PASTED)
    }

    fun longPress(key: String) {
        viewModelScope.launch {
            when {
                key == "0" -> update(DialAction.LongZero(digits.value))
                key == "1" && digits.value.isEmpty() -> {
                    val vm = telecom.voiceMailNumber(null)
                    if (vm.isNullOrBlank()) _messages.emit(UserMessage.CALL_FAILED) else place(vm, null)
                }
                digits.value.isEmpty() && key.toIntOrNull() in 2..9 -> {
                    val assigned = speed.numberFor(key.toInt())
                    if (assigned == null) _messages.emit(UserMessage.SPEED_EMPTY)
                    else place(assigned.number, assigned.contactId)
                }
                else -> onKey(key)
            }
        }
    }

    fun place(number: String = digits.value, contactId: Long? = null) {
        viewModelScope.launch {
            if (PhoneNumbers.isEmergency(number)) {
                report(telecom.placeCall(number, null))
                return@launch
            }
            if (PhoneNumbers.isImeiCode(number)) {
                // *#06# : code appareil, exécuté localement — aucune SIM à choisir.
                val imeis = telecom.imeiNumbers()
                when {
                    imeis.isNotEmpty() -> _imei.value = ImeiUi(imeis, guidance = false)
                    else -> {
                        // getImei masqué par le système : l'API USSD officielle exécute
                        // le code, mais ColorOS renvoie un accusé sans identifiant.
                        // Seule une vraie suite de chiffres fait foi.
                        val subId = telecom.simLines().firstOrNull { it.active }?.subscriptionId
                        val response = telecom.ussdRequest(number, subId)
                        val found = Regex("\\d{10,}").findAll(response.orEmpty()).map { it.value }.toList()
                        _imei.value = if (found.isNotEmpty()) ImeiUi(found, guidance = false) else ImeiUi(emptyList(), guidance = true)
                    }
                }
                return@launch
            }
            val contactPreferred = contactId?.let { simsStore.get(it) }
            val global = prefs.preferences.first().preferredSubscriptionId
            val active = telecom.simLines().filter { it.active }
            // Numéros ET codes USSD : même plan de SIM. Le code part sur un compte
            // explicite — le sélecteur système n'apparaît jamais.
            when (val plan = planSim(active, global, contactPreferred)) {
                is SimChoicePlan.Use -> report(telecom.dial(number, plan.subscriptionId))
                SimChoicePlan.Ask -> _askSim.emit(number to active)
                SimChoicePlan.DeviceDefault -> report(telecom.dial(number, null))
                SimChoicePlan.PreferredUnavailable -> _askSim.emit(number to active)
            }
        }
    }

    fun placeWithSim(number: String, subscriptionId: Int) {
        viewModelScope.launch { report(telecom.dial(number, subscriptionId)) }
    }

    private suspend fun report(result: PlaceCallResult) {
        when (result) {
            PlaceCallResult.Placed -> Unit
            is PlaceCallResult.NeedsRole -> {
                _messages.emit(UserMessage.CALL_NEEDS_ROLE)
                _handoff.emit(result.number)
            }
            PlaceCallResult.PermissionRequired -> _messages.emit(UserMessage.CALL_PERMISSION)
            PlaceCallResult.EmptyNumber -> _messages.emit(UserMessage.SAVE_EMPTY)
            is PlaceCallResult.Failed -> _messages.emit(UserMessage.CALL_FAILED)
        }
    }

    private fun update(action: DialAction) {
        savedDigits["digits"] = reduceDialpad(digits.value, action)
    }
}

@HiltViewModel
class RecentsViewModel @Inject constructor(
    private val log: CallLogSource,
    private val telecom: TelecomGateway,
    private val blocks: BlockDirectory,
    private val index: PhoneIndexSource,
    private val callerDirectoryStore: CallerDirectoryStore,
    private val callerId: CallerIdResolver,
    private val prefs: PreferencesRepository,
    private val callNotes: CallNoteStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {
    val callerDirectory: StateFlow<Map<String, CallerEntryEntity>> = callerDirectoryStore.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Notes post-appel indexées par clé de numéro (chantier T7). */
    val notesByNumber: StateFlow<Map<String, List<CallNoteEntity>>> = callNotes.observeByNumber()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val contactByNumber: StateFlow<Map<String, PhoneIndexEntry>> = index.observe()
        .map { entries ->
            buildMap<String, PhoneIndexEntry> {
                entries.forEach { entry ->
                    val key = PhoneNumbers.comparisonKey(entry.number).ifBlank { PhoneNumbers.digits(entry.number) }
                    if (key.isEmpty()) return@forEach
                    val prev = get(key)
                    if (prev == null || (prev.photoUri.isNullOrBlank() && !entry.photoUri.isNullOrBlank())) {
                        put(key, entry)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    private val filter = MutableStateFlow(CallFilter.ALL)
    private val query = MutableStateFlow("")
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    val ui = combine(log.observe(), filter, query, selection) { resource, f, q, sel ->
        RecentsUi(resource, f, q, sel, resource is Resource.Ready && sel.isNotEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecentsUi(Resource.Loading, CallFilter.ALL, "", emptySet(), false))

    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    private val _handoff = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val handoff = _handoff.asSharedFlow()
    private val _askSim = MutableSharedFlow<Pair<String, List<SimLine>>>(extraBufferCapacity = 1)
    val askSim = _askSim.asSharedFlow()

    fun setFilter(value: CallFilter) {
        if (filter.value != value) clearSelection()
        filter.value = value
    }
    fun setQuery(value: String) {
        if (query.value != value) clearSelection()
        query.value = value
    }
    fun toggle(group: CallGroup) {
        selection.value = toggleCallGroupSelection(selection.value, group)
    }
    fun clearSelection() { selection.value = emptySet() }
    fun selectAll() {
        selection.value = callIdsInGroups(groups())
    }

    fun groups(): List<CallGroup> {
        val ready = ui.value.resource as? Resource.Ready ?: return emptyList()
        return applyCallFilter(groupCalls(ready.data), ui.value.filter, ui.value.query)
    }

    fun refresh() = log.refresh()

    /** Chantier T7 : enregistre une note post-appel (+ rappel optionnel). */
    fun saveNote(number: String, note: String, reminderDelayMs: Long? = null) = viewModelScope.launch {
        if (note.isNotBlank()) callNotes.save(number, note)
        if (reminderDelayMs != null) {
            CallReminderScheduler.schedule(appContext, number, null, reminderDelayMs)
        }
    }

    /** Chantier T7 : supprime une note post-appel. */
    fun deleteNote(id: Long) = viewModelScope.launch { callNotes.remove(id) }

    suspend fun findContactId(number: String): Long? =
        findContact(number)?.contactId

    suspend fun findContact(number: String): PhoneIndexEntry? =
        index.observe().first().firstOrNull { PhoneNumbers.equivalent(it.number, number) }

    fun markNewMissedRead(group: CallGroup) = viewModelScope.launch {
        val ids = group.entries.filter { it.kind == CallKind.MISSED && it.isNew }.map { it.id }
        if (ids.isEmpty()) return@launch
        val marked = try {
            log.markRead(ids)
        } catch (_: SecurityException) {
            false
        }
        if (!marked) _messages.emit(UserMessage.CALL_LOG_WRITE_PERMISSION)
    }

    fun call(number: String) {
        viewModelScope.launch {
            if (PhoneNumbers.isEmergency(number)) {
                report(telecom.placeCall(number, null))
                return@launch
            }
            val active = telecom.simLines().filter { it.active }
            val global = prefs.preferences.first().preferredSubscriptionId
            when (val plan = planSim(active, global, null)) {
                is SimChoicePlan.Use -> report(telecom.dial(number, plan.subscriptionId))
                SimChoicePlan.DeviceDefault -> report(telecom.dial(number, null))
                else -> _askSim.emit(number to active)
            }
        }
    }

    fun placeWithSim(number: String, subscriptionId: Int) {
        viewModelScope.launch { report(telecom.dial(number, subscriptionId)) }
    }

    private suspend fun report(result: PlaceCallResult) {
        when (result) {
            PlaceCallResult.Placed -> Unit
            is PlaceCallResult.NeedsRole -> {
                _messages.emit(UserMessage.CALL_NEEDS_ROLE)
                _handoff.emit(result.number)
            }
            PlaceCallResult.PermissionRequired -> _messages.emit(UserMessage.CALL_PERMISSION)
            else -> _messages.emit(UserMessage.CALL_FAILED)
        }
    }

    fun deleteSelected() = viewModelScope.launch {
        val ids = selection.value.toList()
        if (ids.isEmpty()) return@launch
        log.delete(ids)
        selection.value = emptySet()
        _messages.emit(UserMessage.DELETED)
    }

    fun deleteAll() = viewModelScope.launch {
        log.deleteAll()
        _messages.emit(UserMessage.DELETED)
    }

    fun block(number: String) = viewModelScope.launch {
        telecom.blockNumber(number, blocks)
        _messages.emit(UserMessage.BLOCKED)
    }

    suspend fun resolveCallerDetail(number: String): CallerResolution? {
        if (number.isBlank()) return null
        val fast = callerId.resolveFast(number, null, null, 0)
        if (fast?.fromContacts == true || !fast?.name.isNullOrBlank()) return fast
        return callerId.resolveOnlineIfUnknown(number) ?: fast
    }

    fun saveCallerLabel(number: String, name: String, isSpam: Boolean) = viewModelScope.launch {
        callerDirectoryStore.saveManual(number, name, isSpam)
    }
}

data class RecentsUi(
    val resource: Resource<List<com.dualphone.app.core.common.CallEntry>>,
    val filter: CallFilter,
    val query: String,
    val selection: Set<Long>,
    val selecting: Boolean,
)

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val directory: ContactDirectory,
    private val order: FavoriteOrderStore,
    private val speed: SpeedDialStore,
    private val telecom: TelecomGateway,
    private val prefs: PreferencesRepository,
) : ViewModel() {
    val contacts = directory.observeSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)
    val favoriteOrder = order.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val slots = speed.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), (2..9).map { SpeedSlot(it, null, null, null) })
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    private val _handoff = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val handoff = _handoff.asSharedFlow()
    private val _askSim = MutableSharedFlow<Pair<String, List<SimLine>>>(extraBufferCapacity = 1)
    val askSim = _askSim.asSharedFlow()

    fun ordered(): List<ContactSummary> {
        val ready = contacts.value as? Resource.Ready ?: return emptyList()
        return orderFavorites(ready.data, favoriteOrder.value)
    }

    fun move(id: Long, up: Boolean) = viewModelScope.launch {
        val visual = ordered().map { it.id }
        order.replace(moveFavorite(favoriteOrder.value, visual, id, up))
    }

    fun assign(slot: Int, contact: ContactSummary) = viewModelScope.launch {
        val number = contact.primaryPhone ?: return@launch
        speed.assign(slot, contact.id, number, contact.displayName)
    }

    fun clear(slot: Int) = viewModelScope.launch { speed.clear(slot) }

    fun call(number: String) = viewModelScope.launch {
        if (PhoneNumbers.isEmergency(number)) {
            report(telecom.placeCall(number, null))
            return@launch
        }
        val active = telecom.simLines().filter { it.active }
        val global = prefs.preferences.first().preferredSubscriptionId
        when (val plan = planSim(active, global, null)) {
            is SimChoicePlan.Use -> report(telecom.dial(number, plan.subscriptionId))
            SimChoicePlan.DeviceDefault -> report(telecom.dial(number, null))
            else -> _askSim.emit(number to active)
        }
    }

    fun placeWithSim(number: String, subscriptionId: Int) {
        viewModelScope.launch { report(telecom.dial(number, subscriptionId)) }
    }

    private suspend fun report(result: PlaceCallResult) {
        when (result) {
            PlaceCallResult.Placed -> Unit
            is PlaceCallResult.NeedsRole -> {
                _messages.emit(UserMessage.CALL_NEEDS_ROLE)
                _handoff.emit(result.number)
            }
            else -> _messages.emit(UserMessage.CALL_FAILED)
        }
    }
}

@HiltViewModel
class ContactListViewModel @Inject constructor(
    private val directory: ContactDirectory,
    private val index: PhoneIndexSource,
    private val log: CallLogSource,
    private val prefs: PreferencesRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(ContactFilter.ALL)
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    val preferences = prefs.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())
    val raw = directory.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)
    val phones = index.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val calls = log.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)
    private val accountFilter = MutableStateFlow<AccountKind?>(null)
    val queryState: StateFlow<String> = query
    val filterState: StateFlow<ContactFilter> = filter
    val accountFilterState: StateFlow<AccountKind?> = accountFilter
    val selectionState: StateFlow<Set<Long>> = selection
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun setQuery(value: String) { query.value = value }
    fun setFilter(value: ContactFilter) { filter.value = value }
    fun setAccountFilter(kind: AccountKind?) { accountFilter.value = kind }
    fun toggle(id: Long) {
        selection.value = selection.value.toMutableSet().apply { if (!add(id)) remove(id) }
    }
    fun clearSelection() { selection.value = emptySet() }

    fun visible(now: Long): List<ContactSummary> {
        val ready = raw.value as? Resource.Ready ?: return emptyList()
        val prefsNow = preferences.value
        val list = applyContactView(
            ready.data, query.value, filter.value, prefsNow.sortByFamily, prefsNow.nameOrder,
            prefsNow.language.name.lowercase(), now, phones.value,
        )
        val acc = accountFilter.value ?: return list
        return list.filter { it.accountKind == acc }
    }

    fun deleteSelected() = viewModelScope.launch {
        directory.delete(selection.value.toList())
        selection.value = emptySet()
        _messages.emit(UserMessage.DELETED)
    }
}

@HiltViewModel
class GroupsViewModel @Inject constructor(
    private val directory: ContactDirectory,
) : ViewModel() {
    val contacts = directory.observeSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)
    private val _groups = MutableStateFlow<List<ContactGroup>>(emptyList())
    val groups: StateFlow<List<ContactGroup>> = _groups
    private val _counts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val counts: StateFlow<Map<Long, Int>> = _counts
    private val _accounts = MutableStateFlow<List<AccountRef>>(emptyList())
    val accounts: StateFlow<List<AccountRef>> = _accounts
    private val _members = MutableStateFlow<List<Long>>(emptyList())
    val members: StateFlow<List<Long>> = _members

    fun canWrite(): Boolean = directory.canWrite()

    init { refresh() }

    fun refresh() = viewModelScope.launch {
        load()
    }

    private suspend fun load() {
        val raw = directory.groups()
        _accounts.value = runCatching { directory.accounts() }.getOrDefault(emptyList())
        val loaded = raw
            .groupBy { it.title.trim().lowercase(Locale.ROOT) }
            .values
            .map { sameName ->
                val ids = sameName.flatMap { it.ids }.distinct()
                val distinctAccounts = sameName
                    .map { it.accountName to it.accountType }
                    .distinct()
                val singleAccount = distinctAccounts.singleOrNull()
                ContactGroup(
                    id = ids.first(),
                    title = sameName.first().title.trim(),
                    count = 0,
                    ids = ids,
                    accountName = singleAccount?.first,
                    accountType = singleAccount?.second,
                    accountCount = distinctAccounts.size,
                )
            }
            .sortedBy { it.title.lowercase(Locale.ROOT) }
        _groups.value = loaded
        val map = mutableMapOf<Long, Int>()
        for (group in loaded) {
            val members = mutableSetOf<Long>()
            group.ids.forEach { members += directory.groupMembers(it) }
            map[group.id] = members.size
        }
        _counts.value = map
    }

    suspend fun createGroup(title: String, account: AccountRef?): GroupMutationResult {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return GroupMutationResult.INVALID
        if (!directory.canWrite()) return GroupMutationResult.PERMISSION_REQUIRED
        val duplicate = directory.groups().any {
            it.title.trim().equals(cleanTitle, ignoreCase = true)
        }
        if (duplicate) return GroupMutationResult.DUPLICATE
        val created = directory.createGroup(cleanTitle, account) ?: return GroupMutationResult.FAILED
        if (created <= 0L) return GroupMutationResult.FAILED
        load()
        return GroupMutationResult.SUCCESS
    }

    suspend fun renameGroup(group: ContactGroup, title: String): GroupMutationResult {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return GroupMutationResult.INVALID
        if (!directory.canWrite()) return GroupMutationResult.PERMISSION_REQUIRED
        val duplicate = directory.groups().any {
            it.id !in group.ids &&
                it.title.trim().equals(cleanTitle, ignoreCase = true)
        }
        if (duplicate) return GroupMutationResult.DUPLICATE
        if (!directory.renameGroups(group.ids, cleanTitle)) return GroupMutationResult.FAILED
        load()
        return GroupMutationResult.SUCCESS
    }

    suspend fun deleteGroup(group: ContactGroup): GroupMutationResult {
        if (!directory.canWrite()) return GroupMutationResult.PERMISSION_REQUIRED
        if (directory.deleteGroups(group.ids) == 0) return GroupMutationResult.FAILED
        load()
        return GroupMutationResult.SUCCESS
    }

    fun loadMembers(groupRowIds: List<Long>) = viewModelScope.launch {
        val members = mutableSetOf<Long>()
        groupRowIds.distinct().filter { it > 0L }.forEach { members += directory.groupMembers(it) }
        _members.value = members.toList()
    }
}

@HiltViewModel
class ContactDetailViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val directory: ContactDirectory,
    private val log: CallLogSource,
    private val telecom: TelecomGateway,
    private val sims: ContactSimStore,
    private val blocks: BlockDirectory,
    private val prefs: PreferencesRepository,
    private val callNotes: CallNoteStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {
    private val contactId: Long = saved.get<String>("id")?.toLongOrNull() ?: -1L
    private val _details = MutableStateFlow<ContactDetails?>(null)
    val details: StateFlow<ContactDetails?> = _details
    val calls = log.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)
    val simLines = telecom.observeSims().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Notes post-appel du contact, toutes lignes confondues (chantier T7). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val notes: StateFlow<List<CallNoteEntity>> = _details
        .flatMapLatest { detail ->
            val keys = detail?.phones
                ?.mapNotNull { phone -> PhoneNumbers.comparisonKey(phone.value).takeIf(String::isNotEmpty) }
                ?.toSet()
                ?: emptySet()
            if (keys.isEmpty()) {
                kotlinx.coroutines.flow.flowOf(emptyList())
            } else {
                callNotes.observe().map { rows -> rows.filter { it.normalized in keys } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _preferred = MutableStateFlow<Int?>(null)
    val preferredSim: StateFlow<Int?> = _preferred
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    private val _handoff = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val handoff = _handoff.asSharedFlow()
    private val _askSim = MutableSharedFlow<Pair<String, List<SimLine>>>(extraBufferCapacity = 1)
    val askSim = _askSim.asSharedFlow()

    init {
        viewModelScope.launch {
            _details.value = directory.details(contactId)
            _preferred.value = sims.get(contactId)
        }
    }

    fun refresh() = viewModelScope.launch { _details.value = directory.details(contactId) }
    fun star(value: Boolean) = viewModelScope.launch {
        directory.setStarred(contactId, value)
        refresh()
    }
    fun setPrimary(number: String) = viewModelScope.launch {
        directory.setPrimary(contactId, number)
        refresh()
    }
    fun setSim(subId: Int?) = viewModelScope.launch {
        sims.set(contactId, subId)
        _preferred.value = subId
    }
    fun remove() = viewModelScope.launch { directory.delete(listOf(contactId)) }

    /** Chantier T7 : enregistre une note post-appel (+ rappel optionnel). */
    fun saveNote(number: String, note: String, reminderDelayMs: Long?) = viewModelScope.launch {
        if (note.isNotBlank()) callNotes.save(number, note)
        if (reminderDelayMs != null) {
            CallReminderScheduler.schedule(appContext, number, null, reminderDelayMs)
        }
    }

    /** Chantier T7 : supprime une note post-appel. */
    fun deleteNote(id: Long) = viewModelScope.launch { callNotes.remove(id) }
    fun block(number: String) = viewModelScope.launch {
        telecom.blockNumber(number, blocks)
        _messages.emit(UserMessage.BLOCKED)
    }
    fun call(number: String) = viewModelScope.launch {
        if (PhoneNumbers.isEmergency(number)) {
            report(telecom.placeCall(number, null))
            return@launch
        }
        val preferred = _preferred.value
        val active = telecom.simLines().filter { it.active }
        val global = prefs.preferences.first().preferredSubscriptionId
        when (val plan = planSim(active, global, preferred)) {
            is SimChoicePlan.Use -> report(telecom.dial(number, plan.subscriptionId))
            SimChoicePlan.DeviceDefault -> report(telecom.dial(number, null))
            else -> _askSim.emit(number to active)
        }
    }

    fun placeWithSim(number: String, subscriptionId: Int) {
        viewModelScope.launch { report(telecom.dial(number, subscriptionId)) }
    }

    private suspend fun report(result: PlaceCallResult) {
        when (result) {
            PlaceCallResult.Placed -> Unit
            is PlaceCallResult.NeedsRole -> {
                _messages.emit(UserMessage.CALL_NEEDS_ROLE)
                _handoff.emit(result.number)
            }
            else -> _messages.emit(UserMessage.CALL_FAILED)
        }
    }
    suspend fun vcard(): String {
        if (!directory.canRead()) throw SecurityException("Contact read permission is missing.")
        return directory.exportVcf(listOf(contactId))
    }
}

@HiltViewModel
class ContactEditViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val directory: ContactDirectory,
) : ViewModel() {
    private val existingId: Long? = saved.get<String>("contactId")?.toLongOrNull()
    private val appendPhone: String? = saved.get<String>("phone")?.trim()?.takeIf { it.isNotEmpty() }
    private val _draft = MutableStateFlow(ContactDraft())
    val draft: StateFlow<ContactDraft> = _draft
    val accounts = MutableStateFlow<List<com.dualphone.app.core.common.AccountRef>>(emptyList())
    val groups = MutableStateFlow<List<com.dualphone.app.core.common.ContactGroup>>(emptyList())
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    private val _saved = MutableSharedFlow<Long?>(extraBufferCapacity = 1)
    val savedEvents = _saved.asSharedFlow()

    init {
        viewModelScope.launch {
            accounts.value = directory.accounts()
            groups.value = directory.groups()
            val id = existingId ?: return@launch
            val details = directory.details(id) ?: return@launch
            val loaded = details.toDraft()
            _draft.value = if (appendPhone != null) appendPhoneToDraft(loaded, appendPhone) else loaded
        }
    }

    fun update(block: (ContactDraft) -> ContactDraft) { _draft.value = block(_draft.value) }
    fun useInitialDraft(draft: ContactDraft) {
        if (existingId == null) _draft.value = draft
    }

    fun save() = viewModelScope.launch {
        when (val result = directory.save(_draft.value)) {
            is SaveResult.Saved -> {
                _messages.emit(UserMessage.SAVED)
                _saved.emit(result.rawContactId)
            }
            SaveResult.Empty -> _messages.emit(UserMessage.SAVE_EMPTY)
            SaveResult.InvalidBirthday -> _messages.emit(UserMessage.INVALID_BIRTHDAY)
            SaveResult.PermissionRequired, is SaveResult.Failed -> _messages.emit(UserMessage.SAVE_FAILED)
        }
    }
}

private fun ContactDetails.toDraft() = ContactDraft(
    contactId = summary.id,
    rawContactId = rawContactId,
    lookupKey = summary.lookupKey,
    givenName = summary.givenName,
    middleName = middleName,
    familyName = summary.familyName,
    prefix = prefix,
    suffix = suffix,
    nickname = nickname,
    company = summary.organization,
    jobTitle = jobTitle,
    phones = phones.map { PhoneField(it.value, it.type, it.customLabel, it.primary) }.ifEmpty { listOf(PhoneField(primary = true)) },
    emails = emails.map { EmailField(it.value, it.type, it.customLabel) },
    addresses = addresses,
    websites = websites,
    notes = notes,
    birthday = birthday,
    relations = relations,
    groupId = groupIds.firstOrNull(),
    photoUri = summary.photoUri,
    starred = summary.starred,
    account = account,
    customRingtone = customRingtone,
)

@HiltViewModel
class InCallViewModel @Inject constructor(
    private val session: InCallSession,
    private val callNotes: CallNoteStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {
    val snapshot = session.snapshot
    val ticker = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    /** Chantier T7 : enregistre une note post-appel et programme le rappel demandé. */
    fun saveCallNote(number: String, note: String, reminderDelayMs: Long?) = viewModelScope.launch {
        if (note.isNotBlank()) callNotes.save(number, note)
        if (reminderDelayMs != null) {
            CallReminderScheduler.schedule(appContext, number, null, reminderDelayMs)
        }
    }

    fun answer() = session.answer()
    fun reject() = session.reject()
    fun answerEndingCurrent() = session.answerEndingCurrent()
    fun disconnect() = session.disconnect()
    fun hold() = session.toggleHold()
    fun mute(value: Boolean) = session.setMuted(value)
    fun route(kind: AudioRouteKind) = session.route(kind)
    fun toggleSpeaker() = session.toggleSpeaker()
    fun dtmf(digit: Char, down: Boolean) = session.dtmf(digit, down)
    fun swap() = session.swap()
    fun merge() = session.merge()
    fun quickReply(text: String) = session.quickReply(text)
    fun selectSim(id: Int) = session.selectSim(id)
    fun silence() = session.silence()
    fun active(): LiveCall? = snapshot.value.calls.firstOrNull { it.state != com.dualphone.app.core.common.LiveCallState.DISCONNECTED }
        ?: snapshot.value.calls.firstOrNull()
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    directory: ContactDirectory,
    log: CallLogSource,
    index: PhoneIndexSource,
) : ViewModel() {
    private val query = MutableStateFlow("")
    val queryState: StateFlow<String> = query
    val contacts = directory.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)
    val calls = log.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource.Loading)
    val phones = index.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun setQuery(value: String) { query.value = value }
    fun results(): Triple<List<ContactSummary>, List<com.dualphone.app.core.common.CallEntry>, List<ContactSummary>> {
        val c = (contacts.value as? Resource.Ready)?.data.orEmpty()
        val callsReady = (calls.value as? Resource.Ready)?.data.orEmpty()
        val fav = c.filter { it.starred }
        return globalSearch(query.value, c, callsReady, fav, phones.value)
    }
}

@HiltViewModel
class BlockListViewModel @Inject constructor(
    private val directory: BlockDirectory,
    private val telecom: TelecomGateway,
    private val blockedCallsStore: BlockedCallStore,
) : ViewModel() {
    val local = directory.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<BlockedEntity>())
    val allowed = directory.observeAllowed().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<AllowedEntity>())
    val blockedCalls = blockedCallsStore.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<BlockedCallEntity>())
    val system = MutableStateFlow<List<String>>(emptyList())
    val canSystem = MutableStateFlow(false)
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            canSystem.value = telecom.canUseSystemBlock()
            system.value = if (directory.sharedBlocksAvailable()) {
                emptyList()
            } else {
                telecom.systemBlockedNumbers()
            }
        }
    }

    fun block(number: String) = viewModelScope.launch {
        telecom.blockNumber(number, directory)
        refresh()
        _messages.emit(UserMessage.BLOCKED)
    }

    fun unblock(number: String) = viewModelScope.launch {
        telecom.unblockNumber(number, directory)
        refresh()
        _messages.emit(UserMessage.UNBLOCKED)
    }

    fun allow(number: String) = viewModelScope.launch {
        if (directory.allowLocal(number).isEmpty()) return@launch
        _messages.emit(UserMessage.BLOCKED)
    }

    fun unallow(number: String) = viewModelScope.launch {
        directory.unallowLocal(number)
        _messages.emit(UserMessage.UNBLOCKED)
    }

    fun callBack(number: String): String? = number.takeIf { PhoneNumbers.digits(it).isNotEmpty() }

    fun removeBlockedCall(id: Long) = viewModelScope.launch { blockedCallsStore.remove(id) }

    fun clearBlockedCalls() = viewModelScope.launch { blockedCallsStore.clear() }
}

@HiltViewModel
class DuplicateViewModel @Inject constructor(
    private val directory: ContactDirectory,
) : ViewModel() {
    val hits = MutableStateFlow<List<DuplicateHit>>(emptyList())
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    init { viewModelScope.launch { hits.value = directory.duplicates() } }
    fun merge(hit: DuplicateHit) = viewModelScope.launch {
        val ok = directory.merge(hit.idA, hit.idB)
        _messages.emit(if (ok) UserMessage.MERGE_DONE else UserMessage.MERGE_FAILED)
        hits.value = directory.duplicates()
    }
}

@HiltViewModel
class TrashViewModel @Inject constructor(
    private val directory: ContactDirectory,
) : ViewModel() {
    val items = MutableStateFlow<List<com.dualphone.app.core.common.DeletedContact>>(emptyList())
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    init { refresh() }
    fun refresh() { viewModelScope.launch { items.value = directory.deleted() } }
    fun restoreAll() = viewModelScope.launch {
        directory.restore(items.value.map { it.rawId })
        _messages.emit(UserMessage.RESTORE_DONE)
        items.value = directory.deleted()
    }
}

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val directory: ContactDirectory,
) : ViewModel() {
    val accounts = MutableStateFlow<List<com.dualphone.app.core.common.AccountRef>>(emptyList())
    val sync = MutableStateFlow<SyncStatus?>(null)
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    init { refresh() }
    fun refresh() = viewModelScope.launch {
        accounts.value = directory.accounts()
        sync.value = directory.syncStatus()
    }
    fun request() = viewModelScope.launch {
        val ok = directory.requestSync()
        _messages.emit(if (ok) UserMessage.SYNC_ASKED else UserMessage.SYNC_UNAVAILABLE)
    }
}

@HiltViewModel
class VoicemailViewModel @Inject constructor(
    private val telecom: TelecomGateway,
) : ViewModel() {
    val lines = MutableStateFlow<List<VoicemailLine>>(emptyList())

    init {
        viewModelScope.launch {
            telecom.observeSims().collect { simLines ->
                lines.value = simLines.filter { it.active }.map { sim ->
                    VoicemailLine(
                        subscriptionId = sim.subscriptionId,
                        slotIndex = sim.slotIndex,
                        carrier = sim.carrier,
                        number = telecom.voiceMailNumber(sim.subscriptionId),
                    )
                }.ifEmpty {
                    listOf(VoicemailLine(null, null, null, telecom.voiceMailNumber(null)))
                }
            }
        }
    }

    fun call(subscriptionId: Int?): PlaceCallResult {
        val line = lines.value.firstOrNull { it.subscriptionId == subscriptionId }
            ?: return PlaceCallResult.EmptyNumber
        val number = line.number ?: return PlaceCallResult.EmptyNumber
        return telecom.placeCall(number, subscriptionId)
    }
}

data class VoicemailLine(
    val subscriptionId: Int?,
    val slotIndex: Int?,
    val carrier: String?,
    val number: String?,
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val telecom: TelecomGateway,
    private val directory: ContactDirectory,
) : ViewModel() {
    val rows = MutableStateFlow<List<Diag>>(emptyList())
    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val sync = directory.syncStatus()
            val sims = telecom.simLines()
            val active = sims.count { it.active }
            rows.value = listOf(
                Diag("dialer", if (telecom.isDefaultDialer()) "available" else "restricted"),
                Diag("screening", if (telecom.isCallScreeningRoleHeld()) "available" else "restricted"),
                Diag("sims", when {
                    active >= 2 -> "dual"
                    active == 1 -> "mono"
                    else -> "none"
                }),
                Diag("contacts", if (directory.canRead()) "available" else "permission"),
                Diag("write", if (directory.canWrite()) "available" else "permission"),
                Diag("google", when (sync.reason) {
                    com.dualphone.app.core.common.SyncReason.OK -> "sync_on"
                    com.dualphone.app.core.common.SyncReason.NO_ACCOUNT -> "no_account"
                    com.dualphone.app.core.common.SyncReason.SYNC_OFF -> "sync_off"
                }),
                Diag("voicemail", if (telecom.voiceMailNumber(null).isNullOrBlank()) "missing" else "available"),
                Diag("visual_vm", "unavailable"),
                Diag("recording", "unavailable"),
                Diag("system_block", if (telecom.canUseSystemBlock()) "available" else "restricted"),
            )
        }
    }
}

data class Diag(val id: String, val code: String)

@HiltViewModel
class ImportViewModel @Inject constructor(
    private val directory: ContactDirectory,
) : ViewModel() {
    private val _messages = MutableSharedFlow<UserMessage>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    private val _importCounts = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val importCounts = _importCounts.asSharedFlow()

    fun import(text: String, account: com.dualphone.app.core.common.AccountRef?) = viewModelScope.launch {
        if (!directory.canWrite()) {
            _messages.emit(UserMessage.IMPORT_PERMISSION)
            return@launch
        }
        if (text.isBlank()) {
            _messages.emit(UserMessage.IMPORT_EMPTY)
            return@launch
        }
        try {
            val count = directory.importVcf(text, account)
            if (count > 0) _importCounts.emit(count) else _messages.emit(UserMessage.IMPORT_EMPTY)
        } catch (error: SecurityException) {
            _messages.emit(UserMessage.IMPORT_PERMISSION)
        } catch (error: IOException) {
            _messages.emit(UserMessage.IMPORT_FAILED)
        } catch (error: IllegalArgumentException) {
            _messages.emit(UserMessage.IMPORT_FAILED)
        }
    }

    fun reportReadFailure(permissionDenied: Boolean) = viewModelScope.launch {
        _messages.emit(if (permissionDenied) UserMessage.IMPORT_PERMISSION else UserMessage.IMPORT_FAILED)
    }

    suspend fun export(ids: List<Long>): String = directory.exportVcf(ids)
}

data class BackupUiState(
    val running: Boolean = false,
    val count: Int? = null,
    val errorCode: String? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backup: BackupManager,
) : ViewModel() {
    val state = MutableStateFlow(BackupUiState())

    fun export(uri: Uri, passphrase: String?, options: BackupOptions) = run {
        backup.exportJson(uri, passphrase, options)
    }

    fun import(uri: Uri, passphrase: String?, includeCallLog: Boolean, includeContacts: Boolean = true) = run {
        backup.import(uri, passphrase, includeCallLog, includeContacts)
    }

    private fun run(operation: suspend () -> Int) = viewModelScope.launch {
        state.value = BackupUiState(running = true)
        try {
            state.value = BackupUiState(count = operation())
        } catch (error: BackupException) {
            state.value = BackupUiState(errorCode = error.code)
        } catch (error: SecurityException) {
            state.value = BackupUiState(errorCode = BackupManager.ERROR_PERMISSION)
        } catch (error: IOException) {
            state.value = BackupUiState(errorCode = BackupManager.ERROR_WRITE)
        } catch (error: GeneralSecurityException) {
            state.value = BackupUiState(errorCode = BackupManager.ERROR_BAD_PASSWORD)
        } catch (error: JSONException) {
            state.value = BackupUiState(errorCode = BackupManager.ERROR_INVALID_FILE)
        } catch (error: IllegalArgumentException) {
            state.value = BackupUiState(errorCode = BackupManager.ERROR_INVALID_FILE)
        }
    }
}

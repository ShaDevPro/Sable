package com.dualphone.app.core.common

enum class ThemeMode { LIGHT, DARK, SYSTEM }

enum class AppLanguage { SYSTEM, FR, EN, AR }

enum class NameOrder { GIVEN_FIRST, FAMILY_FIRST }

enum class CapabilityStatus { AVAILABLE, UNAVAILABLE, PERMISSION_MISSING, SYSTEM_RESTRICTED }

enum class AccountKind { GOOGLE, PHONE, SIM, OTHER }

enum class CallKind {
    INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, VOICEMAIL, ANSWERED_EXTERNALLY, UNKNOWN,
}

enum class CallFilter { ALL, INCOMING, OUTGOING, MISSED, REJECTED }

enum class ContactFilter { ALL, FAVORITES, NO_PHONE, NO_NAME, RECENT }

enum class LiveCallState {
    RINGING, DIALING, CONNECTING, ACTIVE, HOLDING, DISCONNECTING, DISCONNECTED, SELECT_ACCOUNT, OTHER,
}

enum class AudioRouteKind { EARPIECE, SPEAKER, BLUETOOTH, WIRED_HEADSET }

fun isProximityEligibleCall(state: LiveCallState, isVideo: Boolean): Boolean =
    !isVideo &&
        (state == LiveCallState.DIALING ||
            state == LiveCallState.CONNECTING ||
            state == LiveCallState.ACTIVE)

fun shouldUseProximityScreenOff(hasActiveAudioCall: Boolean, route: AudioRouteKind): Boolean =
    hasActiveAudioCall && route == AudioRouteKind.EARPIECE

fun resolveNormalAudioRoute(
    previous: AudioRouteKind,
    available: Set<AudioRouteKind>,
): AudioRouteKind = when {
    previous != AudioRouteKind.SPEAKER && previous in available -> previous
    AudioRouteKind.EARPIECE in available -> AudioRouteKind.EARPIECE
    AudioRouteKind.WIRED_HEADSET in available -> AudioRouteKind.WIRED_HEADSET
    AudioRouteKind.BLUETOOTH in available -> AudioRouteKind.BLUETOOTH
    else -> AudioRouteKind.EARPIECE
}

enum class SyncReason { OK, NO_ACCOUNT, SYNC_OFF }

enum class NightPolicy { LIGHT, DARK, FOLLOW_SYSTEM }

data class AccountRef(
    val name: String?,
    val type: String?,
    val kind: AccountKind,
    val syncEnabled: Boolean = false,
)

data class LabeledValue(
    val value: String,
    val type: Int,
    val customLabel: String = "",
    val primary: Boolean = false,
)

data class PostalValue(
    val formatted: String,
    val street: String = "",
    val city: String = "",
    val postcode: String = "",
    val region: String = "",
    val country: String = "",
    val type: Int = 1,
)

data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val givenName: String,
    val familyName: String,
    val organization: String,
    val photoUri: String?,
    val starred: Boolean,
    val primaryPhone: String?,
    val hasPhone: Boolean,
    val accountKind: AccountKind,
    val accountName: String?,
    val linked: Boolean,
    val updatedAt: Long,
)

enum class LinkedAppKind(val displayName: String, val packageNames: List<String>) {
    WHATSAPP("WhatsApp", listOf("com.whatsapp")),
    WHATSAPP_BUSINESS("WhatsApp Business", listOf("com.whatsapp.w4b")),
    VIBER("Viber", listOf("com.viber.voip")),
    TELEGRAM("Telegram", listOf("org.telegram.messenger", "org.telegram.messenger.web")),
    SIGNAL("Signal", listOf("org.thoughtcrime.securesms")),
}

enum class LinkedActionKind { MESSAGE, VOICE_CALL, VIDEO_CALL }

data class LinkedAppAction(
    val app: LinkedAppKind,
    val action: LinkedActionKind,
    val dataId: Long,
    val mimeType: String,
    val targetPackage: String,
    val phoneNumber: String = "",
)

data class ContactDetails(
    val summary: ContactSummary,
    val rawContactId: Long?,
    val middleName: String,
    val prefix: String,
    val suffix: String,
    val nickname: String,
    val jobTitle: String,
    val phones: List<LabeledValue>,
    val emails: List<LabeledValue>,
    val addresses: List<PostalValue>,
    val websites: List<String>,
    val notes: String,
    val birthday: String,
    val relations: List<LabeledValue>,
    val groupIds: List<Long>,
    val account: AccountRef?,
    val customRingtone: String? = null,
    val linkedApps: List<LinkedAppAction> = emptyList(),
)

data class PhoneField(
    val number: String = "",
    val type: Int = 2,
    val customLabel: String = "",
    val primary: Boolean = false,
)

data class EmailField(
    val value: String = "",
    val type: Int = 1,
    val customLabel: String = "",
)

data class ContactDraft(
    val contactId: Long? = null,
    val rawContactId: Long? = null,
    val lookupKey: String? = null,
    val givenName: String = "",
    val middleName: String = "",
    val familyName: String = "",
    val prefix: String = "",
    val suffix: String = "",
    val nickname: String = "",
    val company: String = "",
    val jobTitle: String = "",
    val phones: List<PhoneField> = listOf(PhoneField(primary = true)),
    val emails: List<EmailField> = emptyList(),
    val addresses: List<PostalValue> = emptyList(),
    val websites: List<String> = emptyList(),
    val notes: String = "",
    val birthday: String = "",
    val relations: List<LabeledValue> = emptyList(),
    val groupId: Long? = null,
    val photoUri: String? = null,
    val photoBytes: ByteArray? = null,
    val photoChanged: Boolean = false,
    val starred: Boolean = false,
    val account: AccountRef? = null,
    val customRingtone: String? = null,
)

data class PhoneIndexEntry(
    val contactId: Long,
    val name: String,
    val number: String,
    val normalized: String,
    val photoUri: String?,
    val typeLabel: String,
)

data class CallEntry(
    val id: Long,
    val number: String,
    val normalized: String,
    val presentationRestricted: Boolean,
    val name: String?,
    val photoUri: String?,
    val kind: CallKind,
    val dateMillis: Long,
    val durationSec: Long,
    val phoneAccountId: String?,
    val simLabel: String?,
    val isNew: Boolean = false,
)

data class CallGroup(
    val key: String,
    val displayNumber: String,
    val name: String?,
    val photoUri: String?,
    val restricted: Boolean,
    val entries: List<CallEntry>,
) {
    val latest: CallEntry get() = entries.maxWith(compareBy<CallEntry> { it.dateMillis }.thenBy { it.id })
    val count: Int get() = entries.size
    val newMissedCount: Int get() = entries.count { it.kind == CallKind.MISSED && it.isNew }
}

data class SimLine(
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrier: String,
    val number: String?,
    val displayName: String,
    val active: Boolean,
)

data class DuplicateGroup(
    val key: String,
    val reason: String,
    val contactIds: List<Long>,
    val title: String,
)

data class ContactGroup(
    val id: Long,
    val title: String,
    val count: Int,
    val ids: List<Long> = listOf(id),
    val accountName: String? = null,
    val accountType: String? = null,
    val accountCount: Int = 1,
)

enum class GroupMutationResult { SUCCESS, PERMISSION_REQUIRED, INVALID, DUPLICATE, FAILED }

data class DeletedContact(val rawId: Long, val name: String, val accountLabel: String)

sealed interface Resource<out T> {
    data object Loading : Resource<Nothing>
    data object PermissionRequired : Resource<Nothing>
    data class Ready<T>(val data: T) : Resource<T>
    data class Error(val code: String) : Resource<Nothing>
}

sealed interface SaveResult {
    data class Saved(val rawContactId: Long?) : SaveResult
    data object PermissionRequired : SaveResult
    data object Empty : SaveResult
    data object InvalidBirthday : SaveResult
    data class Failed(val code: String) : SaveResult
}

sealed interface PlaceCallResult {
    data object Placed : PlaceCallResult
    data object EmptyNumber : PlaceCallResult
    data object PermissionRequired : PlaceCallResult
    data class NeedsRole(val number: String) : PlaceCallResult
    data class Failed(val code: String) : PlaceCallResult
}

data class BlockOutcome(val local: Boolean, val system: Boolean)

data class SpeedSlot(
    val slot: Int,
    val contactId: Long?,
    val number: String?,
    val name: String?,
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val nameOrder: NameOrder = NameOrder.GIVEN_FIRST,
    val sortByFamily: Boolean = false,
    val preferredSubscriptionId: Int? = null,
    val blockMode: BlockMode = BlockMode.BLACKLIST,
    /** Politique « Bloquer les appels suspects » : un score spam fort rejette l'appel au screening. */
    val blockSuspicious: Boolean = false,
    val silentEnabled: Boolean = false,
    val silentStartMin: Int = 22 * 60,
    val silentEndMin: Int = 7 * 60,
    val onboardingDone: Boolean = false,
    val splashSeen: Boolean = false,
    val haptics: Boolean = true,
    val vibrateOnAnswer: Boolean = true,
    val vibrateOnHangup: Boolean = true,
    val quickReplies: List<String> = emptyList(),
    val callerIdEnabled: Boolean = true,
    val callerIdOnline: Boolean = true,
) {
    /** Miroir dérivé du mode : vrai lorsque les numéros hors répertoire sont bloqués. */
    val blockUnknown: Boolean
        get() = blockMode == BlockMode.BLOCK_UNKNOWN || blockMode == BlockMode.CONTACTS_ONLY
}

data class CallCapabilities(
    val hold: Boolean = false,
    val mute: Boolean = false,
    val swap: Boolean = false,
    val merge: Boolean = false,
)

enum class CallerBadgeKind { VERIFIED, SABLE, BUSINESS, LABEL, SPAM, SPECIAL }

data class CallerBadge(
    val kind: CallerBadgeKind,
    val detail: String? = null,
)

data class LiveCall(
    val id: String,
    val number: String,
    val restricted: Boolean,
    val displayName: String?,
    val photoUri: String?,
    val state: LiveCallState,
    val connectTimeMillis: Long?,
    val simLabel: String?,
    val capabilities: CallCapabilities,
    val disconnectLabel: String?,
    val video: Boolean,
    val isWaiting: Boolean = false,
    val isRemoteWaiting: Boolean = false,
    val isForwarded: Boolean = false,
    val callerBadge: CallerBadge? = null,
    /** Ligne SIM sollicitée : index lisible (1, 2…), nom opérateur et numéro de la ligne. */
    val simIndex: Int? = null,
    val simNumber: String? = null,
)

data class InCallSnapshot(
    val calls: List<LiveCall> = emptyList(),
    val isMuted: Boolean = false,
    val route: AudioRouteKind = AudioRouteKind.EARPIECE,
    val availableRoutes: Set<AudioRouteKind> = setOf(AudioRouteKind.EARPIECE, AudioRouteKind.SPEAKER),
    val selectAccount: Boolean = false,
)

data class SyncStatus(
    val hasGoogleAccount: Boolean,
    val masterSync: Boolean,
    val contactsSync: Boolean,
    val reason: SyncReason,
)

enum class BlockAction { ALLOW, BLOCK, SKIP_EMERGENCY, NOT_ENFORCED }

/** Politique de filtrage globale appliquée aux appels entrants. */
enum class BlockMode { BLACKLIST, WHITELIST, CONTACTS_ONLY, BLOCK_UNKNOWN }

data class InternationalNumber(
    val callingCode: String,
    val regionIso: String,
    val national: String,
)

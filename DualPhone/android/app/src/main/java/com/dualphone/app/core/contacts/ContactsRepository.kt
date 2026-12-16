package com.dualphone.app.core.contacts

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.RawContacts
import android.util.Log
import com.dualphone.app.core.common.AccountKind
import com.dualphone.app.core.common.AccountRef
import com.dualphone.app.core.common.ContactDetails
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.common.ContactGroup
import com.dualphone.app.core.common.ContactSummary
import com.dualphone.app.core.common.DeletedContact
import com.dualphone.app.core.common.DuplicateHit
import com.dualphone.app.core.common.EmailField
import com.dualphone.app.core.common.LabeledValue
import com.dualphone.app.core.common.LinkedAppAction
import com.dualphone.app.core.common.PhoneField
import com.dualphone.app.core.common.PhoneIndexEntry
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.PostalValue
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.SaveResult
import com.dualphone.app.core.common.SyncStatus
import com.dualphone.app.core.common.VCard
import com.dualphone.app.core.common.accountKindOf
import com.dualphone.app.core.common.accountPriority
import com.dualphone.app.core.common.classifyLinkedMimeType
import com.dualphone.app.core.common.deduplicateAddresses
import com.dualphone.app.core.common.deduplicateEmails
import com.dualphone.app.core.common.deduplicateLinkedActions
import com.dualphone.app.core.common.deduplicatePhones
import com.dualphone.app.core.common.deduplicateRelations
import com.dualphone.app.core.common.deduplicateWebsites
import com.dualphone.app.core.common.draftIsSavable
import com.dualphone.app.core.common.findDuplicatePairs
import com.dualphone.app.core.common.formatDisplayName
import com.dualphone.app.core.common.isBirthdayValid
import com.dualphone.app.core.common.syncReason
import com.dualphone.app.core.permissions.granted
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

interface PhoneIndexSource {
    fun observe(): Flow<List<PhoneIndexEntry>>
    suspend fun lookup(number: String): Pair<String?, String?>
}

interface ContactDirectory {
    fun observeSummaries(): Flow<Resource<List<ContactSummary>>>
    suspend fun details(id: Long): ContactDetails?
    suspend fun save(draft: ContactDraft): SaveResult
    suspend fun delete(ids: List<Long>): Int
    suspend fun setStarred(id: Long, starred: Boolean)
    suspend fun setPrimary(contactId: Long, number: String)
    suspend fun duplicates(): List<DuplicateHit>
    suspend fun merge(a: Long, b: Long): Boolean
    suspend fun exportVcf(ids: List<Long>): String
    suspend fun importVcf(text: String, account: AccountRef?): Int
    suspend fun accounts(): List<AccountRef>
    suspend fun groups(): List<ContactGroup>
    suspend fun groupMembers(groupRowId: Long): List<Long>
    suspend fun createGroup(title: String, account: AccountRef?): Long?
    suspend fun renameGroups(ids: List<Long>, title: String): Boolean
    suspend fun deleteGroups(ids: List<Long>): Int
    suspend fun deleted(): List<DeletedContact>
    suspend fun restore(rawIds: List<Long>): Int
    fun canRead(): Boolean
    fun canWrite(): Boolean
    suspend fun syncStatus(): SyncStatus
    suspend fun requestSync(): Boolean
}

@Singleton
class AndroidContactsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : PhoneIndexSource, ContactDirectory {

    private val resolver get() = context.contentResolver

    override fun canRead() = context.granted(android.Manifest.permission.READ_CONTACTS)
    override fun canWrite() = context.granted(android.Manifest.permission.WRITE_CONTACTS)

    override fun observe(): Flow<List<PhoneIndexEntry>> = observeSignal(Phone.CONTENT_URI).map {
        if (!canRead()) emptyList() else loadIndex()
    }.flowOn(Dispatchers.IO)

    override fun observeSummaries(): Flow<Resource<List<ContactSummary>>> = observeSignal(Contacts.CONTENT_URI).map {
        when {
            !canRead() -> Resource.PermissionRequired
            else -> try {
                Resource.Ready(loadSummaries())
            } catch (e: SecurityException) {
                Resource.PermissionRequired
            } catch (e: Exception) {
                Resource.Error(e.javaClass.simpleName)
            }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun lookup(number: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        if (!canRead() || number.isBlank()) return@withContext null to null
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        resolver.query(
            uri,
            arrayOf(
                PhoneLookup.DISPLAY_NAME,
                PhoneLookup.PHOTO_FILE_ID,
                PhoneLookup.PHOTO_URI,
                PhoneLookup.PHOTO_THUMBNAIL_URI,
            ),
            null,
            null,
            null,
        )?.use { c ->
            if (!c.moveToFirst()) return@withContext null to null
            val fileId = c.lng(PhoneLookup.PHOTO_FILE_ID)
            val displayPhoto = if (fileId > 0L) {
                ContentUris.withAppendedId(ContactsContract.DisplayPhoto.CONTENT_URI, fileId).toString()
            } else {
                null
            }
            val photo = displayPhoto ?: c.str(PhoneLookup.PHOTO_URI) ?: c.str(PhoneLookup.PHOTO_THUMBNAIL_URI)
            c.str(PhoneLookup.DISPLAY_NAME) to photo
        } ?: (null to null)
    }

    override suspend fun details(id: Long): ContactDetails? = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext null
        val summary = loadSummaries().firstOrNull { it.id == id } ?: return@withContext null
        val raw = rawContacts(id).minByOrNull { accountPriority(it.third) }
        val phones = mutableListOf<LabeledValue>()
        val emails = mutableListOf<LabeledValue>()
        val addresses = mutableListOf<PostalValue>()
        val websites = mutableListOf<String>()
        val relations = mutableListOf<LabeledValue>()
        val groups = mutableListOf<Long>()
        val linked = mutableListOf<LinkedAppAction>()
        var middle = ""
        var prefix = ""
        var suffix = ""
        var nickname = ""
        var job = ""
        var company = ""
        var notes = ""
        var birthday = ""
        var given = summary.givenName
        var family = summary.familyName
        var customRingtone: String? = null
        try {
            resolver.query(
                ContentUris.withAppendedId(Contacts.CONTENT_URI, id),
                arrayOf(Contacts.CUSTOM_RINGTONE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    customRingtone = c.str(Contacts.CUSTOM_RINGTONE)
                }
            }
        } catch (_: Exception) {}
        resolver.query(
            Data.CONTENT_URI,
            null,
            "${Data.CONTACT_ID}=?",
            arrayOf(id.toString()),
            "${Data._ID} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                when (c.str(Data.MIMETYPE)) {
                    StructuredName.CONTENT_ITEM_TYPE -> {
                        given = c.str(StructuredName.GIVEN_NAME).orEmpty().ifBlank { given }
                        family = c.str(StructuredName.FAMILY_NAME).orEmpty().ifBlank { family }
                        middle = c.str(StructuredName.MIDDLE_NAME).orEmpty()
                        prefix = c.str(StructuredName.PREFIX).orEmpty()
                        suffix = c.str(StructuredName.SUFFIX).orEmpty()
                    }
                    Nickname.CONTENT_ITEM_TYPE -> nickname = c.str(Nickname.NAME).orEmpty()
                    Organization.CONTENT_ITEM_TYPE -> {
                        job = c.str(Organization.TITLE).orEmpty()
                        company = c.str(Organization.COMPANY).orEmpty()
                    }
                    Note.CONTENT_ITEM_TYPE -> notes = c.str(Note.NOTE).orEmpty()
                    Phone.CONTENT_ITEM_TYPE -> phones += LabeledValue(
                        value = c.str(Phone.NUMBER).orEmpty(),
                        type = c.int(Phone.TYPE),
                        customLabel = c.str(Phone.LABEL).orEmpty(),
                        primary = c.int(Data.IS_SUPER_PRIMARY) == 1 || c.int(Data.IS_PRIMARY) == 1,
                    )
                    Email.CONTENT_ITEM_TYPE -> emails += LabeledValue(
                        value = c.str(Email.ADDRESS).orEmpty(),
                        type = c.int(Email.TYPE),
                        customLabel = c.str(Email.LABEL).orEmpty(),
                        primary = c.int(Data.IS_PRIMARY) == 1,
                    )
                    StructuredPostal.CONTENT_ITEM_TYPE -> addresses += PostalValue(
                        formatted = c.str(StructuredPostal.FORMATTED_ADDRESS).orEmpty(),
                        street = c.str(StructuredPostal.STREET).orEmpty(),
                        city = c.str(StructuredPostal.CITY).orEmpty(),
                        postcode = c.str(StructuredPostal.POSTCODE).orEmpty(),
                        region = c.str(StructuredPostal.REGION).orEmpty(),
                        country = c.str(StructuredPostal.COUNTRY).orEmpty(),
                        type = c.int(StructuredPostal.TYPE),
                    )
                    Website.CONTENT_ITEM_TYPE -> c.str(Website.URL)?.let { websites += it }
                    Event.CONTENT_ITEM_TYPE -> if (c.int(Event.TYPE) == Event.TYPE_BIRTHDAY) {
                        birthday = c.str(Event.START_DATE).orEmpty()
                    }
                    Relation.CONTENT_ITEM_TYPE -> relations += LabeledValue(
                        value = c.str(Relation.NAME).orEmpty(),
                        type = c.int(Relation.TYPE),
                        customLabel = c.str(Relation.LABEL).orEmpty(),
                    )
                    GroupMembership.CONTENT_ITEM_TYPE -> groups += c.lng(GroupMembership.GROUP_ROW_ID)
                    else -> {
                        val mime = c.str(Data.MIMETYPE)
                        val dataId = c.lng(Data._ID)
                        classifyLinkedMimeType(mime)?.let { (app, action) ->
                            if (dataId > 0L && mime != null) {
                                linked += LinkedAppAction(
                                    app = app,
                                    action = action,
                                    dataId = dataId,
                                    mimeType = mime,
                                    targetPackage = app.packageNames.first(),
                                    phoneNumber = c.str(Data.DATA1).orEmpty(),
                                )
                            }
                        }
                    }
                }
            }
        }
        ContactDetails(
            summary = summary.copy(givenName = given, familyName = family, organization = company),
            rawContactId = raw?.first,
            middleName = middle,
            prefix = prefix,
            suffix = suffix,
            nickname = nickname,
            jobTitle = job,
            phones = deduplicatePhones(phones),
            emails = deduplicateEmails(emails),
            addresses = deduplicateAddresses(addresses),
            websites = deduplicateWebsites(websites),
            notes = notes,
            birthday = birthday,
            relations = deduplicateRelations(relations),
            groupIds = groups.distinct(),
            account = raw?.let { AccountRef(it.second, it.third, accountKindOf(it.third)) },
            customRingtone = customRingtone,
            linkedApps = deduplicateLinkedActions(linked),
        )
    }

    override suspend fun save(draft: ContactDraft): SaveResult = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext SaveResult.PermissionRequired
        if (!draftIsSavable(draft)) return@withContext SaveResult.Empty
        if (!isBirthdayValid(draft.birthday)) return@withContext SaveResult.InvalidBirthday
        try {
            if (draft.rawContactId == null) insert(draft) else update(draft)
        } catch (e: SecurityException) {
            SaveResult.PermissionRequired
        } catch (e: Exception) {
            SaveResult.Failed(e.javaClass.simpleName)
        }
    }

    override suspend fun delete(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext 0
        var count = 0
        ids.distinct().forEach { id ->
            count += resolver.delete(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), null, null)
        }
        count
    }

    override suspend fun setStarred(id: Long, starred: Boolean) = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext
        val values = ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }
        resolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), values, null, null)
    }

    override suspend fun setPrimary(contactId: Long, number: String) = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext
        val key = PhoneNumbers.comparisonKey(number)
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data._ID, Phone.NUMBER),
            "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
            arrayOf(contactId.toString(), Phone.CONTENT_ITEM_TYPE),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.lng(Data._ID)
                val match = PhoneNumbers.comparisonKey(c.str(Phone.NUMBER)) == key && key.isNotEmpty()
                val values = ContentValues().apply {
                    put(Data.IS_SUPER_PRIMARY, if (match) 1 else 0)
                    put(Data.IS_PRIMARY, if (match) 1 else 0)
                }
                resolver.update(ContentUris.withAppendedId(Data.CONTENT_URI, id), values, null, null)
            }
        }
        Unit
    }

    override suspend fun duplicates(): List<DuplicateHit> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        val contacts = loadSummaries()
        val phones = loadIndex().groupBy({ it.contactId }, { it.number })
        findDuplicatePairs(contacts, phones)
    }

    override suspend fun merge(a: Long, b: Long): Boolean = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext false
        val rawA = rawContacts(a).firstOrNull()?.first ?: return@withContext false
        val rawB = rawContacts(b).firstOrNull()?.first ?: return@withContext false
        val values = ContentValues().apply {
            put(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
            put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, rawA)
            put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, rawB)
        }
        resolver.update(ContactsContract.AggregationExceptions.CONTENT_URI, values, null, null) > 0
    }

    override suspend fun exportVcf(ids: List<Long>): String = withContext(Dispatchers.IO) {
        if (ids.isEmpty() || !canRead()) return@withContext ""
        val summaries = loadSummaries().associateBy { it.id }
        buildString {
            ids.distinct().forEach { id ->
                val lookup = summaries[id]?.lookupKey
                val system = lookup?.let { systemVCard(it) }
                if (!system.isNullOrBlank()) {
                    append(system.trim()).append("\r\n")
                } else {
                    details(id)?.let { append(VCard.write(it)) }
                }
            }
        }
    }

    override suspend fun importVcf(text: String, account: AccountRef?): Int = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext 0
        val drafts = VCard.parse(text)
        val seen = mutableSetOf<String>()
        if (canRead()) {
            loadSummaries().forEach { summary ->
                details(summary.id)?.let { seen += vcardFingerprint(it) }
            }
        }
        var count = 0
        drafts.forEach { draft ->
            val fingerprint = vcardFingerprint(draft)
            if (fingerprint.isNotEmpty() && !seen.add(fingerprint)) return@forEach
            val withAccount = draft.copy(account = account ?: draft.account)
            if (save(withAccount) is SaveResult.Saved) count++
        }
        count
    }

    private fun vcardFingerprint(draft: ContactDraft): String {
        val name = listOf(draft.prefix, draft.givenName, draft.middleName, draft.familyName, draft.suffix, draft.company)
            .joinToString(" ") { it.trim().lowercase() }
            .trim()
        val phones = draft.phones.map { PhoneNumbers.comparisonKey(it.number) }
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
        val emails = draft.emails.map { it.value.trim().lowercase() }
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
        if (name.isBlank() && phones.isEmpty() && emails.isEmpty()) return ""
        return listOf(name, phones.joinToString(","), emails.joinToString(",")).joinToString("|")
    }

    private fun vcardFingerprint(contact: ContactDetails): String {
        val name = listOf(
            contact.prefix,
            contact.summary.givenName,
            contact.middleName,
            contact.summary.familyName,
            contact.suffix,
            contact.summary.organization,
        ).joinToString(" ") { it.trim().lowercase() }.trim()
        val phones = contact.phones.map { PhoneNumbers.comparisonKey(it.value) }
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
        val emails = contact.emails.map { it.value.trim().lowercase() }
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
        if (name.isBlank() && phones.isEmpty() && emails.isEmpty()) return ""
        return listOf(name, phones.joinToString(","), emails.joinToString(",")).joinToString("|")
    }

    override suspend fun accounts(): List<AccountRef> = withContext(Dispatchers.IO) {
        val found = linkedSetOf<AccountRef>()
        found += AccountRef(null, null, AccountKind.PHONE, syncEnabled = false)
        if (context.granted(android.Manifest.permission.GET_ACCOUNTS)) {
            val manager = AccountManager.get(context)
            manager.accounts.forEach { account ->
                val kind = accountKindOf(account.type)
                val sync = try {
                    android.content.ContentResolver.getSyncAutomatically(account, ContactsContract.AUTHORITY)
                } catch (_: Exception) {
                    false
                }
                found += AccountRef(account.name, account.type, kind, sync)
            }
        }
        rawAccountRows().forEach { (_, name, type) ->
            if (found.none { it.type == type && it.name == name }) {
                found += AccountRef(name, type, accountKindOf(type))
            }
        }
        found.toList()
    }

    override suspend fun groups(): List<ContactGroup> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        val out = mutableListOf<ContactGroup>()
        val cursor = try {
            resolver.query(
                Groups.CONTENT_URI,
                arrayOf(Groups._ID, Groups.TITLE, Groups.ACCOUNT_NAME, Groups.ACCOUNT_TYPE),
                "${Groups.GROUP_VISIBLE}=1 AND ${Groups.DELETED}=0",
                null,
                Groups.TITLE,
            )
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The contacts provider rejected the groups query.", error)
            return@withContext emptyList()
        } catch (error: SecurityException) {
            Log.w(TAG, "The contacts provider denied the groups query.", error)
            return@withContext emptyList()
        }
        cursor?.use { c ->
            while (c.moveToNext()) {
                val title = c.str(Groups.TITLE).orEmpty()
                if (title.isBlank()) continue
                out += ContactGroup(
                    id = c.lng(Groups._ID),
                    title = title,
                    count = 0,
                    accountName = c.str(Groups.ACCOUNT_NAME),
                    accountType = c.str(Groups.ACCOUNT_TYPE),
                )
            }
        }
        out
    }

    override suspend fun createGroup(title: String, account: AccountRef?): Long? = withContext(Dispatchers.IO) {
        if (!canWrite() || title.isBlank()) return@withContext null
        val values = ContentValues().apply {
            put(Groups.TITLE, title.trim())
            put(Groups.GROUP_VISIBLE, 1)
            put(Groups.SHOULD_SYNC, if (account?.type != null) 1 else 0)
            account?.name?.let { put(Groups.ACCOUNT_NAME, it) }
            account?.type?.let { put(Groups.ACCOUNT_TYPE, it) }
        }
        runCatching { resolver.insert(Groups.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull() }
            .getOrNull()
    }

    override suspend fun renameGroups(ids: List<Long>, title: String): Boolean = withContext(Dispatchers.IO) {
        if (!canWrite() || title.isBlank()) return@withContext false
        val values = ContentValues().apply { put(Groups.TITLE, title.trim()) }
        val validIds = ids.distinct().filter { it > 0L }
        if (validIds.isEmpty()) return@withContext false
        val updated = validIds.count { id ->
            runCatching {
                resolver.update(ContentUris.withAppendedId(Groups.CONTENT_URI, id), values, null, null) > 0
            }.getOrDefault(false)
        }
        updated == validIds.size
    }

    override suspend fun deleteGroups(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext 0
        ids.distinct().filter { it > 0L }.sumOf { id ->
            runCatching {
                resolver.delete(ContentUris.withAppendedId(Groups.CONTENT_URI, id), null, null)
            }.getOrDefault(0)
        }
    }

    override suspend fun groupMembers(groupRowId: Long): List<Long> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        val ids = linkedSetOf<Long>()
        try {
            resolver.query(
                Data.CONTENT_URI,
                arrayOf(GroupMembership.CONTACT_ID),
                "${GroupMembership.GROUP_ROW_ID}=? AND ${Data.MIMETYPE}=?",
                arrayOf(groupRowId.toString(), GroupMembership.CONTENT_ITEM_TYPE),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.lng(GroupMembership.CONTACT_ID)
                    if (id != 0L) ids += id
                }
            }
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The contacts provider rejected the group members query.", error)
        } catch (error: SecurityException) {
            Log.w(TAG, "The contacts provider denied the group members query.", error)
        }
        ids.toList()
    }

    override suspend fun deleted(): List<DeletedContact> = withContext(Dispatchers.IO) {
        if (!canRead()) return@withContext emptyList()
        val out = mutableListOf<DeletedContact>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE, RawContacts.CONTACT_ID),
            "${RawContacts.DELETED}=1",
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.lng(RawContacts._ID)
                val account = c.str(RawContacts.ACCOUNT_NAME) ?: c.str(RawContacts.ACCOUNT_TYPE) ?: ""
                out += DeletedContact(id, "#$id", account)
            }
        }
        out
    }

    override suspend fun restore(rawIds: List<Long>): Int = withContext(Dispatchers.IO) {
        if (!canWrite()) return@withContext 0
        var count = 0
        rawIds.forEach { id ->
            val values = ContentValues().apply { put(RawContacts.DELETED, 0) }
            count += resolver.update(ContentUris.withAppendedId(RawContacts.CONTENT_URI, id), values, null, null)
        }
        count
    }

    override suspend fun syncStatus(): SyncStatus = withContext(Dispatchers.IO) {
        val google = googleAccounts()
        val master = try {
            android.content.ContentResolver.getMasterSyncAutomatically()
        } catch (_: Exception) {
            false
        }
        val auto = google.any {
            try {
                android.content.ContentResolver.getSyncAutomatically(it, ContactsContract.AUTHORITY)
            } catch (_: Exception) {
                false
            }
        }
        SyncStatus(google.isNotEmpty(), master, auto, syncReason(google.isNotEmpty(), master, auto))
    }

    override suspend fun requestSync(): Boolean = withContext(Dispatchers.IO) {
        val accounts = googleAccounts()
        if (accounts.isEmpty()) return@withContext false
        accounts.forEach {
            android.content.ContentResolver.requestSync(it, ContactsContract.AUTHORITY, android.os.Bundle())
        }
        true
    }

    private fun googleAccounts() = if (context.granted(android.Manifest.permission.GET_ACCOUNTS)) {
        AccountManager.get(context).getAccountsByType("com.google").toList()
    } else emptyList()

    private fun observeSignal(uri: Uri): Flow<Unit> = callbackFlow {
        val observer = object : android.database.ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        if (canRead()) resolver.registerContentObserver(uri, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    private companion object {
        const val TAG = "DualPhoneContacts"
    }

    private fun loadSummaries(): List<ContactSummary> {
        val accounts = rawAccountRows().groupBy { it.first }
        val phones = loadIndex().groupBy { it.contactId }
        val out = mutableListOf<ContactSummary>()
        resolver.query(
            Contacts.CONTENT_URI,
            arrayOf(
                Contacts._ID,
                Contacts.LOOKUP_KEY,
                Contacts.DISPLAY_NAME_PRIMARY,
                Contacts.PHOTO_THUMBNAIL_URI,
                Contacts.STARRED,
                Contacts.HAS_PHONE_NUMBER,
                Contacts.CONTACT_LAST_UPDATED_TIMESTAMP,
            ),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.lng(Contacts._ID)
                val accountRows = accounts[id].orEmpty()
                val account = accountRows.minByOrNull { accountPriority(it.third) }
                val phone = phones[id].orEmpty().firstOrNull()?.number
                val display = c.str(Contacts.DISPLAY_NAME_PRIMARY).orEmpty()
                val parts = splitDisplay(display)
                out += ContactSummary(
                    id = id,
                    lookupKey = c.str(Contacts.LOOKUP_KEY).orEmpty(),
                    displayName = display,
                    givenName = parts.first,
                    familyName = parts.second,
                    organization = "",
                    photoUri = c.str(Contacts.PHOTO_THUMBNAIL_URI) ?: c.str(Contacts.PHOTO_URI),
                    starred = c.int(Contacts.STARRED) == 1,
                    primaryPhone = phone,
                    hasPhone = c.int(Contacts.HAS_PHONE_NUMBER) == 1,
                    accountKind = accountKindOf(account?.third),
                    accountName = account?.second,
                    linked = accountRows.size > 1,
                    updatedAt = c.lng(Contacts.CONTACT_LAST_UPDATED_TIMESTAMP),
                )
            }
        }
        return out
    }

    private fun loadIndex(): List<PhoneIndexEntry> {
        val out = mutableListOf<PhoneIndexEntry>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(
                Phone.CONTACT_ID,
                Phone.DISPLAY_NAME,
                Phone.NUMBER,
                Phone.PHOTO_THUMBNAIL_URI,
                Phone.PHOTO_URI,
                Phone.TYPE,
                Phone.LABEL,
            ),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val number = c.str(Phone.NUMBER).orEmpty()
                if (number.isBlank()) continue
                out += PhoneIndexEntry(
                    contactId = c.lng(Phone.CONTACT_ID),
                    name = c.str(Phone.DISPLAY_NAME).orEmpty(),
                    number = number,
                    normalized = PhoneNumbers.normalize(number),
                    photoUri = c.str(Phone.PHOTO_THUMBNAIL_URI) ?: c.str(Phone.PHOTO_URI),
                    typeLabel = c.str(Phone.LABEL).orEmpty(),
                )
            }
        }
        return out
    }

    private fun rawAccountRows(): List<Triple<Long, String?, String?>> {
        val out = mutableListOf<Triple<Long, String?, String?>>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE, RawContacts._ID),
            "${RawContacts.DELETED}=0",
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                out += Triple(c.lng(RawContacts.CONTACT_ID), c.str(RawContacts.ACCOUNT_NAME), c.str(RawContacts.ACCOUNT_TYPE))
            }
        }
        return out
    }

    private fun rawContacts(contactId: Long): List<Triple<Long, String?, String?>> {
        val out = mutableListOf<Triple<Long, String?, String?>>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
            "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0",
            arrayOf(contactId.toString()),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                out += Triple(c.lng(RawContacts._ID), c.str(RawContacts.ACCOUNT_NAME), c.str(RawContacts.ACCOUNT_TYPE))
            }
        }
        return out
    }

    private fun insert(draft: ContactDraft): SaveResult {
        val ops = ArrayList<ContentProviderOperation>()
        val account = draft.account
        ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
            .withValue(RawContacts.ACCOUNT_TYPE, account?.type)
            .withValue(RawContacts.ACCOUNT_NAME, account?.name)
            .build()
        appendDataOps(ops, draft, rawBackRef = 0, rawId = null)
        val results = resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val rawId = results.firstOrNull()?.uri?.lastPathSegment?.toLongOrNull()
        if (rawId != null) {
            val contactId = contactIdOfRaw(rawId)
            if (contactId != null) {
                if (draft.starred) setStarredBlocking(contactId, true)
                if (draft.customRingtone != null) {
                    val cv = ContentValues().apply {
                        put(Contacts.CUSTOM_RINGTONE, draft.customRingtone)
                    }
                    try {
                        resolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId), cv, null, null)
                    } catch (_: Exception) {}
                }
            }
        }
        return SaveResult.Saved(rawId)
    }

    private fun update(draft: ContactDraft): SaveResult {
        val rawId = draft.rawContactId ?: return SaveResult.Failed("NO_RAW")
        val ops = ArrayList<ContentProviderOperation>()

        fun values(block: ContentValues.() -> Unit) = ContentValues().apply(block)
        val name = values {
            put(StructuredName.GIVEN_NAME, draft.givenName)
            put(StructuredName.FAMILY_NAME, draft.familyName)
            put(StructuredName.MIDDLE_NAME, draft.middleName)
            put(StructuredName.PREFIX, draft.prefix)
            put(StructuredName.SUFFIX, draft.suffix)
            put(
                StructuredName.DISPLAY_NAME,
                formatDisplayName(
                    draft.givenName,
                    draft.middleName,
                    draft.familyName,
                    draft.nickname,
                    com.dualphone.app.core.common.NameOrder.GIVEN_FIRST,
                ),
            )
        }
        replaceMimeRows(ops, rawId, StructuredName.CONTENT_ITEM_TYPE, listOf(name), preserveExtraRows = true)

        val nicknames = draft.nickname.takeIf { it.isNotBlank() }?.let {
            listOf(values { put(Nickname.NAME, it) })
        }.orEmpty()
        replaceMimeRows(ops, rawId, Nickname.CONTENT_ITEM_TYPE, nicknames, preserveExtraRows = true)

        val organizations = if (draft.company.isNotBlank() || draft.jobTitle.isNotBlank()) {
            listOf(values {
                put(Organization.COMPANY, draft.company)
                put(Organization.TITLE, draft.jobTitle)
            })
        } else {
            emptyList()
        }
        replaceMimeRows(
            ops,
            rawId,
            Organization.CONTENT_ITEM_TYPE,
            organizations,
            preserveExtraRows = true,
            insertDefaults = values { put(Organization.TYPE, Organization.TYPE_WORK) },
        )

        replaceMimeRows(
            ops,
            rawId,
            Phone.CONTENT_ITEM_TYPE,
            draft.phones.filter { it.number.isNotBlank() }.map { phone ->
                values {
                    put(Phone.NUMBER, phone.number)
                    put(Phone.TYPE, phone.type)
                    put(Phone.LABEL, phone.customLabel.takeIf { it.isNotBlank() })
                    put(Data.IS_PRIMARY, if (phone.primary) 1 else 0)
                    put(Data.IS_SUPER_PRIMARY, if (phone.primary) 1 else 0)
                }
            },
        )
        replaceMimeRows(
            ops,
            rawId,
            Email.CONTENT_ITEM_TYPE,
            draft.emails.filter { it.value.isNotBlank() }.map { email ->
                values {
                    put(Email.ADDRESS, email.value)
                    put(Email.TYPE, email.type)
                    put(Email.LABEL, email.customLabel.takeIf { it.isNotBlank() })
                }
            },
        )
        replaceMimeRows(
            ops,
            rawId,
            StructuredPostal.CONTENT_ITEM_TYPE,
            draft.addresses.filter {
                it.formatted.isNotBlank() || it.street.isNotBlank() || it.city.isNotBlank()
            }.map { address ->
                values {
                    put(StructuredPostal.FORMATTED_ADDRESS, address.formatted.takeIf { it.isNotBlank() })
                    put(StructuredPostal.STREET, address.street)
                    put(StructuredPostal.CITY, address.city)
                    put(StructuredPostal.POSTCODE, address.postcode)
                    put(StructuredPostal.REGION, address.region)
                    put(StructuredPostal.COUNTRY, address.country)
                    put(StructuredPostal.TYPE, address.type)
                }
            },
        )
        replaceMimeRows(
            ops,
            rawId,
            Website.CONTENT_ITEM_TYPE,
            draft.websites.filter { it.isNotBlank() }.map { site ->
                values { put(Website.URL, site) }
            },
            insertDefaults = values { put(Website.TYPE, Website.TYPE_OTHER) },
        )
        val notes = draft.notes.takeIf { it.isNotBlank() }?.let {
            listOf(values { put(Note.NOTE, it) })
        }.orEmpty()
        replaceMimeRows(ops, rawId, Note.CONTENT_ITEM_TYPE, notes, preserveExtraRows = true)

        val birthdayRows = draft.birthday.takeIf { it.isNotBlank() }?.let {
            listOf(values { put(Event.START_DATE, it) })
        }.orEmpty()
        replaceMimeRows(
            ops,
            rawId,
            Event.CONTENT_ITEM_TYPE,
            birthdayRows,
            insertDefaults = values { put(Event.TYPE, Event.TYPE_BIRTHDAY) },
            extraSelection = "${Event.TYPE}=?",
            extraSelectionArgs = arrayOf(Event.TYPE_BIRTHDAY.toString()),
        )
        replaceMimeRows(
            ops,
            rawId,
            Relation.CONTENT_ITEM_TYPE,
            draft.relations.filter { it.value.isNotBlank() }.map { relation ->
                values {
                    put(Relation.NAME, relation.value)
                    put(Relation.TYPE, relation.type)
                    put(Relation.LABEL, relation.customLabel.takeIf { it.isNotBlank() })
                }
            },
        )
        if (draft.photoChanged) {
            val photos = draft.photoBytes?.let { listOf(values { put(Photo.PHOTO, it) }) }.orEmpty()
            replaceMimeRows(ops, rawId, Photo.CONTENT_ITEM_TYPE, photos)
        }

        resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val targetContactId = draft.contactId ?: contactIdOfRaw(rawId)
        if (targetContactId != null) {
            setStarredBlocking(targetContactId, draft.starred)
            val cv = ContentValues().apply {
                put(Contacts.CUSTOM_RINGTONE, draft.customRingtone)
            }
            try {
                resolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, targetContactId), cv, null, null)
            } catch (_: Exception) {}
        }
        return SaveResult.Saved(rawId)
    }

    private fun replaceMimeRows(
        ops: ArrayList<ContentProviderOperation>,
        rawId: Long,
        mime: String,
        rows: List<ContentValues>,
        preserveExtraRows: Boolean = false,
        insertDefaults: ContentValues? = null,
        extraSelection: String? = null,
        extraSelectionArgs: Array<String> = emptyArray(),
    ) {
        val selection = buildString {
            append("${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?")
            if (!extraSelection.isNullOrBlank()) append(" AND ($extraSelection)")
        }
        val selectionArgs = arrayOf(rawId.toString(), mime) + extraSelectionArgs
        val existingIds = resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data._ID),
            selection,
            selectionArgs,
            "${Data._ID} ASC",
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getLong(0))
            }
        }.orEmpty()

        rows.forEachIndexed { index, row ->
            val existingId = if (preserveExtraRows && rows.size == 1) {
                existingIds.lastOrNull()
            } else {
                existingIds.getOrNull(index)
            }
            if (existingId == null) {
                val operation = ContentProviderOperation.newInsert(Data.CONTENT_URI)
                    .withValue(Data.RAW_CONTACT_ID, rawId)
                    .withValue(Data.MIMETYPE, mime)
                insertDefaults?.keySet()?.forEach { key -> operation.withValue(key, insertDefaults.get(key)) }
                row.keySet().forEach { key -> operation.withValue(key, row.get(key)) }
                ops += operation.build()
            } else {
                val operation = ContentProviderOperation.newUpdate(Data.CONTENT_URI)
                    .withSelection("${Data._ID}=?", arrayOf(existingId.toString()))
                row.keySet().forEach { key -> operation.withValue(key, row.get(key)) }
                ops += operation.build()
            }
        }

        if (!preserveExtraRows || rows.isEmpty()) {
            existingIds.drop(rows.size).forEach { id ->
                ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
                    .withSelection("${Data._ID}=?", arrayOf(id.toString()))
                    .build()
            }
        }
    }

    private fun appendDataOps(
        ops: ArrayList<ContentProviderOperation>,
        draft: ContactDraft,
        rawBackRef: Int?,
        rawId: Long?,
    ) {
        fun insert(mime: String): ContentProviderOperation.Builder {
            val b = ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValue(Data.MIMETYPE, mime)
            if (rawBackRef != null) b.withValueBackReference(Data.RAW_CONTACT_ID, rawBackRef)
            else b.withValue(Data.RAW_CONTACT_ID, rawId)
            return b
        }
        ops += insert(StructuredName.CONTENT_ITEM_TYPE)
            .withValue(StructuredName.GIVEN_NAME, draft.givenName)
            .withValue(StructuredName.FAMILY_NAME, draft.familyName)
            .withValue(StructuredName.MIDDLE_NAME, draft.middleName)
            .withValue(StructuredName.PREFIX, draft.prefix)
            .withValue(StructuredName.SUFFIX, draft.suffix)
            .withValue(StructuredName.DISPLAY_NAME, formatDisplayName(draft.givenName, draft.middleName, draft.familyName, draft.nickname, com.dualphone.app.core.common.NameOrder.GIVEN_FIRST))
            .build()
        if (draft.nickname.isNotBlank()) {
            ops += insert(Nickname.CONTENT_ITEM_TYPE).withValue(Nickname.NAME, draft.nickname).build()
        }
        if (draft.company.isNotBlank() || draft.jobTitle.isNotBlank()) {
            ops += insert(Organization.CONTENT_ITEM_TYPE)
                .withValue(Organization.COMPANY, draft.company)
                .withValue(Organization.TITLE, draft.jobTitle)
                .withValue(Organization.TYPE, Organization.TYPE_WORK)
                .build()
        }
        draft.phones.filter { it.number.isNotBlank() }.forEach { phone ->
            ops += insert(Phone.CONTENT_ITEM_TYPE)
                .withValue(Phone.NUMBER, phone.number)
                .withValue(Phone.TYPE, phone.type)
                .withValue(Phone.LABEL, phone.customLabel.ifBlank { null })
                .withValue(Data.IS_PRIMARY, if (phone.primary) 1 else 0)
                .withValue(Data.IS_SUPER_PRIMARY, if (phone.primary) 1 else 0)
                .build()
        }
        draft.emails.filter { it.value.isNotBlank() }.forEach { email ->
            ops += insert(Email.CONTENT_ITEM_TYPE)
                .withValue(Email.ADDRESS, email.value)
                .withValue(Email.TYPE, email.type)
                .withValue(Email.LABEL, email.customLabel.ifBlank { null })
                .build()
        }
        draft.addresses.filter { it.formatted.isNotBlank() || it.street.isNotBlank() || it.city.isNotBlank() }.forEach { address ->
            ops += insert(StructuredPostal.CONTENT_ITEM_TYPE)
                .withValue(StructuredPostal.FORMATTED_ADDRESS, address.formatted.ifBlank { null })
                .withValue(StructuredPostal.STREET, address.street)
                .withValue(StructuredPostal.CITY, address.city)
                .withValue(StructuredPostal.POSTCODE, address.postcode)
                .withValue(StructuredPostal.REGION, address.region)
                .withValue(StructuredPostal.COUNTRY, address.country)
                .withValue(StructuredPostal.TYPE, address.type)
                .build()
        }
        draft.websites.filter { it.isNotBlank() }.forEach { site ->
            ops += insert(Website.CONTENT_ITEM_TYPE).withValue(Website.URL, site).withValue(Website.TYPE, Website.TYPE_OTHER).build()
        }
        if (draft.notes.isNotBlank()) ops += insert(Note.CONTENT_ITEM_TYPE).withValue(Note.NOTE, draft.notes).build()
        if (draft.birthday.isNotBlank()) {
            ops += insert(Event.CONTENT_ITEM_TYPE)
                .withValue(Event.START_DATE, draft.birthday)
                .withValue(Event.TYPE, Event.TYPE_BIRTHDAY)
                .build()
        }
        draft.relations.filter { it.value.isNotBlank() }.forEach { relation ->
            ops += insert(Relation.CONTENT_ITEM_TYPE)
                .withValue(Relation.NAME, relation.value)
                .withValue(Relation.TYPE, relation.type)
                .withValue(Relation.LABEL, relation.customLabel.ifBlank { null })
                .build()
        }
        draft.groupId?.takeIf { rawBackRef != null }?.let { group ->
            ops += insert(GroupMembership.CONTENT_ITEM_TYPE).withValue(GroupMembership.GROUP_ROW_ID, group).build()
        }
        if (draft.photoChanged && draft.photoBytes != null) {
            ops += insert(Photo.CONTENT_ITEM_TYPE).withValue(Photo.PHOTO, draft.photoBytes).build()
        }
    }

    private fun setStarredBlocking(id: Long, starred: Boolean) {
        val values = ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }
        resolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), values, null, null)
    }

    private fun contactIdOfRaw(rawId: Long): Long? =
        resolver.query(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId),
            arrayOf(RawContacts.CONTACT_ID),
            null,
            null,
            null,
        )?.use { c -> if (c.moveToFirst()) c.lng(RawContacts.CONTACT_ID).takeIf { it > 0 } else null }

    private fun systemVCard(lookupKey: String): String? = try {
        val uri = Uri.withAppendedPath(Contacts.CONTENT_VCARD_URI, lookupKey)
        resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
    } catch (_: Exception) {
        null
    }

    private fun splitDisplay(display: String): Pair<String, String> {
        val parts = display.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return "" to ""
        if (parts.size == 1) return parts[0] to ""
        return parts.dropLast(1).joinToString(" ") to parts.last()
    }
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

package com.dualphone.app.core.database

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.SpeedSlot
import com.dualphone.app.core.companion.CompanionBridge
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map

@Entity(tableName = "blocked_numbers")
data class BlockedEntity(
    @PrimaryKey val normalized: String,
    val display: String,
    val createdAt: Long,
)

@Entity(tableName = "speed_dial")
data class SpeedDialEntity(
    @PrimaryKey val slot: Int,
    val contactId: Long,
    val number: String,
    val name: String,
)

@Entity(tableName = "favorite_order")
data class FavoriteOrderEntity(
    @PrimaryKey val contactId: Long,
    val position: Int,
)

@Entity(tableName = "contact_sim")
data class ContactSimEntity(
    @PrimaryKey val contactId: Long,
    val subscriptionId: Int,
)

@Entity(tableName = "allowed_numbers")
data class AllowedEntity(
    @PrimaryKey val normalized: String,
    val display: String,
    val createdAt: Long,
)

@Entity(tableName = "blocked_call_logs")
data class BlockedCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val number: String,
    val normalized: String,
    val name: String?,
    val at: Long,
    val reason: String,
)

@Entity(tableName = "caller_directory")
data class CallerEntryEntity(
    @PrimaryKey val key: String,
    val displayNumber: String,
    val name: String,
    val badge: String?,
    val source: String,
    val isSpam: Boolean,
    val updatedAt: Long,
)

/** Note post-appel rattachée à un numéro (chantier T7). */
@Entity(tableName = "call_notes")
data class CallNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val number: String,
    val normalized: String,
    val note: String,
    val createdAt: Long,
)

@Dao
interface LocalDao {
    @Query("SELECT * FROM blocked_numbers ORDER BY createdAt DESC")
    fun observeBlocked(): Flow<List<BlockedEntity>>

    @Query("SELECT * FROM blocked_numbers")
    suspend fun blockedNow(): List<BlockedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlock(entity: BlockedEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreBlocks(rows: List<BlockedEntity>)

    @Query("DELETE FROM blocked_numbers WHERE normalized = :number")
    suspend fun deleteBlock(number: String)

    @Query("SELECT * FROM speed_dial")
    fun observeSpeed(): Flow<List<SpeedDialEntity>>

    @Query("SELECT * FROM speed_dial WHERE slot = :slot")
    suspend fun speed(slot: Int): SpeedDialEntity?

    @Query("SELECT * FROM speed_dial")
    suspend fun speedNow(): List<SpeedDialEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpeed(entity: SpeedDialEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreSpeed(rows: List<SpeedDialEntity>)

    @Query("DELETE FROM speed_dial WHERE slot = :slot")
    suspend fun clearSpeed(slot: Int)

    @Query("SELECT * FROM favorite_order")
    fun observeFavorites(): Flow<List<FavoriteOrderEntity>>

    @Query("SELECT * FROM favorite_order")
    suspend fun favoritesNow(): List<FavoriteOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(entity: FavoriteOrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreFavorites(rows: List<FavoriteOrderEntity>)

    @Query("DELETE FROM favorite_order")
    suspend fun clearFavorites()

    @Query("SELECT * FROM contact_sim WHERE contactId = :id")
    suspend fun simPref(id: Long): ContactSimEntity?

    @Query("SELECT * FROM contact_sim")
    suspend fun contactSimsNow(): List<ContactSimEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSim(entity: ContactSimEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreContactSims(rows: List<ContactSimEntity>)

    @Query("DELETE FROM contact_sim WHERE contactId = :id")
    suspend fun clearSim(id: Long)

    @Query("SELECT * FROM allowed_numbers ORDER BY createdAt DESC")
    fun observeAllowed(): Flow<List<AllowedEntity>>

    @Query("SELECT * FROM allowed_numbers")
    suspend fun allowedNow(): List<AllowedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllowed(entity: AllowedEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreAllowed(rows: List<AllowedEntity>)

    @Query("DELETE FROM allowed_numbers WHERE normalized = :number")
    suspend fun deleteAllowed(number: String)

    @Query("SELECT * FROM blocked_call_logs ORDER BY at DESC")
    fun observeBlockedCalls(): Flow<List<BlockedCallEntity>>

    @Query("SELECT * FROM blocked_call_logs")
    suspend fun blockedCallsNow(): List<BlockedCallEntity>

    @Query("SELECT COUNT(*) FROM blocked_call_logs WHERE number = :number AND at = :at AND reason = :reason")
    suspend fun blockedCallExists(number: String, at: Long, reason: String): Int

    @Insert
    suspend fun insertBlockedCall(entity: BlockedCallEntity)

    @Query("SELECT * FROM caller_directory")
    suspend fun callersNow(): List<CallerEntryEntity>

    @Query("DELETE FROM blocked_call_logs WHERE id = :id")
    suspend fun deleteBlockedCall(id: Long)

    @Query("DELETE FROM blocked_call_logs")
    suspend fun clearBlockedCalls()

    @Query("SELECT * FROM caller_directory")
    fun observeCallers(): Flow<List<CallerEntryEntity>>

    @Query("SELECT * FROM caller_directory WHERE `key` = :key LIMIT 1")
    suspend fun caller(key: String): CallerEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCaller(entity: CallerEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreCallers(rows: List<CallerEntryEntity>)

    @Query("DELETE FROM caller_directory WHERE `key` = :key")
    suspend fun deleteCaller(key: String)

    @Query("SELECT * FROM call_notes ORDER BY createdAt DESC")
    fun observeNotes(): Flow<List<CallNoteEntity>>

    @Query("SELECT * FROM call_notes ORDER BY createdAt DESC")
    suspend fun notesNow(): List<CallNoteEntity>

    @Insert
    suspend fun insertNote(entity: CallNoteEntity): Long

    @Query("DELETE FROM call_notes WHERE id = :id")
    suspend fun deleteNote(id: Long)
}

@Database(
    entities = [
        BlockedEntity::class,
        SpeedDialEntity::class,
        FavoriteOrderEntity::class,
        ContactSimEntity::class,
        AllowedEntity::class,
        BlockedCallEntity::class,
        CallerEntryEntity::class,
        CallNoteEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun localDao(): LocalDao

    companion object {
        /** Ajoute les tables de liste blanche et de journal des appels bloqués. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `allowed_numbers` " +
                        "(`normalized` TEXT NOT NULL, `display` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`normalized`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `blocked_call_logs` " +
                        "(`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `number` TEXT NOT NULL, " +
                        "`normalized` TEXT NOT NULL, `name` TEXT, `at` INTEGER NOT NULL, `reason` TEXT NOT NULL)",
                )
            }
        }

        /** Ajoute le cache local d'identification des appelants (Caller ID). */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `caller_directory` " +
                        "(`key` TEXT NOT NULL, `displayNumber` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`badge` TEXT, `source` TEXT NOT NULL, `isSpam` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))",
                )
            }
        }

        /** Ajoute les notes post-appel (chantier T7). */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `call_notes` " +
                        "(`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `number` TEXT NOT NULL, " +
                        "`normalized` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
            }
        }
    }
}

class SpeedDialStore(private val dao: LocalDao) {
    fun observe(): Flow<List<SpeedSlot>> = dao.observeSpeed().map { rows ->
        (2..9).map { slot ->
            val row = rows.firstOrNull { it.slot == slot }
            SpeedSlot(slot, row?.contactId, row?.number, row?.name)
        }
    }

    suspend fun assign(slot: Int, contactId: Long, number: String, name: String) {
        dao.upsertSpeed(SpeedDialEntity(slot, contactId, number, name))
    }

    suspend fun clear(slot: Int) = dao.clearSpeed(slot)

    suspend fun numberFor(slot: Int): SpeedDialEntity? = dao.speed(slot)
}

class FavoriteOrderStore(private val dao: LocalDao) {
    fun observe(): Flow<Map<Long, Int>> = dao.observeFavorites().map { rows ->
        rows.associate { it.contactId to it.position }
    }

    suspend fun replace(order: Map<Long, Int>) {
        dao.clearFavorites()
        order.forEach { (id, position) -> dao.upsertFavorite(FavoriteOrderEntity(id, position)) }
    }
}

class ContactSimStore(private val dao: LocalDao, private val context: Context) {
    suspend fun get(contactId: Long): Int? {
        val shared = CompanionBridge.readContactSim(context, contactId)
        if (shared.providerAvailable && shared.found) {
            val remote = shared.subscriptionId?.takeIf { it >= 0 }
            if (remote == null) dao.clearSim(contactId)
            else dao.upsertSim(ContactSimEntity(contactId, remote))
            return remote
        }
        val local = dao.simPref(contactId)?.subscriptionId
        if (shared.providerAvailable && local != null) {
            CompanionBridge.writeContactSim(context, contactId, local)
        }
        return local
    }

    suspend fun set(contactId: Long, subscriptionId: Int?) {
        if (subscriptionId == null) dao.clearSim(contactId)
        else dao.upsertSim(ContactSimEntity(contactId, subscriptionId))
        CompanionBridge.writeContactSim(context, contactId, subscriptionId ?: -1)
    }

    suspend fun synchronizeWithCompanion() {
        dao.contactSimsNow().forEach { local ->
            val shared = CompanionBridge.readContactSim(context, local.contactId)
            if (!shared.providerAvailable) return@forEach
            if (shared.found) {
                val remote = shared.subscriptionId?.takeIf { it >= 0 }
                if (remote == null) dao.clearSim(local.contactId)
                else if (remote != local.subscriptionId) {
                    dao.upsertSim(local.copy(subscriptionId = remote))
                }
            } else {
                CompanionBridge.writeContactSim(context, local.contactId, local.subscriptionId)
            }
        }
    }
}

class BlockDirectory(private val dao: LocalDao, private val context: Context) {
    fun observe(): Flow<List<BlockedEntity>> = callbackFlow {
        val producer = this
        suspend fun emitCurrent() {
            trySend(current())
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                producer.launch { emitCurrent() }
            }
        }
        context.contentResolver.registerContentObserver(CompanionBridge.BLOCKED_URI, false, observer)
        val localChanges = launch {
            dao.observeBlocked().collect { emitCurrent() }
        }
        emitCurrent()
        awaitClose {
            context.contentResolver.unregisterContentObserver(observer)
            localChanges.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun current(): List<BlockedEntity> {
        val shared = CompanionBridge.readSharedBlocks(context)
        if (shared.providerAvailable) {
            return shared.numbers.map { number ->
                BlockedEntity(
                    normalized = PhoneNumbers.comparisonKey(number).ifBlank { PhoneNumbers.digits(number) },
                    display = number,
                    createdAt = 0L,
                )
            }
        }
        return dao.blockedNow()
    }

    suspend fun sharedBlocksAvailable(): Boolean = CompanionBridge.readSharedBlocks(context).providerAvailable

    suspend fun seedLegacyBlocks(systemNumbers: List<String> = emptyList()) {
        val legacy = (dao.blockedNow().map { it.display } + systemNumbers).distinct()
        CompanionBridge.seedLegacyBlocks(context, legacy)
    }

    suspend fun blockLocal(number: String): String {
        val display = number.trim()
        val key = PhoneNumbers.comparisonKey(display).ifBlank { PhoneNumbers.digits(display) }
        if (key.isEmpty()) return ""
        dao.upsertBlock(BlockedEntity(key, display, System.currentTimeMillis()))
        CompanionBridge.writeSharedBlock(context, display, true)
        return key
    }

    suspend fun unblockLocal(number: String) {
        val keys = setOf(
            PhoneNumbers.comparisonKey(number),
            PhoneNumbers.key(number),
            PhoneNumbers.legacyKey(number),
        ).filter(String::isNotEmpty)
        keys.forEach { dao.deleteBlock(it) }
        CompanionBridge.writeSharedBlock(context, number, false)
    }

    /** Liste blanche : mêmes règles que la liste noire, avec un canal partagé dédié. */
    fun observeAllowed(): Flow<List<AllowedEntity>> = callbackFlow {
        val producer = this
        suspend fun emitCurrent() {
            trySend(currentAllowed())
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                producer.launch { emitCurrent() }
            }
        }
        context.contentResolver.registerContentObserver(CompanionBridge.ALLOWED_URI, false, observer)
        val localChanges = launch {
            dao.observeAllowed().collect { emitCurrent() }
        }
        emitCurrent()
        awaitClose {
            context.contentResolver.unregisterContentObserver(observer)
            localChanges.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun currentAllowed(): List<AllowedEntity> {
        val shared = CompanionBridge.readSharedAllowed(context)
        if (shared.providerAvailable) {
            return shared.numbers.map { number ->
                AllowedEntity(
                    normalized = PhoneNumbers.comparisonKey(number).ifBlank { PhoneNumbers.digits(number) },
                    display = number,
                    createdAt = 0L,
                )
            }
        }
        return dao.allowedNow()
    }

    suspend fun seedLegacyAllowed(numbers: List<String>) {
        val legacy = (dao.allowedNow().map { it.display } + numbers).distinct()
        CompanionBridge.seedSharedAllowed(context, legacy)
    }

    suspend fun allowLocal(number: String): String {
        val display = number.trim()
        val key = PhoneNumbers.comparisonKey(display).ifBlank { PhoneNumbers.digits(display) }
        if (key.isEmpty()) return ""
        dao.upsertAllowed(AllowedEntity(key, display, System.currentTimeMillis()))
        CompanionBridge.writeSharedAllowed(context, display, true)
        return key
    }

    suspend fun unallowLocal(number: String) {
        val keys = setOf(
            PhoneNumbers.comparisonKey(number),
            PhoneNumbers.key(number),
            PhoneNumbers.legacyKey(number),
        ).filter(String::isNotEmpty)
        keys.forEach { dao.deleteAllowed(it) }
        CompanionBridge.writeSharedAllowed(context, number, false)
    }
}

/** Journal local des appels entrants interceptés par le filtre. */
class BlockedCallStore(private val dao: LocalDao) {
    fun observe(): Flow<List<BlockedCallEntity>> = dao.observeBlockedCalls()

    suspend fun record(
        number: String,
        name: String?,
        reason: String,
        at: Long = System.currentTimeMillis(),
    ) {
        val normalized = PhoneNumbers.comparisonKey(number).ifBlank { PhoneNumbers.digits(number) }
        dao.insertBlockedCall(
            BlockedCallEntity(
                number = number,
                normalized = normalized,
                name = name,
                at = at,
                reason = reason,
            ),
        )
    }

    suspend fun remove(id: Long) = dao.deleteBlockedCall(id)

    suspend fun clear() = dao.clearBlockedCalls()
}

/** Annuaire local mis en cache / annoté pour l'identification des appels inconnus. */
class CallerDirectoryStore(private val dao: LocalDao) {
    fun observeAll(): Flow<Map<String, CallerEntryEntity>> = dao.observeCallers().map { rows ->
        rows.associateBy { it.key }
    }

    suspend fun get(number: String): CallerEntryEntity? {
        val k = keyFor(number)
        if (k.isEmpty()) return null
        return dao.caller(k)
    }

    suspend fun saveManual(number: String, name: String, isSpam: Boolean = false) {
        val k = keyFor(number)
        if (k.isEmpty()) return
        val cleanName = name.trim()
        if (cleanName.isEmpty() && !isSpam) {
            dao.deleteCaller(k)
            return
        }
        dao.upsertCaller(
            CallerEntryEntity(
                key = k,
                displayNumber = number.trim(),
                name = cleanName,
                badge = null,
                source = "USER",
                isSpam = isSpam,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun cacheLookup(
        number: String,
        name: String,
        badge: String?,
        source: String,
        isSpam: Boolean = false,
    ) {
        val k = keyFor(number)
        if (k.isEmpty()) return
        val existing = dao.caller(k)
        if (existing?.source == "USER") return
        dao.upsertCaller(
            CallerEntryEntity(
                key = k,
                displayNumber = number.trim(),
                name = name.trim(),
                badge = badge,
                source = source,
                isSpam = isSpam,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun remove(number: String) {
        val k = keyFor(number)
        if (k.isNotEmpty()) dao.deleteCaller(k)
    }

    companion object {
        fun keyFor(number: String): String =
            PhoneNumbers.comparisonKey(number).ifBlank { PhoneNumbers.digits(number) }
    }
}

/** Notes post-appel : saisie texte ou dictée, affichées fiche contact et historique (T7). */
class CallNoteStore(private val dao: LocalDao) {
    fun observe(): Flow<List<CallNoteEntity>> = dao.observeNotes()

    /** Notes d'un numéro précis, les plus récentes d'abord. */
    fun notesFor(number: String): Flow<List<CallNoteEntity>> {
        val key = CallNoteStore.keyFor(number)
        return dao.observeNotes().map { rows -> rows.filter { it.normalized == key } }
    }

    /** Toutes les notes indexées par clé de comparaison du numéro. */
    fun observeByNumber(): Flow<Map<String, List<CallNoteEntity>>> = dao.observeNotes().map { rows ->
        rows.groupBy { it.normalized }
    }

    suspend fun save(number: String, note: String, at: Long = System.currentTimeMillis()): Long {
        val clean = note.trim()
        if (clean.isEmpty()) return 0L
        return dao.insertNote(
            CallNoteEntity(
                number = number.trim(),
                normalized = CallNoteStore.keyFor(number),
                note = clean.take(MAX_NOTE_LENGTH),
                createdAt = at,
            ),
        )
    }

    suspend fun remove(id: Long) = dao.deleteNote(id)

    companion object {
        const val MAX_NOTE_LENGTH = 2_000

        fun keyFor(number: String): String =
            PhoneNumbers.comparisonKey(number).ifBlank { PhoneNumbers.digits(number) }
    }
}

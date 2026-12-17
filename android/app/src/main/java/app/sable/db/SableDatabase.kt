package app.sable.db

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Database
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "conversations",
    indices = [Index(value = ["addressKey"], unique = true), Index("timestamp")],
)
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val addressKey: String,
    val title: String,
    val snippet: String,
    val timestamp: Long,
    val unreadCount: Int = 0,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val spam: Boolean = false,
    val category: String = "PERSONAL",
    val categoryOverride: String? = null,
    val subscriptionId: Int = -1,
    val draft: String = "",
    val isGroup: Boolean = false,
    val privateLocked: Boolean = false,
    val snoozeUntil: Long = 0,
    val customSound: String? = null,
    val threadId: Long? = null,
    val bypassDnd: Boolean = false,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("conversationId"), Index("telephonyId"), Index("status"), Index("timestamp")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val body: String,
    val bodyNorm: String,
    val bodyCipher: String? = null,
    val timestamp: Long,
    val direction: String,
    val status: String,
    val address: String,
    val subscriptionId: Int = -1,
    val isMms: Boolean = false,
    val starred: Boolean = false,
    val pinned: Boolean = false,
    val read: Boolean = true,
    val replyToId: Long? = null,
    val reminderAt: Long = 0,
    val telephonyId: Long? = null,
    val telephonyKind: String? = null,
    val error: String? = null,
    val sendAt: Long = 0,
    val partsTotal: Int = 1,
    val partsAck: Int = 0,
    @ColumnInfo(defaultValue = "0") val deliveryRequested: Boolean = false,
    @ColumnInfo(defaultValue = "0") val partsDelivered: Int = 0,
    @ColumnInfo(defaultValue = "0") val partsDeliveryReported: Int = 0,
    @ColumnInfo(defaultValue = "NULL") val reactionEmoji: String? = null,
    val mimeSummary: String? = null,
)

@Fts4(contentEntity = MessageEntity::class)
@Entity(tableName = "messages_fts")
data class MessageFts(
    val body: String,
    val bodyNorm: String,
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("messageId")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: Long,
    val mime: String,
    val path: String,
    val size: Long,
    val name: String?,
)

@Entity(
    tableName = "participants",
    primaryKeys = ["conversationId", "address"],
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ParticipantEntity(
    val conversationId: Long,
    val address: String,
    val name: String?,
)

@Entity(tableName = "labels")
data class LabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "conversation_labels",
    primaryKeys = ["conversationId", "labelId"],
)
data class ConversationLabelEntity(
    val conversationId: Long,
    val labelId: Long,
)

@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val contactAddress: String? = null,
)

@Entity(tableName = "blocked")
data class BlockedEntity(
    @PrimaryKey val address: String,
    val createdAt: Long,
)

/** Engagement extrait d'un SMS : rendez-vous, rappel, adresse à retenir. */
@Entity(tableName = "engagements")
data class EngagementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val address: String,
    val title: String,
    val dueAt: Long,
    val createdAt: Long,
    val done: Boolean = false,
)

@Dao
interface EngagementDao {
    @Query("SELECT * FROM engagements WHERE done = 0 ORDER BY dueAt ASC")
    fun observePending(): Flow<List<EngagementEntity>>

    @Query("SELECT * FROM engagements WHERE done = 0 AND dueAt > 0")
    suspend fun pending(): List<EngagementEntity>

    @Query("SELECT * FROM engagements WHERE conversationId = :conversationId AND done = 0 ORDER BY dueAt ASC")
    fun observeForConversation(conversationId: Long): Flow<List<EngagementEntity>>

    @Query("SELECT COUNT(*) FROM engagements WHERE conversationId = :conversationId AND title = :title AND dueAt = :dueAt")
    suspend fun countDuplicate(conversationId: Long, title: String, dueAt: Long): Int

    @Insert
    suspend fun insert(entity: EngagementEntity): Long

    @Query("UPDATE engagements SET done = 1 WHERE id = :id")
    suspend fun complete(id: Long)

    @Query("DELETE FROM engagements WHERE id = :id")
    suspend fun delete(id: Long)
}

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val field: String,
    val contains: String,
    val category: String,
)

@Dao
interface ConversationDao {
    @Query(
        """
        SELECT * FROM conversations
        WHERE archived = 0 AND spam = 0 AND blocked = 0 AND privateLocked = 0 AND snoozeUntil <= :now
          AND EXISTS (SELECT 1 FROM messages m WHERE m.conversationId = conversations.id)
        ORDER BY pinned DESC, timestamp DESC
        """,
    )
    fun observeInbox(now: Long): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE blocked = 1 AND privateLocked = 0 ORDER BY timestamp DESC")
    fun observeBlocked(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE archived = 1 AND privateLocked = 0 ORDER BY timestamp DESC")
    fun observeArchived(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE spam = 1 AND privateLocked = 0 ORDER BY timestamp DESC")
    fun observeSpam(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE privateLocked = 1 ORDER BY timestamp DESC")
    fun observePrivate(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    fun observe(id: Long): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun get(id: Long): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE addressKey = :key LIMIT 1")
    suspend fun byKey(key: String): ConversationEntity?

    @Query(
        """
        UPDATE conversations
        SET timestamp = CASE WHEN :timestamp > timestamp THEN :timestamp ELSE timestamp END,
            snippet = CASE WHEN :timestamp >= timestamp THEN :snippet ELSE snippet END,
            unreadCount = unreadCount + :unreadDelta
        WHERE id = :id
        """,
    )
    suspend fun recordImportedMessage(id: Long, timestamp: Long, snippet: String, unreadDelta: Int)

    @Query("SELECT * FROM conversations WHERE privateLocked = 0 ORDER BY timestamp DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE snoozeUntil > 0 AND snoozeUntil <= :now")
    suspend fun dueSnoozes(now: Long): List<ConversationEntity>

    @Insert
    suspend fun insert(entity: ConversationEntity): Long

    @Update
    suspend fun update(entity: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE conversations SET draft = :draft WHERE id = :id")
    suspend fun setDraft(id: Long, draft: String)

    @Query("SELECT * FROM conversations")
    suspend fun all(): List<ConversationEntity>

    @Query("SELECT COALESCE(SUM(unreadCount), 0) FROM conversations WHERE spam = 0 AND blocked = 0 AND privateLocked = 0")
    suspend fun totalUnreadCount(): Int

    @Query("SELECT id FROM conversations WHERE spam = 0 AND blocked = 0 AND privateLocked = 0 AND unreadCount > 0 ORDER BY timestamp DESC LIMIT 2")
    suspend fun unreadConversationIds(): List<Long>
}

/** Nombre total de messages par conversation — alimente le compteur affiché dans la liste (philosophie « compteur » de DualPhone). */
data class ConversationMessageCount(val conversationId: Long, val count: Int)

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY timestamp DESC, id DESC")
    fun paging(id: Long): PagingSource<Int, MessageEntity>

    @Query("SELECT conversationId, COUNT(*) AS count FROM messages GROUP BY conversationId")
    fun observeCounts(): Flow<List<ConversationMessageCount>>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun get(id: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY timestamp DESC LIMIT 1")
    suspend fun latest(id: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE conversationId = :id AND direction = 'in' ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestIncoming(id: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE status IN ('queued','scheduled')")
    suspend fun pendingSends(): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE reminderAt > 0 AND reminderAt <= :now AND status != 'reminded'")
    suspend fun dueReminders(now: Long): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE telephonyId = :telephonyId AND telephonyKind = :kind")
    suspend fun countTelephony(telephonyId: Long, kind: String): Int

    @Query(
        """
        SELECT COUNT(*) FROM messages
        WHERE conversationId = :conversationId
          AND timestamp = :timestamp
          AND direction = :direction
          AND body = :body
        """,
    )
    suspend fun countDuplicate(conversationId: Long, timestamp: Long, direction: String, body: String): Int

    @Insert
    suspend fun insert(entity: MessageEntity): Long

    @Update
    suspend fun update(entity: MessageEntity)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM messages WHERE conversationId = :id")
    suspend fun forConversation(id: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE timestamp <= 0 ORDER BY conversationId ASC, id ASC")
    suspend fun invalidTimestamps(): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE telephonyKind = 'sms' AND telephonyId IS NOT NULL ORDER BY telephonyId ASC, id ASC")
    suspend fun allWithSmsTelephonyId(): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY timestamp DESC LIMIT 50")
    suspend fun recent(id: Long): List<MessageEntity>

    @Query(
        """
        SELECT m.* FROM messages m
        JOIN conversations c ON c.id = m.conversationId
        WHERE c.privateLocked = 0 AND m.bodyNorm LIKE '%' || :tail || '%'
        ORDER BY m.timestamp DESC
        LIMIT 25
        """,
    )
    suspend fun recentMentioning(tail: String): List<MessageEntity>

    @Query("UPDATE messages SET reactionEmoji = :emoji WHERE id = :id")
    suspend fun setReaction(id: Long, emoji: String?)

    @Query(
        """
        SELECT m.* FROM messages m
        JOIN messages_fts ON m.id = messages_fts.rowid
        JOIN conversations c ON c.id = m.conversationId
        WHERE messages_fts MATCH :match
          AND (:sender = '' OR m.address LIKE '%' || :sender || '%' ESCAPE '\')
          AND (:fromTs = 0 OR m.timestamp >= :fromTs)
          AND (:toTs = 0 OR m.timestamp <= :toTs)
          AND (:mediaOnly = 0 OR m.isMms = 1)
          AND (:linkOnly = 0 OR m.body LIKE '%http%')
          AND (:category = '' OR c.category = :category OR IFNULL(c.categoryOverride, '') = :category)
          AND (:sub = -999 OR m.subscriptionId = :sub)
          AND c.privateLocked = 0
        ORDER BY m.timestamp DESC
        LIMIT 200
        """,
    )
    suspend fun searchFts(
        match: String,
        sender: String,
        fromTs: Long,
        toTs: Long,
        mediaOnly: Int,
        linkOnly: Int,
        category: String,
        sub: Int,
    ): List<MessageEntity>

    @Query(
        """
        SELECT m.* FROM messages m
        JOIN conversations c ON c.id = m.conversationId
        WHERE (:sender = '' OR m.address LIKE '%' || :sender || '%' ESCAPE '\')
          AND (:fromTs = 0 OR m.timestamp >= :fromTs)
          AND (:toTs = 0 OR m.timestamp <= :toTs)
          AND (:mediaOnly = 0 OR m.isMms = 1)
          AND (:linkOnly = 0 OR m.body LIKE '%http%')
          AND (:norm = '' OR m.bodyNorm LIKE '%' || :norm || '%' ESCAPE '\')
          AND (:category = '' OR c.category = :category OR IFNULL(c.categoryOverride, '') = :category)
          AND (:sub = -999 OR m.subscriptionId = :sub)
          AND c.privateLocked = 0
        ORDER BY m.timestamp DESC
        LIMIT 200
        """,
    )
    suspend fun searchLike(
        norm: String,
        sender: String,
        fromTs: Long,
        toTs: Long,
        mediaOnly: Int,
        linkOnly: Int,
        category: String,
        sub: Int,
    ): List<MessageEntity>

    @Query(
        """
        SELECT * FROM messages
        WHERE bodyNorm != '' AND conversationId IN (SELECT id FROM conversations WHERE category = 'OTP' OR categoryOverride = 'OTP')
          AND timestamp < :before
        """,
    )
    suspend fun oldOtps(before: Long): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :id AND read = 0 AND direction = 'in'")
    suspend fun unread(id: Long): Int

    @Query("UPDATE messages SET read = 1 WHERE conversationId = :id AND read = 0")
    suspend fun markRead(id: Long)

    @Query("SELECT * FROM messages")
    suspend fun all(): List<MessageEntity>
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE messageId = :messageId")
    suspend fun forMessage(messageId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE messageId = :messageId")
    fun observe(messageId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE size >= :minSize ORDER BY size DESC")
    suspend fun large(minSize: Long): List<AttachmentEntity>

    @Insert
    suspend fun insert(entity: AttachmentEntity): Long

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM attachments")
    suspend fun all(): List<AttachmentEntity>
}

@Dao
interface ParticipantDao {
    @Query("SELECT * FROM participants WHERE conversationId = :id")
    suspend fun forConversation(id: Long): List<ParticipantEntity>

    @Query("SELECT * FROM participants WHERE conversationId = :id")
    fun observe(id: Long): Flow<List<ParticipantEntity>>

    @Insert
    suspend fun insert(entity: ParticipantEntity)

    @Query("DELETE FROM participants WHERE conversationId = :id")
    suspend fun clear(id: Long)
}

@Dao
interface LabelDao {
    @Query("SELECT * FROM labels ORDER BY name")
    fun observe(): Flow<List<LabelEntity>>

    @Insert
    suspend fun insert(entity: LabelEntity): Long

    @Query("DELETE FROM labels WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT labelId FROM conversation_labels WHERE conversationId = :id")
    suspend fun idsFor(id: Long): List<Long>

    @Insert
    suspend fun assign(entity: ConversationLabelEntity)

    @Query("DELETE FROM conversation_labels WHERE conversationId = :conversationId AND labelId = :labelId")
    suspend fun unassign(conversationId: Long, labelId: Long)

    @Query(
        """
        SELECT c.* FROM conversations c
        JOIN conversation_labels cl ON cl.conversationId = c.id
        WHERE cl.labelId = :labelId AND c.privateLocked = 0
        ORDER BY c.timestamp DESC
        """,
    )
    fun conversations(labelId: Long): Flow<List<ConversationEntity>>
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM templates ORDER BY title")
    fun observe(): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates WHERE contactAddress IS NULL OR contactAddress = :address ORDER BY title")
    fun forAddress(address: String): Flow<List<TemplateEntity>>

    @Insert
    suspend fun insert(entity: TemplateEntity): Long

    @Query("DELETE FROM templates WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface BlockedDao {
    @Query("SELECT * FROM blocked ORDER BY createdAt DESC")
    fun observe(): Flow<List<BlockedEntity>>

    @Query("SELECT * FROM blocked ORDER BY createdAt DESC")
    suspend fun all(): List<BlockedEntity>

    @Query("SELECT COUNT(*) FROM blocked WHERE address = :address")
    suspend fun isBlocked(address: String): Int

    @Insert
    suspend fun insert(entity: BlockedEntity)

    @Query("DELETE FROM blocked WHERE address = :address")
    suspend fun delete(address: String)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules")
    fun observe(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules")
    suspend fun all(): List<RuleEntity>

    @Insert
    suspend fun insert(entity: RuleEntity): Long

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        MessageFts::class,
        AttachmentEntity::class,
        ParticipantEntity::class,
        LabelEntity::class,
        ConversationLabelEntity::class,
        TemplateEntity::class,
        BlockedEntity::class,
        RuleEntity::class,
        EngagementEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class SableDatabase : RoomDatabase() {
    abstract fun conversations(): ConversationDao
    abstract fun messages(): MessageDao
    abstract fun attachments(): AttachmentDao
    abstract fun participants(): ParticipantDao
    abstract fun labels(): LabelDao
    abstract fun templates(): TemplateDao
    abstract fun blocked(): BlockedDao
    abstract fun rules(): RuleDao
    abstract fun engagements(): EngagementDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `deliveryRequested` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `partsDelivered` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `partsDeliveryReported` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `reactionEmoji` TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `engagements` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`conversationId` INTEGER NOT NULL, " +
                        "`address` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`dueAt` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`done` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_engagements_dueAt` ON `engagements` (`dueAt`)")
            }
        }

        /**
         * La première version de la 3→4 créait `done` avec un DEFAULT SQL que
         * Room n'attend pas (l'entité n'a pas de defaultValue) : la validation
         * post-migration refusait la table et l'app crashait au démarrage.
         * On recrée la table proprement.
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `engagements`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `engagements` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`conversationId` INTEGER NOT NULL, " +
                        "`address` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`dueAt` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`done` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_engagements_dueAt` ON `engagements` (`dueAt`)")
            }
        }

        fun create(context: Context): SableDatabase =
            Room.databaseBuilder(context, SableDatabase::class.java, "sable.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                // Plus de perte de données silencieuse sur montée de version : une migration manquante
                // doit être écrite explicitement. Seule une rétrogradation (APK antérieur) reste destructive.
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()
    }
}

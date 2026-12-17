package com.dualphone.app.agent

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Mémoire longue de l'assistant — base Room SÉPARÉE de la base principale pour ne
 * jamais toucher au schéma existant (conversations/messages) ni à ses
 * migrations. Tout vit sur le téléphone : rien n'est persisté côté serveur.
 *
 * - [AiMessageEntity] : historique des conversations de l'assistant (plafonné).
 * - [AiFactEntity] : faits appris sur les préférences de l'utilisateur
 *   (« SIM 1 = perso », « ne pas déranger après 22h »), écrits par l'outil
 *   `remember_fact` quand le modèle juge l'information durable.
 * - [AiActionEntity] : journal d'audit de chaque action exécutée par
 *   l'assistant, consultable dans les réglages.
 */

@Entity(tableName = "ai_messages", indices = [androidx.room.Index("createdAt")])
data class AiMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val role: String, // user | assistant
    val content: String,
    val createdAt: Long,
)

@Entity(tableName = "ai_facts", indices = [androidx.room.Index("createdAt")])
data class AiFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val createdAt: Long,
)

@Entity(tableName = "ai_actions", indices = [androidx.room.Index("createdAt")])
data class AiActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tool: String,
    val argsJson: String,
    val result: String,
    val confirmedBy: String, // user | auto | denied
    val createdAt: Long,
)

@Dao
interface AiMessageDao {
    @Query("SELECT * FROM ai_messages ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<AiMessageEntity>

    @Insert
    suspend fun insert(entity: AiMessageEntity)

    @Query("DELETE FROM ai_messages")
    suspend fun clear()

    @Query("DELETE FROM ai_messages WHERE id NOT IN (SELECT id FROM ai_messages ORDER BY createdAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}

@Dao
interface AiFactDao {
    @Query("SELECT * FROM ai_facts ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<AiFactEntity>

    @Query("SELECT * FROM ai_facts ORDER BY createdAt DESC")
    fun observe(): Flow<List<AiFactEntity>>

    @Insert
    suspend fun insert(entity: AiFactEntity): Long

    @Query("DELETE FROM ai_facts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM ai_facts")
    suspend fun clear()
}

@Dao
interface AiActionDao {
    @Query("SELECT * FROM ai_actions ORDER BY createdAt DESC LIMIT :limit")
    fun observe(limit: Int): Flow<List<AiActionEntity>>

    @Insert
    suspend fun insert(entity: AiActionEntity)

    @Query("DELETE FROM ai_actions")
    suspend fun clear()
}

@Database(
    entities = [AiMessageEntity::class, AiFactEntity::class, AiActionEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AgentDatabase : RoomDatabase() {
    abstract fun messages(): AiMessageDao
    abstract fun facts(): AiFactDao
    abstract fun actions(): AiActionDao

    companion object {
        @Volatile
        private var instance: AgentDatabase? = null

        fun create(context: Context): AgentDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AgentDatabase::class.java,
                    "dualphone_agent.db",
                ).build().also { instance = it }
            }
    }
}

package app.vinculo.core.messaging.local

import android.content.Context
import androidx.room.ColumnInfo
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
 * Datos propios de Vínculo. Los mensajes en sí viven en el proveedor de SMS/MMS del
 * sistema; aquí solo se guarda lo que el sistema no tiene.
 */
@Entity(tableName = "conversation_meta")
data class ConversationMeta(
    @PrimaryKey val threadId: Long,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    /** Protegida con huella/rostro/PIN del dispositivo. */
    @ColumnInfo(defaultValue = "0") val locked: Boolean = false,
    val draft: String? = null,
)

/** MMS avisado por el operador pero aún no descargado (sin datos móviles, error…). */
@Entity(tableName = "pending_mms")
data class PendingMms(
    @PrimaryKey val transactionId: String,
    val contentLocation: String,
    val sender: String?,
    val subscriptionId: Int,
    val sizeBytes: Long?,
    val expiresAtSeconds: Long?,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val attempts: Int = 0,
    @ColumnInfo(defaultValue = "0") val downloading: Boolean = false,
)

/** Mensaje programado (se envía con WorkManager a la hora indicada). */
@Entity(tableName = "scheduled_message")
data class ScheduledMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val body: String,
    val sendAt: Long,
    val subscriptionId: Int,
)

/** Respuesta rápida predefinida ("Voy en camino", "Te llamo luego"…). */
@Entity(tableName = "quick_reply")
data class QuickReply(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val position: Int,
)

@Dao
interface ConversationMetaDao {
    @Query("SELECT * FROM conversation_meta")
    fun observeAll(): Flow<List<ConversationMeta>>

    @Query("SELECT * FROM conversation_meta WHERE threadId = :threadId")
    suspend fun get(threadId: Long): ConversationMeta?

    @Query("SELECT * FROM conversation_meta WHERE threadId = :threadId")
    fun getBlocking(threadId: Long): ConversationMeta?

    @Query("INSERT OR IGNORE INTO conversation_meta(threadId) VALUES(:threadId)")
    suspend fun ensure(threadId: Long)

    @Query("UPDATE conversation_meta SET archived = :archived WHERE threadId = :threadId")
    suspend fun updateArchived(threadId: Long, archived: Boolean)

    @Query("UPDATE conversation_meta SET pinned = :pinned WHERE threadId = :threadId")
    suspend fun updatePinned(threadId: Long, pinned: Boolean)

    @Query("UPDATE conversation_meta SET locked = :locked WHERE threadId = :threadId")
    suspend fun updateLocked(threadId: Long, locked: Boolean)

    @Query("UPDATE conversation_meta SET draft = :draft WHERE threadId = :threadId")
    suspend fun updateDraft(threadId: Long, draft: String?)

    @Query("DELETE FROM conversation_meta WHERE threadId = :threadId")
    suspend fun delete(threadId: Long)
}

@Dao
interface PendingMmsDao {
    @Query("SELECT * FROM pending_mms ORDER BY createdAt")
    fun observeAll(): Flow<List<PendingMms>>

    @Query("SELECT * FROM pending_mms ORDER BY createdAt")
    suspend fun all(): List<PendingMms>

    @Query("SELECT * FROM pending_mms WHERE transactionId = :id")
    suspend fun get(id: String): PendingMms?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PendingMms)

    @Query("DELETE FROM pending_mms WHERE transactionId = :id")
    suspend fun delete(id: String)
}

@Dao
interface ScheduledMessageDao {
    @Query("SELECT * FROM scheduled_message WHERE threadId = :threadId ORDER BY sendAt")
    fun observeForThread(threadId: Long): Flow<List<ScheduledMessage>>

    @Query("SELECT * FROM scheduled_message WHERE id = :id")
    suspend fun get(id: Long): ScheduledMessage?

    @Insert
    suspend fun insert(item: ScheduledMessage): Long

    @Query("SELECT * FROM scheduled_message")
    suspend fun all(): List<ScheduledMessage>

    /** Devuelve cuántas filas borró: 0 significa que otro (alarma o trabajador) ya lo tomó. */
    @Query("DELETE FROM scheduled_message WHERE id = :id")
    suspend fun delete(id: Long): Int
}

@Dao
interface QuickReplyDao {
    @Query("SELECT * FROM quick_reply ORDER BY position, id")
    fun observeAll(): Flow<List<QuickReply>>

    @Query("SELECT * FROM quick_reply ORDER BY position, id")
    suspend fun all(): List<QuickReply>

    @Query("SELECT COUNT(*) FROM quick_reply")
    suspend fun count(): Int

    @Insert
    suspend fun insert(item: QuickReply): Long

    @Query("DELETE FROM quick_reply WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(
    entities = [ConversationMeta::class, PendingMms::class, ScheduledMessage::class, QuickReply::class],
    version = 1,
    exportSchema = true,
)
abstract class MessagingDatabase : RoomDatabase() {
    abstract fun conversationMeta(): ConversationMetaDao
    abstract fun pendingMms(): PendingMmsDao
    abstract fun scheduled(): ScheduledMessageDao
    abstract fun quickReplies(): QuickReplyDao

    companion object {
        fun create(context: Context): MessagingDatabase =
            Room.databaseBuilder(context.applicationContext, MessagingDatabase::class.java, "mensajeria.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}

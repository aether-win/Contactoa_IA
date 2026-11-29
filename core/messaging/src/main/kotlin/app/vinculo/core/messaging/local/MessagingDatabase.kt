package app.vinculo.core.messaging.local

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Datos propios de Vínculo sobre cada conversación. Los mensajes en sí viven en el
 * proveedor de SMS/MMS del sistema; aquí solo se guarda lo que el sistema no tiene.
 */
@Entity(tableName = "conversation_meta")
data class ConversationMeta(
    @PrimaryKey val threadId: Long,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    val draft: String? = null,
)

@Dao
interface ConversationMetaDao {
    @Query("SELECT * FROM conversation_meta")
    fun observeAll(): Flow<List<ConversationMeta>>

    @Query("SELECT * FROM conversation_meta WHERE threadId = :threadId")
    suspend fun get(threadId: Long): ConversationMeta?

    @Query("INSERT OR IGNORE INTO conversation_meta(threadId) VALUES(:threadId)")
    suspend fun ensure(threadId: Long)

    @Query("UPDATE conversation_meta SET archived = :archived WHERE threadId = :threadId")
    suspend fun updateArchived(threadId: Long, archived: Boolean)

    @Query("UPDATE conversation_meta SET pinned = :pinned WHERE threadId = :threadId")
    suspend fun updatePinned(threadId: Long, pinned: Boolean)

    @Query("UPDATE conversation_meta SET draft = :draft WHERE threadId = :threadId")
    suspend fun updateDraft(threadId: Long, draft: String?)

    @Query("DELETE FROM conversation_meta WHERE threadId = :threadId")
    suspend fun delete(threadId: Long)
}

@Database(entities = [ConversationMeta::class], version = 1, exportSchema = true)
abstract class MessagingDatabase : RoomDatabase() {
    abstract fun conversationMeta(): ConversationMetaDao

    companion object {
        fun create(context: Context): MessagingDatabase =
            Room.databaseBuilder(context.applicationContext, MessagingDatabase::class.java, "mensajeria.db").build()
    }
}

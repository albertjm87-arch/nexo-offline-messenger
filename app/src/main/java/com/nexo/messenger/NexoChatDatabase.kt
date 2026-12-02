package com.nexo.messenger

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val initials: String,
    val lastMessage: String,
    val lastMessageAt: Long,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId", "createdAt"])]
)
data class MessageEntity(
    @PrimaryKey
    val id: String,
    val conversationId: String,
    val content: String,
    val createdAt: Long,
    val isOutgoing: Boolean
)

@Dao
interface NexoChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT MAX(createdAt) FROM messages WHERE conversationId = :conversationId")
    suspend fun getLatestMessageTimestamp(conversationId: String): Long?

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversation(conversationId: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Query("UPDATE conversations SET name = :name, initials = :initials WHERE id = :conversationId")
    suspend fun updateConversationContact(
        conversationId: String,
        name: String,
        initials: String
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("""
        UPDATE conversations
        SET lastMessage = :message,
            lastMessageAt = :timestamp,
            updatedAt = :timestamp
        WHERE id = :conversationId
    """)
    suspend fun updateConversationPreview(
        conversationId: String,
        message: String,
        timestamp: Long
    )
}

@Database(
    entities = [ConversationEntity::class, MessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class NexoChatDatabase : RoomDatabase() {
    abstract fun chatDao(): NexoChatDao

    companion object {
        @Volatile
        private var INSTANCE: NexoChatDatabase? = null

        fun getInstance(context: Context): NexoChatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexoChatDatabase::class.java,
                    "nexo_chat_database"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class NexoChatRepository(context: Context) {
    private val database = NexoChatDatabase.getInstance(context)
    private val dao = database.chatDao()

    fun observeConversations(): Flow<List<ConversationEntity>> =
        dao.observeConversations()

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun ensureConversation(contact: NexoContact) {
        withContext(Dispatchers.IO) {
            require(contact.id.isNotBlank()) {
                "El contacto no tiene un identificador válido."
            }

            val now = System.currentTimeMillis()
            val initials = contact.name.firstOrNull()?.uppercase() ?: "N"

            database.withTransaction {
                val existing = dao.getConversation(contact.id)

                if (existing == null) {
                    dao.insertConversation(
                        ConversationEntity(
                            id = contact.id,
                            name = contact.name,
                            initials = initials,
                            lastMessage = "Todavía no hay mensajes",
                            lastMessageAt = 0L,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                } else {
                    dao.updateConversationContact(
                        conversationId = contact.id,
                        name = contact.name,
                        initials = initials
                    )
                }

                check(dao.getConversation(contact.id) != null) {
                    "No se pudo guardar la conversación."
                }
            }
        }
    }

    suspend fun sendMessage(conversationId: String, content: String) {
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return

        withContext(Dispatchers.IO) {
            database.withTransaction {
                check(dao.getConversation(conversationId) != null) {
                    "No se encontró la conversación."
                }

                val now = System.currentTimeMillis()
                val latestTimestamp =
                    dao.getLatestMessageTimestamp(conversationId) ?: 0L
                val messageTimestamp = if (latestTimestamp >= now) {
                    latestTimestamp + 1L
                } else {
                    now
                }

                val message = MessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = conversationId,
                    content = cleanContent,
                    createdAt = messageTimestamp,
                    isOutgoing = true
                )

                val inserted = dao.insertMessage(message)
                if (inserted != -1L) {
                    dao.updateConversationPreview(
                        conversationId = conversationId,
                        message = cleanContent,
                        timestamp = messageTimestamp
                    )
                }
            }
        }
    }
}

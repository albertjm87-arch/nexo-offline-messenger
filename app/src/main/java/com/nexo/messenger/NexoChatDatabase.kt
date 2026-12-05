package com.nexo.messenger

import android.content.Context
import androidx.room.ColumnInfo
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
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

object PairingVerificationStatus {
    const val REVERIFY_REQUIRED = "REVERIFY_REQUIRED"
    const val VERIFIED = "VERIFIED"
}

object MessageDeliveryStatus {
    const val LOCAL = "LOCAL"
    const val PENDING = "PENDING"
    const val SENT = "SENT"
    const val DELIVERED = "DELIVERED"
    const val EXPIRED = "EXPIRED"
}

@Entity(
    tableName = "conversations",
    indices = [Index(value = ["isArchived", "lastMessageAt"])]
)
data class ConversationEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val initials: String,
    val lastMessage: String,
    val lastMessageAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    @androidx.room.ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false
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
    indices = [
        Index(value = ["conversationId", "createdAt"]),
        Index(value = ["deliveryStatus", "expiresAt"])
    ]
)
data class MessageEntity(
    @PrimaryKey
    val id: String,
    val conversationId: String,
    val content: String,
    val createdAt: Long,
    val isOutgoing: Boolean,
    val expiresAt: Long?,
    @ColumnInfo(defaultValue = "'LOCAL'")
    val deliveryStatus: String = MessageDeliveryStatus.LOCAL
)

@Entity(
    tableName = "paired_devices",
    indices = [
        Index(value = ["remoteUserId"]),
        Index(value = ["fingerprint"], unique = true)
    ]
)
data class PairedDeviceEntity(
    @PrimaryKey
    val localContactId: String,
    val remoteUserId: String,
    val publicKeyBase64: String,
    val fingerprint: String,
    val pairedAt: Long,
    @ColumnInfo(defaultValue = "'REVERIFY_REQUIRED'")
    val verificationStatus: String = PairingVerificationStatus.REVERIFY_REQUIRED
)

@Entity(
    tableName = "consumed_pairing_nonces",
    indices = [Index(value = ["expiresAt"])]
)
data class ConsumedPairingNonceEntity(
    @PrimaryKey
    val nonce: String,
    val expiresAt: Long
)

@Dao
interface NexoChatDao {
    @Query("SELECT * FROM paired_devices ORDER BY pairedAt DESC")
    fun observePairedDevices(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM paired_devices LIMIT 1)")
    suspend fun hasPairedDevices(): Boolean

    @Query("SELECT * FROM paired_devices WHERE localContactId = :contactId LIMIT 1")
    suspend fun getPairedDevice(contactId: String): PairedDeviceEntity?

    @Query("""
        SELECT * FROM paired_devices
        WHERE localContactId = :contactId
          AND verificationStatus = 'VERIFIED'
        LIMIT 1
    """)
    suspend fun getVerifiedPairedDevice(
        contactId: String
    ): PairedDeviceEntity?

    @Query("SELECT * FROM paired_devices WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun getPairedDeviceByFingerprint(fingerprint: String): PairedDeviceEntity?

    @Query("DELETE FROM consumed_pairing_nonces WHERE expiresAt <= :now")
    suspend fun deleteExpiredPairingNonces(now: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConsumedPairingNonce(nonce: ConsumedPairingNonceEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPairedDevice(device: PairedDeviceEntity)

    @Query("""
        UPDATE paired_devices
        SET remoteUserId = :remoteUserId,
            publicKeyBase64 = :publicKeyBase64,
            fingerprint = :fingerprint,
            pairedAt = :pairedAt,
            verificationStatus = 'REVERIFY_REQUIRED'
        WHERE localContactId = :contactId
    """)
    suspend fun updatePairedDevice(
        contactId: String,
        remoteUserId: String,
        publicKeyBase64: String,
        fingerprint: String,
        pairedAt: Long
    ): Int

    @Query("""
        UPDATE paired_devices
        SET verificationStatus = 'VERIFIED'
        WHERE localContactId = :contactId
          AND fingerprint = :confirmedFingerprint
          AND verificationStatus = 'REVERIFY_REQUIRED'
    """)
    suspend fun confirmPairedDeviceFingerprint(
        contactId: String,
        confirmedFingerprint: String
    ): Int

    @Query("DELETE FROM paired_devices WHERE localContactId = :contactId")
    suspend fun deletePairedDevice(contactId: String): Int

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isArchived = 0 ORDER BY updatedAt DESC")
    fun observeActiveConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isArchived = 1 ORDER BY updatedAt DESC")
    fun observeArchivedConversations(): Flow<List<ConversationEntity>>

    @Query("""
        UPDATE conversations
        SET isArchived = 1
        WHERE isArchived = 0
          AND lastMessageAt > 0
          AND lastMessageAt <= :cutoffTimestamp
    """)
    suspend fun archiveInactiveConversations(cutoffTimestamp: Long): Int

    @Query("UPDATE conversations SET isArchived = 0 WHERE id = :conversationId")
    suspend fun restoreConversation(conversationId: String): Int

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
            updatedAt = :timestamp,
            isArchived = 0
        WHERE id = :conversationId
    """)
    suspend fun updateConversationPreview(
        conversationId: String,
        message: String,
        timestamp: Long
    )

    @Query("""
        SELECT * FROM messages
        WHERE isOutgoing = 1
          AND deliveryStatus = 'PENDING'
          AND (expiresAt IS NULL OR expiresAt > :now)
        ORDER BY createdAt ASC, id ASC
    """)
    suspend fun getPendingMessages(now: Long): List<MessageEntity>

    @Query("""
        UPDATE messages
        SET deliveryStatus = 'EXPIRED'
        WHERE deliveryStatus = 'PENDING'
          AND expiresAt IS NOT NULL
          AND expiresAt <= :now
    """)
    suspend fun markExpiredPendingMessages(now: Long): Int

    @Query("""
        UPDATE messages
        SET deliveryStatus = :status
        WHERE id = :messageId
          AND (
              (
                  :status = 'SENT'
                  AND deliveryStatus = 'PENDING'
                  AND (expiresAt IS NULL OR expiresAt > :now)
              )
              OR
              (:status = 'DELIVERED' AND deliveryStatus = 'SENT')
          )
    """)
    suspend fun advanceMessageDeliveryStatus(
        messageId: String,
        status: String,
        now: Long
    ): Int
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        PairedDeviceEntity::class,
        ConsumedPairingNonceEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class NexoChatDatabase : RoomDatabase() {
    abstract fun chatDao(): NexoChatDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE messages ADD COLUMN expiresAt INTEGER"
                )
                db.execSQL(
                    "ALTER TABLE messages ADD COLUMN deliveryStatus TEXT NOT NULL DEFAULT 'LOCAL'"
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    index_messages_deliveryStatus_expiresAt
                    ON messages (deliveryStatus, expiresAt)
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE conversations ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    index_conversations_isArchived_lastMessageAt
                    ON conversations (isArchived, lastMessageAt)
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS paired_devices (
                        localContactId TEXT NOT NULL,
                        remoteUserId TEXT NOT NULL,
                        publicKeyBase64 TEXT NOT NULL,
                        fingerprint TEXT NOT NULL,
                        pairedAt INTEGER NOT NULL,
                        PRIMARY KEY(localContactId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_paired_devices_fingerprint
                    ON paired_devices (fingerprint)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    index_paired_devices_remoteUserId
                    ON paired_devices (remoteUserId)
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS consumed_pairing_nonces (
                        nonce TEXT NOT NULL,
                        expiresAt INTEGER NOT NULL,
                        PRIMARY KEY(nonce)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    index_consumed_pairing_nonces_expiresAt
                    ON consumed_pairing_nonces (expiresAt)
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE paired_devices ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'REVERIFY_REQUIRED'"
                )
            }
        }

        @Volatile
        private var INSTANCE: NexoChatDatabase? = null

        fun getInstance(context: Context): NexoChatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexoChatDatabase::class.java,
                    "nexo_chat_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class NexoChatRepository(context: Context) {
    private val appContext = context.applicationContext
    private val database = NexoChatDatabase.getInstance(appContext)
    private val dao = database.chatDao()

    fun observeConversations(): Flow<List<ConversationEntity>> =
        dao.observeConversations()

    fun observeActiveConversations(): Flow<List<ConversationEntity>> =
        dao.observeActiveConversations()

    fun observeArchivedConversations(): Flow<List<ConversationEntity>> =
        dao.observeArchivedConversations()

    suspend fun archiveInactiveConversations(inactivityDelayMillis: Long): Int {
        require(inactivityDelayMillis > 0L) {
            "El tiempo de inactividad debe ser mayor que cero."
        }

        return withContext(Dispatchers.IO) {
            val cutoffTimestamp =
                System.currentTimeMillis() - inactivityDelayMillis
            dao.archiveInactiveConversations(cutoffTimestamp)
        }
    }

    suspend fun restoreConversation(conversationId: String): Boolean =
        withContext(Dispatchers.IO) {
            dao.restoreConversation(conversationId) > 0
        }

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

                val ttl = NexoPreferences.getDeferredMessageTtl(appContext)
                val expiresAt = if (ttl == NexoPreferences.NO_EXPIRATION) {
                    null
                } else {
                    messageTimestamp + ttl
                }

                val message = MessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = conversationId,
                    content = cleanContent,
                    createdAt = messageTimestamp,
                    isOutgoing = true,
                    expiresAt = expiresAt,
                    deliveryStatus = MessageDeliveryStatus.PENDING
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

    suspend fun getPendingMessages(): List<MessageEntity> =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val now = System.currentTimeMillis()
                dao.markExpiredPendingMessages(now)
                dao.getPendingMessages(now)
            }
        }

    suspend fun expirePendingMessages(): Int =
        withContext(Dispatchers.IO) {
            dao.markExpiredPendingMessages(System.currentTimeMillis())
        }

    suspend fun updateMessageDeliveryStatus(
        messageId: String,
        status: String
    ): Boolean {
        require(
            status == MessageDeliveryStatus.SENT ||
                status == MessageDeliveryStatus.DELIVERED
        ) {
            "La transición de estado solicitada no está permitida."
        }

        return withContext(Dispatchers.IO) {
            dao.advanceMessageDeliveryStatus(messageId, status, System.currentTimeMillis()) > 0
        }
    }

    fun observePairedDevices(): Flow<List<PairedDeviceEntity>> =
        dao.observePairedDevices()

    suspend fun hasPairedDevices(): Boolean =
        withContext(Dispatchers.IO) {
            dao.hasPairedDevices()
        }

    suspend fun getPairedDevice(contactId: String): PairedDeviceEntity? {
        require(contactId.isNotBlank()) {
            "El identificador del contacto no es válido."
        }
        return withContext(Dispatchers.IO) {
            dao.getPairedDevice(contactId)
        }
    }

    suspend fun getVerifiedPairedDevice(
        contactId: String
    ): PairedDeviceEntity? {
        require(contactId.isNotBlank()) {
            "El identificador del contacto no es válido."
        }
        return withContext(Dispatchers.IO) {
            dao.getVerifiedPairedDevice(contactId)
        }
    }

    suspend fun confirmPairedDeviceFingerprint(
        contactId: String,
        confirmedFingerprint: String
    ): Boolean {
        require(contactId.isNotBlank()) {
            "El identificador del contacto no es válido."
        }
        require(confirmedFingerprint.matches(Regex("[A-F0-9]{64}"))) {
            "La huella confirmada no es válida."
        }

        return withContext(Dispatchers.IO) {
            dao.confirmPairedDeviceFingerprint(
                contactId,
                confirmedFingerprint
            ) == 1
        }
    }

    suspend fun pairDeviceFromOffer(
        localContactId: String,
        payload: String,
        expectedExistingFingerprint: String? = null
    ): PairedDeviceEntity {
        require(localContactId.isNotBlank()) {
            "El identificador del contacto no es válido."
        }

        val offer = NexoPairingProtocol.validateOffer(payload)
            ?: throw IllegalArgumentException("La oferta QR no es válida o su firma no es auténtica.")

        return withContext(Dispatchers.IO) {
            database.withTransaction {
                val now = System.currentTimeMillis()

                check(offer.expiresAt > now) {
                    "La oferta QR ha caducado."
                }

                dao.deleteExpiredPairingNonces(now)

                val nonceRowId = dao.insertConsumedPairingNonce(
                    ConsumedPairingNonceEntity(
                        nonce = offer.nonce,
                        expiresAt = offer.expiresAt
                    )
                )

                check(nonceRowId != -1L) {
                    "Esta oferta QR ya fue utilizada."
                }

                check(dao.getConversation(localContactId) != null) {
                    "Primero debes crear la conversación del contacto."
                }

                val sameFingerprint =
                    dao.getPairedDeviceByFingerprint(offer.fingerprint)

                check(
                    sameFingerprint == null ||
                        sameFingerprint.localContactId == localContactId
                ) {
                    "Este dispositivo ya está asociado a otro contacto."
                }

                val existing = dao.getPairedDevice(localContactId)

                check(
                    if (existing == null) {
                        expectedExistingFingerprint == null
                    } else {
                        expectedExistingFingerprint != null &&
                            existing.fingerprint == expectedExistingFingerprint
                    }
                ) {
                    "La asociación cambió o no se autorizó su reemplazo. Vuelve a revisar el dispositivo."
                }

                if (existing == null) {
                    dao.insertPairedDevice(
                        PairedDeviceEntity(
                            localContactId = localContactId,
                            remoteUserId = offer.userId,
                            publicKeyBase64 = offer.publicKeyBase64,
                            fingerprint = offer.fingerprint,
                            pairedAt = now
                        )
                    )
                } else {
                    check(
                        dao.updatePairedDevice(
                            contactId = localContactId,
                            remoteUserId = offer.userId,
                            publicKeyBase64 = offer.publicKeyBase64,
                            fingerprint = offer.fingerprint,
                            pairedAt = now
                        ) == 1
                    ) {
                        "No se pudo actualizar el dispositivo emparejado."
                    }
                }

                dao.getPairedDevice(localContactId)
                    ?: error("No se pudo guardar el dispositivo emparejado.")
            }
        }
    }

    suspend fun unpairDevice(localContactId: String): Boolean {
        require(localContactId.isNotBlank()) {
            "El identificador del contacto no es válido."
        }
        return withContext(Dispatchers.IO) {
            dao.deletePairedDevice(localContactId) > 0
        }
    }
}

package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_conversations")
data class CachedConversationEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val lastMessageText: String,
    val lastMessageType: String,
    val lastMessageAtMs: Long,
    val pinned: Boolean,
    val archived: Boolean,
    val muted: Boolean
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderUid: String,
    val senderName: String,
    val text: String,
    val type: String,
    val status: String,
    val createdAtMs: Long,
    val voiceDurationSec: Long,
    val attachmentName: String,
    val pendingUpload: Boolean,
    val retryCount: Int
)

@Entity(tableName = "pending_outgoing_messages")
data class PendingOutgoingEntity(
    @PrimaryKey val messageId: String,
    val conversationId: String,
    val senderUid: String,
    val senderName: String,
    val memberUidsCsv: String,
    val text: String,
    val type: String,
    val replyToId: String?,
    val replyToText: String?,
    val replyToSender: String?,
    val forwarded: Boolean,
    val mediaInlineData: String?,
    val voiceDurationSec: Long?,
    val waveformCsv: String?,
    val attachmentName: String?,
    val attachmentMime: String?,
    val attachmentSizeBytes: Long?,
    val createdAtMs: Long,
    val failed: Boolean,
    val retryCount: Int
)

@Entity(tableName = "cached_voice_files")
data class CachedVoiceFileEntity(
    @PrimaryKey val messageId: String,
    val localPath: String,
    val durationSec: Long,
    val cachedAtMs: Long
)

@Entity(tableName = "message_drafts")
data class MessageDraftEntity(
    @PrimaryKey val conversationId: String,
    val text: String,
    val updatedAtMs: Long
)

@Dao
interface RysalCacheDao {
    @Query("SELECT * FROM cached_conversations ORDER BY pinned DESC, lastMessageAtMs DESC")
    fun observeConversations(): Flow<List<CachedConversationEntity>>

    @Query("SELECT * FROM cached_conversations ORDER BY pinned DESC, lastMessageAtMs DESC")
    suspend fun getAllConversations(): List<CachedConversationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversations(items: List<CachedConversationEntity>)

    @Query("SELECT * FROM cached_messages WHERE conversationId = :convId ORDER BY createdAtMs ASC")
    fun observeMessages(convId: String): Flow<List<CachedMessageEntity>>

    @Query("SELECT * FROM cached_messages ORDER BY createdAtMs ASC")
    suspend fun getAllMessages(): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(items: List<CachedMessageEntity>)

    @Query("SELECT * FROM message_drafts")
    fun observeAllDrafts(): Flow<List<MessageDraftEntity>>

    @Query("SELECT * FROM message_drafts")
    suspend fun getAllDrafts(): List<MessageDraftEntity>

    @Query("SELECT * FROM message_drafts WHERE conversationId = :convId")
    suspend fun getDraft(convId: String): MessageDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: MessageDraftEntity)

    @Query("DELETE FROM message_drafts WHERE conversationId = :convId")
    suspend fun deleteDraft(convId: String)

    @Query("SELECT * FROM pending_outgoing_messages ORDER BY createdAtMs ASC")
    fun observePendingOutgoing(): Flow<List<PendingOutgoingEntity>>

    @Query("SELECT * FROM pending_outgoing_messages WHERE conversationId = :convId ORDER BY createdAtMs ASC")
    fun observePendingForConversation(convId: String): Flow<List<PendingOutgoingEntity>>

    @Query("SELECT * FROM pending_outgoing_messages ORDER BY createdAtMs ASC")
    suspend fun getAllPendingOutgoing(): List<PendingOutgoingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPending(item: PendingOutgoingEntity)

    @Query("DELETE FROM pending_outgoing_messages WHERE messageId = :messageId")
    suspend fun deletePending(messageId: String)

    @Query("UPDATE pending_outgoing_messages SET failed = :failed, retryCount = retryCount + 1 WHERE messageId = :messageId")
    suspend fun markPendingFailure(messageId: String, failed: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVoiceCache(item: CachedVoiceFileEntity)

    @Query("SELECT * FROM cached_voice_files WHERE messageId = :messageId")
    suspend fun getVoiceCache(messageId: String): CachedVoiceFileEntity?

    @Query("DELETE FROM cached_conversations")
    suspend fun clearConversations()

    @Query("DELETE FROM cached_messages")
    suspend fun clearMessages()

    @Query("DELETE FROM pending_outgoing_messages")
    suspend fun clearPending()
}

@Database(
    entities = [
        CachedConversationEntity::class,
        CachedMessageEntity::class,
        PendingOutgoingEntity::class,
        CachedVoiceFileEntity::class,
        MessageDraftEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class RysalDatabase : RoomDatabase() {
    abstract fun cacheDao(): RysalCacheDao

    companion object {
        @Volatile
        private var INSTANCE: RysalDatabase? = null

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `message_drafts` (
                        `conversationId` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`conversationId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): RysalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RysalDatabase::class.java,
                    "rysal_local_cache.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(false)
                    .build().also { INSTANCE = it }
            }
        }
    }
}

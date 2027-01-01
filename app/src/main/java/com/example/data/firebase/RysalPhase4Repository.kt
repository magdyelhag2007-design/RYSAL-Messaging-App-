package com.example.data.firebase

import android.content.Context
import com.example.data.local.MessageReminderEntity
import com.example.data.local.RysalCacheDao
import com.example.data.model.ChatCustomization
import com.example.data.model.ChatLastReadMarker
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.RysalTouchPresets
import com.example.data.reminders.MessageReminderManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class UserChatPrefsDoc(
    val conversationId: String,
    val customization: ChatCustomization = ChatCustomization(),
    val lastReadMarker: ChatLastReadMarker = ChatLastReadMarker()
)

/**
 * Modular repository for RYSAL Phase 4 (RYSAL Touch & Eye-Comfort):
 * - Message of the Day (MOTD) per conversation (strictly separate from pinnedMessageId & announcementText)
 * - Per-user synced chat preferences (`users/{uid}/chat_prefs/{conversationId}`):
 *     wallpaperId, bubbleId, lastReadMessageId, lastReadAtMs
 * - Local Room + AlarmManager message reminders
 */
class RysalPhase4Repository(
    private val db: FirebaseFirestore,
    private val cacheDao: RysalCacheDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    // --- 1. MESSAGE OF THE DAY (MOTD) ---

    suspend fun setMessageOfTheDay(
        conv: Conversation,
        text: String,
        authorName: String
    ): Result<Unit> = try {
        val uid = requireUid()
        if (conv.conversationType == ConversationType.GROUP && uid !in conv.adminUids && uid != conv.ownerUid) {
            return Result.failure(IllegalStateException("فقط مشرفو المجموعة يمكنهم تعديل رسالة اليوم"))
        }
        val clean = text.trim().take(240)
        val payload = if (clean.isEmpty()) {
            mapOf(
                "motdText" to "",
                "motdAuthorUid" to "",
                "motdAuthorName" to "",
                "motdUpdatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        } else {
            mapOf(
                "motdText" to clean,
                "motdAuthorUid" to uid,
                "motdAuthorName" to authorName.trim().take(60).ifBlank { "RYSAL" },
                "motdUpdatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
        db.collection("conversations").document(conv.id).update(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- 2. PER-USER SYNCED CHAT PREFS (CUSTOMIZATION + LAST READ DIVIDER) ---

    fun observeAllChatPrefs(uid: String): Flow<Map<String, UserChatPrefsDoc>> =
        db.collection("users").document(uid).collection("chat_prefs")
            .snapshots()
            .map { snap ->
                snap.documents.associate { doc ->
                    val wp = doc.getString("wallpaperId")?.takeIf { RysalTouchPresets.isValidWallpaperId(it) }
                        ?: RysalTouchPresets.DEFAULT_WALLPAPER_ID
                    val bb = doc.getString("bubbleId")?.takeIf { RysalTouchPresets.isValidBubbleId(it) }
                        ?: RysalTouchPresets.DEFAULT_BUBBLE_ID
                    val lastId = doc.getString("lastReadMessageId").orEmpty()
                    val lastMs = doc.getLong("lastReadAtMs") ?: 0L
                    doc.id to UserChatPrefsDoc(
                        conversationId = doc.id,
                        customization = ChatCustomization(wallpaperId = wp, bubbleId = bb),
                        lastReadMarker = ChatLastReadMarker(messageId = lastId, lastReadAtMs = lastMs)
                    )
                }
            }
            .catch { emit(emptyMap()) }

    suspend fun saveChatCustomization(
        conversationId: String,
        customization: ChatCustomization
    ): Result<Unit> = try {
        val uid = requireUid()
        if (conversationId.isBlank()) return Result.failure(IllegalArgumentException("Invalid conversation ID"))
        val safeWp = if (RysalTouchPresets.isValidWallpaperId(customization.wallpaperId)) {
            customization.wallpaperId
        } else {
            RysalTouchPresets.DEFAULT_WALLPAPER_ID
        }
        val safeBb = if (RysalTouchPresets.isValidBubbleId(customization.bubbleId)) {
            customization.bubbleId
        } else {
            RysalTouchPresets.DEFAULT_BUBBLE_ID
        }
        val ref = db.collection("users").document(uid).collection("chat_prefs").document(conversationId)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            val existingMsgId = snap.getString("lastReadMessageId").orEmpty()
            val existingMs = snap.getLong("lastReadAtMs") ?: 0L
            tx.set(
                ref,
                mapOf(
                    "wallpaperId" to safeWp,
                    "bubbleId" to safeBb,
                    "lastReadMessageId" to existingMsgId,
                    "lastReadAtMs" to existingMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun resetChatCustomization(conversationId: String): Result<Unit> =
        saveChatCustomization(conversationId, ChatCustomization())

    suspend fun saveLastReadMarker(
        conversationId: String,
        marker: ChatLastReadMarker
    ): Result<Unit> = try {
        val uid = requireUid()
        if (conversationId.isBlank() || (marker.messageId.isBlank() && marker.lastReadAtMs <= 0L)) {
            return Result.success(Unit)
        }
        val ref = db.collection("users").document(uid).collection("chat_prefs").document(conversationId)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            val existingWp = snap.getString("wallpaperId")?.takeIf { RysalTouchPresets.isValidWallpaperId(it) }
                ?: RysalTouchPresets.DEFAULT_WALLPAPER_ID
            val existingBb = snap.getString("bubbleId")?.takeIf { RysalTouchPresets.isValidBubbleId(it) }
                ?: RysalTouchPresets.DEFAULT_BUBBLE_ID
            tx.set(
                ref,
                mapOf(
                    "wallpaperId" to existingWp,
                    "bubbleId" to existingBb,
                    "lastReadMessageId" to marker.messageId.take(128),
                    "lastReadAtMs" to marker.lastReadAtMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- 3. MESSAGE REMINDERS (LOCAL ROOM + ALARMMANAGER) ---

    fun observeAllReminders(): Flow<List<MessageReminderEntity>> = cacheDao.observeReminders()
    fun observeActiveReminders(): Flow<List<MessageReminderEntity>> = cacheDao.observeActiveReminders()
    fun observeRemindersForConversation(convId: String): Flow<List<MessageReminderEntity>> =
        cacheDao.observeRemindersForConversation(convId)

    suspend fun upsertReminder(
        context: Context,
        id: String? = null,
        conversationId: String,
        conversationTitle: String,
        messageId: String,
        messageSnippet: String,
        note: String,
        triggerAtMs: Long
    ): Result<Pair<MessageReminderEntity, Boolean>> = try {
        val cleanNote = note.trim().take(160)
        val cleanSnippet = messageSnippet.trim().take(160)
        val reminderId = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val entity = MessageReminderEntity(
            id = reminderId,
            conversationId = conversationId,
            conversationTitle = conversationTitle.trim().take(80),
            messageId = messageId,
            messageSnippet = cleanSnippet,
            note = cleanNote,
            triggerAtMs = triggerAtMs,
            fired = false,
            createdAtMs = System.currentTimeMillis()
        )
        cacheDao.upsertReminder(entity)
        val scheduled = MessageReminderManager.scheduleReminder(context, entity)
        Result.success(entity to scheduled)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteReminder(context: Context, reminderId: String): Result<Unit> = try {
        MessageReminderManager.cancelReminder(context, reminderId)
        cacheDao.deleteReminder(reminderId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

package com.example.data.firebase

import com.example.data.local.MessageDraftEntity
import com.example.data.local.RysalCacheDao
import com.example.data.model.CallSchedule
import com.example.data.model.CallScheduleStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.GroupAdminLog
import com.example.data.model.GroupJoinRequest
import com.example.data.model.GroupPoll
import com.example.data.model.GroupTopic
import com.example.data.model.GroupViolation
import com.example.data.model.PrivacyLevel
import com.example.data.security.EncryptedBackupManager
import com.example.data.security.RestoredBackupPayload
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Modular repository for all RYSAL Phase 2 features:
 *  - Per-UID reactions (1 reaction per user, instant change/remove, zero spoofing)
 *  - Disappearing messages timer synced across both devices
 *  - Unlimited edit time with editHistory tracking
 *  - Advanced privacy settings (SPECIFIC last seen / stories allowlists, messages, groups)
 *  - Call scheduling (propose / confirm / decline)
 *  - Group topics, multi-select polls (hide results until closed), permissions,
 *    announcements, admin logs, violations log, and join requests
 *  - Local drafts & AES-256-GCM encrypted backup/restore
 */
class RysalPhase2Repository(
    private val db: FirebaseFirestore,
    private val cacheDao: RysalCacheDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    // --- 1. MESSAGE REACTIONS (SINGLE REACTION PER USER, REAL-TIME SYNC) ---

    suspend fun toggleMessageReaction(
        conversationId: String,
        msg: ChatMessage,
        myDisplayName: String,
        emoji: String
    ): Result<String?> = try {
        val uid = requireUid()
        val cleanEmoji = emoji.trim().take(12)
        val safeName = myDisplayName.trim().take(60).ifBlank { "RYSAL" }
        val ref = db.collection("conversations").document(conversationId)
            .collection("messages").document(msg.id)
        var applied: String? = null
        db.runTransaction { tx ->
            applied = null
            val snap = tx.get(ref)
            if (!snap.exists()) throw IllegalStateException("الرسالة لم تعد موجودة")
            @Suppress("UNCHECKED_CAST")
            val nextReactions = (snap.get("reactions") as? Map<String, Any?>)
                ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
                ?.toMap()?.toMutableMap() ?: mutableMapOf()
            @Suppress("UNCHECKED_CAST")
            val nextNames = (snap.get("reactionNames") as? Map<String, Any?>)
                ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
                ?.toMap()?.toMutableMap() ?: mutableMapOf()
            val currentEmoji = nextReactions[uid]
            if (currentEmoji == cleanEmoji || cleanEmoji.isEmpty()) {
                nextReactions.remove(uid)
                nextNames.remove(uid)
                applied = null
            } else {
                nextReactions[uid] = cleanEmoji
                nextNames[uid] = safeName
                applied = cleanEmoji
            }
            tx.update(
                ref,
                mapOf(
                    "reactions" to nextReactions,
                    "reactionNames" to nextNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(applied)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/${msg.id}/reactions")
        Result.failure(e)
    }

    // --- 2. DISAPPEARING MESSAGES ---

    suspend fun setDisappearingTimer(conversationId: String, ttlSec: Long): Result<Unit> = try {
        val clamped = ttlSec.coerceIn(0L, 2_592_000L) // max 30 days
        db.collection("conversations").document(conversationId)
            .update(
                mapOf(
                    "disappearingTtlSec" to clamped,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/disappearing")
        Result.failure(e)
    }

    // --- 3. UNLIMITED EDIT WITH EDIT HISTORY ---

    suspend fun editMessageWithHistory(
        conversationId: String,
        msg: ChatMessage,
        newText: String
    ): Result<Unit> = try {
        val clean = newText.trim().take(4000)
        require(clean.isNotBlank()) { "لا يمكن ترك الرسالة فارغة" }
        val ref = db.collection("conversations").document(conversationId)
            .collection("messages").document(msg.id)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) throw IllegalStateException("الرسالة لم تعد موجودة")
            val currentText = snap.getString("text").orEmpty()
            val existingHistory = (snap.get("editHistory") as? List<*>)
                ?.mapNotNull { it as? String }.orEmpty()
            val updatedHistory = (existingHistory + currentText.take(400)).takeLast(20)
            tx.update(
                ref,
                mapOf(
                    "text" to clean,
                    "edited" to true,
                    "editHistory" to updatedHistory,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/${msg.id}/editHistory")
        Result.failure(e)
    }

    // --- 4. ADVANCED PRIVACY SETTINGS ---

    suspend fun updateAdvancedPrivacy(
        lastSeen: PrivacyLevel,
        lastSeenAllowUids: List<String>,
        photo: PrivacyLevel,
        photoAllowUids: List<String>,
        stories: PrivacyLevel,
        storiesAllowUids: List<String>,
        messages: PrivacyLevel,
        groups: PrivacyLevel,
        showEditHistory: Boolean
    ): Result<Unit> = try {
        val uid = requireUid()
        val userRef = db.collection("users").document(uid)
        val avatarRef = db.collection("userAvatars").document(uid)
        val cleanPhotoAllowUids = photoAllowUids.filter { it.isNotBlank() }.distinct().take(200)
        val privacyUpdates = mapOf(
                "privacyLastSeen" to lastSeen.name,
                "privacyLastSeenAllowUids" to lastSeenAllowUids.distinct().take(200),
                "privacyPhoto" to photo.name,
                "privacyPhotoAllowUids" to cleanPhotoAllowUids,
                "privacyStories" to stories.name,
                "privacyStoriesAllowUids" to storiesAllowUids.distinct().take(200),
                "privacyMessages" to messages.name,
                "privacyGroups" to groups.name,
                "showEditHistory" to showEditHistory,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        db.runTransaction { transaction ->
            val userSnapshot = transaction.get(userRef)
            val avatarSnapshot = transaction.get(avatarRef)
            transaction.update(userRef, privacyUpdates)

            val oldPhotoAllowUids = (userSnapshot.get("privacyPhotoAllowUids") as? List<*>)
                ?.filterIsInstance<String>()?.filter { it.isNotBlank() }?.toSet().orEmpty()
            val photoPrivacyChanged = userSnapshot.getString("privacyPhoto") != photo.name ||
                oldPhotoAllowUids != cleanPhotoAllowUids.toSet()
            if (photoPrivacyChanged && avatarSnapshot.exists()) {
                val revision = avatarSnapshot.getLong("revision") ?: 0L
                transaction.update(
                    avatarRef,
                    mapOf(
                        "revision" to (revision + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            Unit
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/privacy_v2")
        Result.failure(e)
    }

    // --- 5. CALL SCHEDULING ---

    fun observeCallSchedules(conversationId: String, uid: String): Flow<List<CallSchedule>> =
        db.collection("conversations").document(conversationId).collection("call_schedules")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(CallSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.scheduledAtMs }
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }

    suspend fun proposeCallSchedule(
        conv: Conversation,
        myName: String,
        peerUid: String,
        scheduledAtMs: Long,
        callType: CallType,
        note: String
    ): Result<Unit> = try {
        val uid = requireUid()
        val id = "cs_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        db.collection("conversations").document(conv.id)
            .collection("call_schedules").document(id)
            .set(
                mapOf(
                    "conversationId" to conv.id,
                    "proposerUid" to uid,
                    "proposerName" to myName.take(60),
                    "peerUid" to peerUid,
                    "scheduledAtMs" to scheduledAtMs,
                    "callType" to callType.name,
                    "note" to note.trim().take(200),
                    "status" to CallScheduleStatus.PENDING.name,
                    "memberUids" to conv.memberUids.distinct(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "call_schedules")
        Result.failure(e)
    }

    suspend fun respondCallSchedule(
        conversationId: String,
        scheduleId: String,
        newStatus: CallScheduleStatus,
        newScheduledAtMs: Long? = null
    ): Result<Unit> = try {
        val map = mutableMapOf<String, Any>(
            "status" to newStatus.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (newScheduledAtMs != null && newScheduledAtMs > 0L) {
            map["scheduledAtMs"] = newScheduledAtMs
        }
        db.collection("conversations").document(conversationId)
            .collection("call_schedules").document(scheduleId)
            .update(map).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "call_schedules/$scheduleId")
        Result.failure(e)
    }

    // --- 6. GROUP TOPICS / SUB-CHATS ---

    fun observeTopics(conversationId: String, uid: String): Flow<List<GroupTopic>> =
        db.collection("conversations").document(conversationId).collection("topics")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GroupTopic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }

    suspend fun createTopic(
        conv: Conversation,
        title: String,
        actorName: String
    ): Result<Unit> = try {
        val uid = requireUid()
        val clean = title.trim().take(40)
        require(clean.isNotBlank()) { "أدخل اسم القسم" }
        val id = "top_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        db.collection("conversations").document(conv.id).collection("topics").document(id).set(
            mapOf(
                "conversationId" to conv.id,
                "title" to clean,
                "icon" to "chat",
                "createdByUid" to uid,
                "memberUids" to conv.memberUids,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logGroupAdminAction(conv, actorName, "TOPIC_CREATE", "إنشاء قسم فرعي: $clean")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "topics")
        Result.failure(e)
    }

    suspend fun deleteTopic(conv: Conversation, topic: GroupTopic, actorName: String): Result<Unit> = try {
        db.collection("conversations").document(conv.id).collection("topics").document(topic.id).delete().await()
        logGroupAdminAction(conv, actorName, "TOPIC_DELETE", "حذف قسم: ${topic.title}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "topics/${topic.id}")
        Result.failure(e)
    }

    // --- 7. GROUP POLLS (MULTI-SELECT + HIDDEN RESULTS UNTIL CLOSED) ---

    fun observePolls(conversationId: String, uid: String): Flow<List<GroupPoll>> =
        db.collection("conversations").document(conversationId).collection("polls")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GroupPoll::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }

    suspend fun createPoll(
        conv: Conversation,
        creatorName: String,
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
        hideResultsUntilClosed: Boolean
    ): Result<Unit> = try {
        val uid = requireUid()
        val cleanQ = question.trim().take(200)
        val cleanOpts = options.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(10)
        require(cleanQ.length >= 2) { "اكتب سؤال الاستطلاع" }
        require(cleanOpts.size >= 2) { "أضف خيارين على الأقل" }
        val id = "poll_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        db.collection("conversations").document(conv.id).collection("polls").document(id).set(
            mapOf(
                "conversationId" to conv.id,
                "question" to cleanQ,
                "options" to cleanOpts,
                "allowMultiple" to allowMultiple,
                "hideResultsUntilClosed" to hideResultsUntilClosed,
                "closed" to false,
                "votesByUid" to emptyMap<String, List<Long>>(),
                "voterNames" to emptyMap<String, String>(),
                "createdByUid" to uid,
                "createdByName" to creatorName.take(60),
                "memberUids" to conv.memberUids,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "polls")
        Result.failure(e)
    }

    suspend fun votePoll(
        convId: String,
        poll: GroupPoll,
        myName: String,
        optionIndex: Int
    ): Result<Unit> = try {
        val uid = requireUid()
        val ref = db.collection("conversations").document(convId).collection("polls").document(poll.id)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) throw IllegalStateException("الاستطلاع غير موجود")
            if (snap.getBoolean("closed") == true) throw IllegalStateException("هذا الاستطلاع مغلق")
            val allowMultiple = snap.getBoolean("allowMultiple") ?: poll.allowMultiple
            val optionsCount = (snap.get("options") as? List<*>)?.size ?: poll.options.size
            if (optionIndex !in 0 until optionsCount) {
                throw IllegalArgumentException("خيار التصويت غير صالح")
            }
            @Suppress("UNCHECKED_CAST")
            val rawVotes = (snap.get("votesByUid") as? Map<String, Any?>).orEmpty()
            val nextVotes = rawVotes.mapValues { (_, v) ->
                (v as? List<*>)?.mapNotNull { (it as? Number)?.toLong() }.orEmpty()
            }.toMutableMap()
            @Suppress("UNCHECKED_CAST")
            val nextNames = (snap.get("voterNames") as? Map<String, Any?>)
                ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
                ?.toMap()?.toMutableMap() ?: mutableMapOf()

            val curSelections = nextVotes[uid].orEmpty().map { it.toInt() }.toMutableSet()
            if (allowMultiple) {
                if (!curSelections.add(optionIndex)) curSelections.remove(optionIndex)
            } else {
                if (optionIndex in curSelections) curSelections.clear()
                else {
                    curSelections.clear()
                    curSelections.add(optionIndex)
                }
            }
            if (curSelections.isEmpty()) {
                nextVotes.remove(uid)
                nextNames.remove(uid)
            } else {
                nextVotes[uid] = curSelections.sorted().map { it.toLong() }
                nextNames[uid] = myName.trim().take(60).ifBlank { "RYSAL" }
            }
            tx.update(ref, mapOf("votesByUid" to nextVotes, "voterNames" to nextNames))
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "polls/${poll.id}")
        Result.failure(e)
    }

    suspend fun closePoll(conv: Conversation, poll: GroupPoll, actorName: String): Result<Unit> = try {
        db.collection("conversations").document(conv.id).collection("polls").document(poll.id)
            .update(mapOf("closed" to true)).await()
        if (auth.currentUser?.uid in conv.adminUids) {
            logGroupAdminAction(conv, actorName, "POLL_CLOSE", "إغلاق استطلاع: ${poll.question.take(80)}")
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "polls/${poll.id}")
        Result.failure(e)
    }

    // --- 8. GROUP PERMISSIONS, ANNOUNCEMENTS, ADMINS, LOGS, VIOLATIONS & JOIN REQUESTS ---

    suspend fun updateGroupPermissions(
        conv: Conversation,
        actorName: String,
        membersCanSend: Boolean,
        membersCanEditInfo: Boolean,
        membersCanAddMembers: Boolean,
        requireJoinApproval: Boolean,
        antiSpamEnabled: Boolean
    ): Result<Unit> = try {
        db.collection("conversations").document(conv.id).update(
            mapOf(
                "permMembersCanSend" to membersCanSend,
                "permMembersCanEditInfo" to membersCanEditInfo,
                "permMembersCanAddMembers" to membersCanAddMembers,
                "permRequireJoinApproval" to requireJoinApproval,
                "permAntiSpamEnabled" to antiSpamEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logGroupAdminAction(
            conv, actorName, "PERMISSIONS_UPDATE",
            "send=$membersCanSend, edit=$membersCanEditInfo, add=$membersCanAddMembers, approval=$requireJoinApproval, spam=$antiSpamEnabled"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}/perms")
        Result.failure(e)
    }

    suspend fun setGroupAnnouncement(conv: Conversation, actorName: String, text: String): Result<Unit> = try {
        val clean = text.trim().take(500)
        db.collection("conversations").document(conv.id).update(
            mapOf(
                "announcementText" to clean,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logGroupAdminAction(conv, actorName, "ANNOUNCEMENT", if (clean.isBlank()) "إزالة الإعلان المثبت" else "تثبيت إعلان: ${clean.take(100)}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}/announcement")
        Result.failure(e)
    }

    suspend fun setGroupMemberAdmin(conv: Conversation, actorName: String, targetUid: String, makeAdmin: Boolean): Result<Unit> = try {
        val ref = db.collection("conversations").document(conv.id)
        var updatedConv = conv
        var targetLabel = conv.participantNames[targetUid] ?: targetUid
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) throw IllegalStateException("المجموعة غير موجودة")
            val ownerUid = snap.getString("ownerUid").orEmpty().ifBlank { conv.ownerUid }
            val members = (snap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            val admins = (snap.get("adminUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            if (makeAdmin && targetUid !in members) {
                throw IllegalStateException("المستخدم ليس عضوًا في المجموعة")
            }
            if (!makeAdmin && targetUid == ownerUid) {
                throw IllegalStateException("لا يمكن إزالة إشراف مؤسس المجموعة")
            }
            val nextAdmins = if (makeAdmin) {
                (admins + targetUid).distinct().take(20)
            } else {
                admins.filter { it != targetUid || it == ownerUid }.ifEmpty { listOf(ownerUid) }
            }
            @Suppress("UNCHECKED_CAST")
            val names = snap.get("participantNames") as? Map<String, Any?> ?: emptyMap()
            targetLabel = (names[targetUid] as? String)?.takeIf { it.isNotBlank() } ?: targetLabel
            tx.update(ref, mapOf("adminUids" to nextAdmins, "updatedAt" to FieldValue.serverTimestamp()))
            updatedConv = conv.copy(adminUids = nextAdmins, memberUids = members, ownerUid = ownerUid)
        }.await()
        logGroupAdminAction(updatedConv, actorName, if (makeAdmin) "ADMIN_PROMOTE" else "ADMIN_DEMOTE", targetLabel)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}/admin")
        Result.failure(e)
    }

    suspend fun kickGroupMember(conv: Conversation, actorName: String, targetUid: String): Result<Unit> = try {
        val ref = db.collection("conversations").document(conv.id)
        var updatedConv = conv
        var targetLabel = conv.participantNames[targetUid] ?: targetUid
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) throw IllegalStateException("المجموعة غير موجودة")
            val ownerUid = snap.getString("ownerUid").orEmpty().ifBlank { conv.ownerUid }
            if (targetUid == ownerUid) throw IllegalStateException("لا يمكن إخراج مؤسس المجموعة")
            val members = (snap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            val admins = (snap.get("adminUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            val nextMembers = members.filter { it != targetUid }
            if (nextMembers.isEmpty()) throw IllegalStateException("لا يمكن ترك المجموعة بدون أعضاء")
            val nextAdmins = admins.filter { it != targetUid }.ifEmpty { listOf(nextMembers.first()) }
            @Suppress("UNCHECKED_CAST")
            val names = snap.get("participantNames") as? Map<String, Any?> ?: emptyMap()
            targetLabel = (names[targetUid] as? String)?.takeIf { it.isNotBlank() } ?: targetLabel
            tx.update(ref, mapOf("memberUids" to nextMembers, "adminUids" to nextAdmins, "updatedAt" to FieldValue.serverTimestamp()))
            updatedConv = conv.copy(memberUids = nextMembers, adminUids = nextAdmins, ownerUid = ownerUid)
        }.await()
        logGroupAdminAction(updatedConv, actorName, "MEMBER_REMOVE", "إخراج العضو: $targetLabel")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}/kick")
        Result.failure(e)
    }

    fun observeAdminLogs(conversationId: String, uid: String): Flow<List<GroupAdminLog>> =
        db.collection("conversations").document(conversationId).collection("admin_logs")
            .whereArrayContains("adminUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GroupAdminLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }

    suspend fun logGroupAdminAction(conv: Conversation, actorName: String, action: String, details: String) {
        try {
            val uid = auth.currentUser?.uid ?: return
            val id = "gal_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            db.collection("conversations").document(conv.id).collection("admin_logs").document(id).set(
                mapOf(
                    "conversationId" to conv.id,
                    "actorUid" to uid,
                    "actorName" to actorName.take(60),
                    "action" to action.take(80),
                    "details" to details.take(400),
                    "adminUids" to conv.adminUids.distinct(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    fun observeViolations(conversationId: String, uid: String): Flow<List<GroupViolation>> =
        db.collection("conversations").document(conversationId).collection("violations")
            .whereArrayContains("adminUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GroupViolation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }

    suspend fun recordViolation(conv: Conversation, userName: String, reason: String, snippet: String) {
        try {
            val uid = auth.currentUser?.uid ?: return
            val id = "vio_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            db.collection("conversations").document(conv.id).collection("violations").document(id).set(
                mapOf(
                    "conversationId" to conv.id,
                    "userUid" to uid,
                    "userName" to userName.take(60),
                    "reason" to reason.take(100),
                    "snippet" to snippet.take(200),
                    "reviewed" to false,
                    "adminUids" to conv.adminUids.distinct(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun markViolationReviewed(convId: String, violationId: String): Result<Unit> = try {
        db.collection("conversations").document(convId).collection("violations").document(violationId)
            .update(mapOf("reviewed" to true)).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "violations/$violationId")
        Result.failure(e)
    }

    fun observeJoinRequests(conversationId: String, uid: String): Flow<List<GroupJoinRequest>> =
        db.collection("conversations").document(conversationId).collection("join_requests")
            .whereArrayContains("adminUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GroupJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == "PENDING" }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }

    suspend fun approveJoinRequest(conv: Conversation, req: GroupJoinRequest, actorName: String): Result<Unit> = try {
        val convRef = db.collection("conversations").document(conv.id)
        val reqRef = convRef.collection("join_requests").document(req.id)
        db.runTransaction { tx ->
            val convSnap = tx.get(convRef)
            val reqSnap = tx.get(reqRef)
            if (!convSnap.exists()) throw IllegalStateException("المجموعة غير موجودة")
            if (!reqSnap.exists()) throw IllegalStateException("طلب الانضمام لم يعد موجودًا")
            if (reqSnap.getString("status") != "PENDING") {
                throw IllegalStateException("تمت معالجة هذا الطلب مسبقًا")
            }
            val members = (convSnap.get("memberUids") as? List<*>)?.mapNotNull { it as? String }?.distinct().orEmpty()
            if (req.requesterUid !in members && members.size >= 50) {
                throw IllegalStateException("وصلت المجموعة للحد الأقصى للأعضاء (50)")
            }
            val nextMembers = (members + req.requesterUid).distinct().take(50)
            @Suppress("UNCHECKED_CAST")
            val nextNames = ((convSnap.get("participantNames") as? Map<String, Any?>)
                ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
                ?.toMap().orEmpty()) + (req.requesterUid to req.requesterName)
            @Suppress("UNCHECKED_CAST")
            val nextUsers = ((convSnap.get("participantUsernames") as? Map<String, Any?>)
                ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
                ?.toMap().orEmpty()) + (req.requesterUid to req.requesterUsername)
            tx.update(
                convRef,
                mapOf(
                    "memberUids" to nextMembers,
                    "participantNames" to nextNames,
                    "participantUsernames" to nextUsers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(reqRef, mapOf("status" to "APPROVED"))
        }.await()
        logGroupAdminAction(conv, actorName, "JOIN_APPROVE", "قبول انضمام: @${req.requesterUsername}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "join_requests/${req.id}")
        Result.failure(e)
    }

    suspend fun rejectJoinRequest(conv: Conversation, req: GroupJoinRequest, actorName: String): Result<Unit> = try {
        db.collection("conversations").document(conv.id).collection("join_requests").document(req.id)
            .update(mapOf("status" to "REJECTED")).await()
        logGroupAdminAction(conv, actorName, "JOIN_REJECT", "رفض انضمام: @${req.requesterUsername}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "join_requests/${req.id}")
        Result.failure(e)
    }

    // --- 9. LOCAL DRAFTS (ROOM) ---

    fun observeAllDrafts(): Flow<Map<String, String>> =
        cacheDao.observeAllDrafts().map { list ->
            list.associate { it.conversationId to it.text }
        }

    suspend fun loadDraft(conversationId: String): String =
        cacheDao.getDraft(conversationId)?.text.orEmpty()

    suspend fun saveDraft(conversationId: String, text: String) {
        if (text.isBlank()) {
            cacheDao.deleteDraft(conversationId)
        } else {
            cacheDao.upsertDraft(MessageDraftEntity(conversationId, text.take(4000), System.currentTimeMillis()))
        }
    }

    suspend fun clearDraft(conversationId: String) {
        cacheDao.deleteDraft(conversationId)
    }

    // --- 10. ENCRYPTED BACKUP & RESTORE (AES-256-GCM + PBKDF2) ---

    suspend fun exportEncryptedBackup(passphrase: String, ownerUsername: String): Result<String> = runCatching {
        val convs = cacheDao.getAllConversations()
        val msgs = cacheDao.getAllMessages()
        val drafts = cacheDao.getAllDrafts()
        EncryptedBackupManager.encryptBackup(passphrase, ownerUsername, convs, msgs, drafts)
    }

    suspend fun importEncryptedBackup(passphrase: String, json: String): Result<RestoredBackupPayload> = runCatching {
        val payload = EncryptedBackupManager.decryptBackup(passphrase, json)
        if (payload.conversations.isNotEmpty()) cacheDao.upsertConversations(payload.conversations)
        if (payload.messages.isNotEmpty()) cacheDao.upsertMessages(payload.messages)
        payload.drafts.forEach { cacheDao.upsertDraft(it) }
        payload
    }

    private fun isPureCancellation(error: Throwable): Boolean {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        return fsError == null && error is CancellationException
    }
}
